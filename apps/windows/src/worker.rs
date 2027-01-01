//! Background worker threads for all SQLite/import work and image decoding.
//! Main UI thread never runs SQLite, file import or image decoding.

use stackview_core::command::CoreEngine;
use stackview_core::domain::{BookRecord, ChapterRecord, Locator, ProgressRecord};
use std::collections::{HashMap, VecDeque};
use std::ffi::c_void;
use std::path::PathBuf;
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::{Arc, Mutex, mpsc};
use std::time::Instant;
use windows::Win32::Foundation::{HWND, LPARAM, WPARAM};
use windows::Win32::UI::WindowsAndMessaging::PostMessageW;

use crate::wic;

pub const WM_APP_CORE: u32 = windows::Win32::UI::WindowsAndMessaging::WM_APP + 42;

pub enum DbJob {
    DiscoveryLoad {
        job_gen: u64,
        force_refresh: bool,
    },
    RefreshShelf {
        job_gen: u64,
    },
    ImportFile {
        job_gen: u64,
        path: PathBuf,
    },
    ImportFolder {
        job_gen: u64,
        path: PathBuf,
    },
    OpenBook {
        job_gen: u64,
        book_id: String,
    },
    LoadChapter {
        job_gen: u64,
        book_id: String,
        chapter_index: u32,
    },
    SaveProgress {
        book_id: String,
        chapter_index: u32,
        locator: Locator,
    },
    SaveSetting {
        key: String,
        value: serde_json::Value,
    },
    SaveBookStyle {
        book_id: String,
        style: serde_json::Value,
    },
    ClearBookStyle {
        book_id: String,
    },
    LoadBookStyle {
        job_gen: u64,
        book_id: String,
    },
    RemoveBook {
        job_gen: u64,
        book_id: String,
    },
    LoadSetting {
        job_gen: u64,
        key: String,
    },
    SaveBookmark {
        job_gen: u64,
        book_id: String,
        chapter_index: u32,
        locator: Locator,
        label: String,
    },
    ListBookmarks {
        job_gen: u64,
        book_id: String,
    },
    ClearCache {
        job_gen: u64,
    },
    Barrier {
        tx: mpsc::Sender<()>,
    },
}

pub enum DecodeJob {
    Page {
        job_gen: u64,
        key: String,
        path: String,
        target_w: u32,
    },
    Window {
        job_gen: u64,
        key: String,
        path: String,
        src_top: u32,
        src_height: u32,
        target_w: u32,
    },
    Bounds {
        job_gen: u64,
        paths: Vec<String>,
    },
}

pub enum UiEvent {
    DiscoveryLoaded {
        job_gen: u64,
        raw: String,
    },
    ShelfLoaded {
        job_gen: u64,
        books: Vec<BookRecord>,
        progress: HashMap<String, ProgressRecord>,
    },
    ImportDone {
        job_gen: u64,
        result: Result<BookRecord, String>,
        took_ms: u64,
        is_folder: bool,
    },
    BookOpened {
        job_gen: u64,
        book: BookRecord,
        chapters: Vec<stackview_core::domain::ChapterMeta>,
        progress: Option<ProgressRecord>,
    },
    ChapterLoaded {
        job_gen: u64,
        chapter_index: u32,
        chapter: Option<ChapterRecord>,
    },
    ImageReady {
        job_gen: u64,
        key: String,
        width: u32,
        height: u32,
        src_top: u32,
        src_height: u32,
        pixels: Vec<u8>,
    },
    BoundsReady {
        job_gen: u64,
        items: Vec<(String, u32, u32)>,
    },
    SettingLoaded {
        job_gen: u64,
        key: String,
        value: Option<serde_json::Value>,
    },
    BookStyleLoaded {
        job_gen: u64,
        book_id: String,
        style: Option<serde_json::Value>,
    },
    BookmarkSaved {
        job_gen: u64,
        ok: bool,
    },
    BookmarksLoaded {
        job_gen: u64,
        json: Vec<serde_json::Value>,
    },
    ProgressSaved {
        book_id: String,
        chapter_index: u32,
        locator: Locator,
        ok: bool,
    },
    ClearCacheDone {
        job_gen: u64,
        cleared_a: usize,
        cleared_b: usize,
        ok: bool,
    },
    ImageDecodeFailed {
        job_gen: u64,
        key: String,
        path: String,
        error: String,
    },
}

pub struct WorkerHandle {
    db_tx: mpsc::Sender<DbJob>,
    decode_tx: mpsc::Sender<DecodeJob>,
    queue: Arc<Mutex<VecDeque<UiEvent>>>,
    current_gen: Arc<AtomicU64>,
}

impl WorkerHandle {
    pub fn next_gen(&self) -> u64 {
        self.current_gen.fetch_add(1, Ordering::Relaxed) + 1
    }

    pub fn current_gen(&self) -> u64 {
        self.current_gen.load(Ordering::Relaxed)
    }

    pub fn bump_gen(&self) -> u64 {
        self.current_gen.fetch_add(1, Ordering::Relaxed) + 1
    }

    pub fn post_db(&self, job: DbJob) {
        let _ = self.db_tx.send(job);
    }

    pub fn post_decode(&self, job: DecodeJob) {
        let _ = self.decode_tx.send(job);
    }

    pub fn drain(&self) -> Vec<UiEvent> {
        let mut q = self.queue.lock().unwrap_or_else(|e| e.into_inner());
        q.drain(..).collect()
    }
}

fn push_event(queue: &Arc<Mutex<VecDeque<UiEvent>>>, hwnd_raw: isize, ev: UiEvent) {
    queue
        .lock()
        .unwrap_or_else(|e| e.into_inner())
        .push_back(ev);
    unsafe {
        let hwnd = HWND(hwnd_raw as *mut c_void);
        let _ = PostMessageW(Some(hwnd), WM_APP_CORE, WPARAM(0), LPARAM(0));
    }
}

pub fn start_workers(core: Arc<CoreEngine>, hwnd_raw: isize) -> WorkerHandle {
    let (db_tx, db_rx) = mpsc::channel::<DbJob>();
    let (decode_tx, decode_rx) = mpsc::channel::<DecodeJob>();
    let queue = Arc::new(Mutex::new(VecDeque::new()));
    let current_gen = Arc::new(AtomicU64::new(1));

    // Single serial DB/import worker: strict write ordering, zero UI-thread SQLite.
    {
        let q = queue.clone();
        let gen_handle = current_gen.clone();
        std::thread::Builder::new()
            .name("sv-db-worker".into())
            .spawn(move || {
                wic::init_com_mta();
                while let Ok(job) = db_rx.recv() {
                    match job {
                        DbJob::DiscoveryLoad { job_gen, force_refresh } => {
                            // Windows V2 discovery: same real core verbs as Android
                            // (jiuai channel + home fallback, lizi rank + home tags).
                            // Unwrap the core envelope once here so paint code sees plain data,
                            // or an {ok:false,error:{message}} object it can surface honestly.
                            let call = |verb: &str, args: serde_json::Value| -> serde_json::Value {
                                let req = serde_json::json!({ "v": 1, "verb": verb, "args": args }).to_string();
                                let out = serde_json::from_str::<serde_json::Value>(&core.invoke(&req))
                                    .unwrap_or(serde_json::Value::Null);
                                if out.get("ok").and_then(|b| b.as_bool()) == Some(true) {
                                    out.get("data").cloned().unwrap_or(serde_json::Value::Null)
                                } else {
                                    out
                                }
                            };
                            // Publish each rail as soon as it is ready: a slow/failing
                            // comic gateway must never hold the novel rail at "loading".
                            let novel = call("platform.jiuai.channel", serde_json::json!({ "channel": "boy", "refresh": force_refresh }));
                            let novel_home = call("platform.jiuai.home", serde_json::json!({ "refresh": force_refresh }));
                            let mut payload = serde_json::Map::new();
                            payload.insert("novel".into(), novel);
                            payload.insert("novel_home".into(), novel_home);
                            push_event(&q, hwnd_raw, UiEvent::DiscoveryLoaded {
                                job_gen,
                                raw: serde_json::Value::Object(payload.clone()).to_string(),
                            });
                            let rank = call("platform.lizi.rank", serde_json::json!({ "refresh": force_refresh }));
                            let comic_home = call("platform.lizi.home", serde_json::json!({ "refresh": force_refresh }));
                            payload.insert("comic".into(), rank);
                            payload.insert("comic_home".into(), comic_home);
                            push_event(&q, hwnd_raw, UiEvent::DiscoveryLoaded {
                                job_gen,
                                raw: serde_json::Value::Object(payload).to_string(),
                            });
                        }
                        DbJob::RefreshShelf { job_gen } => {
                            push_shelf(&core, &q, hwnd_raw, job_gen);
                        }
                        DbJob::ImportFile { job_gen, path } => {
                            let t0 = Instant::now();
                            let ext = path.extension().and_then(|s| s.to_str()).unwrap_or("").to_ascii_lowercase();
                            let res = if ext == "txt" {
                                match std::fs::read(&path) {
                                    Ok(bytes) => {
                                        let fname = path.file_name().map(|s| s.to_string_lossy().into_owned()).unwrap_or_else(|| "小说.txt".into());
                                        let key = path.to_string_lossy().to_string();
                                        core.import_local_txt(&fname, &bytes, Some(&key)).map_err(|e| e.to_string())
                                    }
                                    Err(e) => Err(format!("读取 TXT 失败：{}", e)),
                                }
                            } else if ext == "cbz" || ext == "zip" {
                                core.import_local_comic_zip(&path).map_err(|e| e.to_string())
                            } else {
                                // Try folder (dropped directories or extensionless): fallback message
                                Err(format!("不支持的文件格式：.{}（支持 .txt / .cbz / .zip，或直接把图片文件夹拖进来）", ext))
                            };
                            let took_ms = t0.elapsed().as_millis() as u64;
                            push_event(&q, hwnd_raw, UiEvent::ImportDone { job_gen, result: res, took_ms, is_folder: false });
                            push_shelf(&core, &q, hwnd_raw, gen_handle.load(Ordering::Relaxed));
                        }
                        DbJob::ImportFolder { job_gen, path } => {
                            let t0 = Instant::now();
                            let res = core.import_local_comic_folder(&path).map_err(|e| e.to_string());
                            let took_ms = t0.elapsed().as_millis() as u64;
                            push_event(&q, hwnd_raw, UiEvent::ImportDone { job_gen, result: res, took_ms, is_folder: true });
                            push_shelf(&core, &q, hwnd_raw, gen_handle.load(Ordering::Relaxed));
                        }
                        DbJob::OpenBook { job_gen, book_id } => {
                            let book = core.get_book_typed(&book_id).ok().flatten();
                            if let Some(b) = book {
                                let chapters = core.list_chapters_typed(&book_id).unwrap_or_default();
                                let progress = core.get_progress_typed(&book_id).ok().flatten();
                                push_event(&q, hwnd_raw, UiEvent::BookOpened { job_gen, book: b, chapters, progress });
                            }
                        }
                        DbJob::LoadChapter { job_gen, book_id, chapter_index } => {
                            let chapter = core.get_chapter_typed(&book_id, chapter_index, true).ok().flatten();
                            push_event(&q, hwnd_raw, UiEvent::ChapterLoaded { job_gen, chapter_index, chapter });
                        }
                        DbJob::SaveProgress { book_id, chapter_index, locator } => {
                            let ok = core.save_progress_typed(&book_id, chapter_index, locator).is_ok();
                            push_event(&q, hwnd_raw, UiEvent::ProgressSaved { book_id, chapter_index, locator, ok });
                        }
                        DbJob::SaveSetting { key, value } => {
                            let _ = core.set_setting_typed(&key, &value);
                        }
                        DbJob::RemoveBook { job_gen, book_id } => {
                            let _ = core.remove_book(&book_id);
                            push_shelf(&core, &q, hwnd_raw, job_gen);
                        }
                        DbJob::Barrier { tx } => { let _ = tx.send(()); }
                        DbJob::ClearCache { job_gen } => {
                            let (ca, cb, ok) = match core.clear_cache() {
                                Ok((a, b)) => (a, b, true),
                                Err(_) => (0, 0, false),
                            };
                            push_event(&q, hwnd_raw, UiEvent::ClearCacheDone { job_gen, cleared_a: ca, cleared_b: cb, ok });
                            push_shelf(&core, &q, hwnd_raw, job_gen);
                        }
                        DbJob::LoadSetting { job_gen, key } => {
                            let value = core.get_setting_typed(&key).ok().flatten();
                            push_event(&q, hwnd_raw, UiEvent::SettingLoaded { job_gen, key, value });
                        }
                        DbJob::SaveBookStyle { book_id, style } => {
                            let _ = core.handle_verb("book_style.set", &serde_json::json!({ "book_id": book_id, "style": style }));
                        }
                        DbJob::ClearBookStyle { book_id } => {
                            let _ = core.handle_verb("book_style.clear", &serde_json::json!({ "book_id": book_id }));
                        }
                        DbJob::LoadBookStyle { job_gen, book_id } => {
                            let style = core
                                .handle_verb("book_style.get", &serde_json::json!({ "book_id": book_id }))
                                .ok()
                                .and_then(|v| v.get("style").cloned())
                                .filter(|x| !x.is_null());
                            push_event(&q, hwnd_raw, UiEvent::BookStyleLoaded { job_gen, book_id, style });
                        }
                        DbJob::SaveBookmark { job_gen, book_id, chapter_index, locator, label } => {
                            let args = serde_json::json!({
                                "book_id": book_id,
                                "chapter_index": chapter_index,
                                "locator": locator,
                                "label": label,
                            });
                            let ok = core.handle_verb("bookmark.save", &args).is_ok();
                            push_event(&q, hwnd_raw, UiEvent::BookmarkSaved { job_gen, ok });
                        }
                        DbJob::ListBookmarks { job_gen, book_id } => {
                            let res = core.handle_verb("bookmark.list", &serde_json::json!({ "book_id": book_id })).ok();
                            let json = res.and_then(|v| v.get("bookmarks").and_then(|b| b.as_array()).cloned()).unwrap_or_default();
                            push_event(&q, hwnd_raw, UiEvent::BookmarksLoaded { job_gen, json });
                        }
                    }
                }
            })
            .expect("spawn db worker");
    }

    // Decode pool (3 threads), skips stale generations immediately for cancellation.
    let decode_rx = Arc::new(Mutex::new(decode_rx));
    for i in 0..3 {
        let q = queue.clone();
        let gen_handle = current_gen.clone();
        let rx = decode_rx.clone();
        std::thread::Builder::new()
            .name(format!("sv-decode-{}", i))
            .spawn(move || {
                wic::init_com_mta();
                loop {
                    let next = {
                        let guard = rx.lock().unwrap_or_else(|e| e.into_inner());
                        guard.recv()
                    };
                    let Ok(job) = next else { break };
                    let job_gen = match &job {
                        DecodeJob::Page { job_gen, .. } | DecodeJob::Window { job_gen, .. } | DecodeJob::Bounds { job_gen, .. } => *job_gen,
                    };
                    if gen_handle.load(Ordering::Relaxed) != job_gen {
                        continue; // cancelled by newer page/chapter view
                    }
                    match job {
                        DecodeJob::Page { job_gen, key, path, target_w } => {
                            let bounds = wic::read_bounds(&path);
                            if let Ok(info) = &bounds
                                && info.height > 4096 {
                                    if gen_handle.load(Ordering::Relaxed) == job_gen {
                                        push_event(&q, hwnd_raw, UiEvent::ImageDecodeFailed { job_gen, key, path, error: "源图高度超过4096px，按规则拒绝整图入GPU缓存（应走窗口切片）".to_string() });
                                    }
                                    continue;
                                }
                            match wic::decode_bgra(&path, target_w, None) {
                                Ok(img) => {
                                    if gen_handle.load(Ordering::Relaxed) == job_gen {
                                        push_event(&q, hwnd_raw, UiEvent::ImageReady {
                                            job_gen, key, width: img.width, height: img.height,
                                            src_top: img.src_top, src_height: img.src_height, pixels: img.pixels,
                                        });
                                    }
                                }
                                Err(e) => {
                                    if gen_handle.load(Ordering::Relaxed) == job_gen {
                                        push_event(&q, hwnd_raw, UiEvent::ImageDecodeFailed { job_gen, key, path, error: e });
                                    }
                                }
                            }
                        }
                        DecodeJob::Window { job_gen, key, path, src_top, src_height, target_w } => {
                            let info = wic::read_bounds(&path).ok();
                            if let Some(info) = info {
                                let x = 0;
                                let w = info.width;
                                let clip = (x, src_top, w, src_height);
                                match wic::decode_bgra(&path, target_w, Some(clip)) {
                                    Ok(img) => {
                                        if gen_handle.load(Ordering::Relaxed) == job_gen {
                                            push_event(&q, hwnd_raw, UiEvent::ImageReady {
                                                job_gen, key, width: img.width, height: img.height,
                                                src_top: img.src_top, src_height: img.src_height, pixels: img.pixels,
                                            });
                                        }
                                    }
                                    Err(e) => {
                                        if gen_handle.load(Ordering::Relaxed) == job_gen {
                                            push_event(&q, hwnd_raw, UiEvent::ImageDecodeFailed { job_gen, key, path, error: e });
                                        }
                                    }
                                }
                            }
                        }
                        DecodeJob::Bounds { job_gen, paths } => {
                            let mut items = Vec::new();
                            for p in paths {
                                if let Ok(b) = wic::read_bounds(&p) {
                                    items.push((p, b.width, b.height));
                                }
                                if gen_handle.load(Ordering::Relaxed) != job_gen { break; }
                            }
                            if gen_handle.load(Ordering::Relaxed) == job_gen {
                                push_event(&q, hwnd_raw, UiEvent::BoundsReady { job_gen, items });
                            }
                        }
                    }
                }
            })
            .expect("spawn decode worker");
    }

    WorkerHandle {
        db_tx,
        decode_tx,
        queue,
        current_gen,
    }
}

fn push_shelf(
    core: &Arc<CoreEngine>,
    q: &Arc<Mutex<VecDeque<UiEvent>>>,
    hwnd_raw: isize,
    job_gen: u64,
) {
    if let Ok(books) = core.list_books_typed(None) {
        let mut progress = HashMap::new();
        for b in &books {
            if let Ok(Some(p)) = core.get_progress_typed(&b.id) {
                progress.insert(b.id.clone(), p);
            }
        }
        push_event(
            q,
            hwnd_raw,
            UiEvent::ShelfLoaded {
                job_gen,
                books,
                progress,
            },
        );
    }
}
