//! CoreEngine: typed Rust API (Windows in-process) + versioned JSON command envelope (JNI).
//!
//! JSON envelope:
//! request:  {"v":1,"verb":"library.list","args":{...}}
//! ok:       {"ok":true,"v":1,"data":...}
//! error:    {"ok":false,"v":1,"error":{"code":"SNAKE_CASE","message":"中文说明"}}
//!
//! Large image bytes never cross the envelope; page lists are file paths.

use crate::domain::{
    BookRecord, BookmarkRecord, ChapterMeta, ChapterRecord, ContentKind, DomainError, Locator,
    ProgressRecord, stable_book_id, stable_id,
};
use crate::local_comic::{
    ComicImportError, abs_path, group_rel_paths, image_ext_lower, is_safe_zip_rel,
    list_folder_images, stage_comic_zip,
};
use crate::local_import::{LocalImportError, import_txt};
use crate::storage::{SCHEMA_VERSION, Storage, StorageError, now_ms};
use base64::Engine as _;
use base64::engine::general_purpose::STANDARD as BASE64_STANDARD;
use serde_json::{Value, json};
use std::collections::HashMap;
use std::fmt;
use std::fs;
use std::path::{Path, PathBuf};
use std::sync::{Arc, Mutex, OnceLock};

pub const MAX_TXT_FILE_BYTES: u64 = 512 * 1024 * 1024;

#[derive(Debug)]
pub enum EngineError {
    Storage(StorageError),
    Domain(DomainError),
    Comic(ComicImportError),
    TxtImport(LocalImportError),
    BadRequest(String),
    FileTooLarge(String),
    FileNotFound(String),
    Io(String),
}

impl EngineError {
    pub fn code(&self) -> &str {
        match self {
            Self::Storage(e) => e.code(),
            Self::Domain(e) => e.code(),
            Self::Comic(e) => e.code(),
            Self::TxtImport(LocalImportError::Empty) => "TXT_EMPTY",
            Self::TxtImport(LocalImportError::NoReadableText) => "TXT_NO_READABLE_TEXT",
            Self::BadRequest(_) => "BAD_ARGUMENT",
            Self::FileTooLarge(_) => "FILE_TOO_LARGE",
            Self::FileNotFound(_) => "FILE_NOT_FOUND",
            Self::Io(_) => "IO_ERROR",
        }
    }
}

impl fmt::Display for EngineError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            Self::Storage(e) => write!(f, "{e}"),
            Self::Domain(e) => write!(f, "{e}"),
            Self::Comic(e) => write!(f, "{e}"),
            Self::TxtImport(e) => write!(f, "{e}"),
            Self::BadRequest(msg) => write!(f, "参数错误：{msg}"),
            Self::FileTooLarge(msg) => write!(f, "文件过大超出导入安全上限：{msg}"),
            Self::FileNotFound(msg) => write!(f, "文件不存在或不可读：{msg}"),
            Self::Io(msg) => write!(f, "文件操作失败：{msg}"),
        }
    }
}
impl std::error::Error for EngineError {}
impl From<StorageError> for EngineError {
    fn from(e: StorageError) -> Self {
        Self::Storage(e)
    }
}
impl From<DomainError> for EngineError {
    fn from(e: DomainError) -> Self {
        Self::Domain(e)
    }
}
impl From<ComicImportError> for EngineError {
    fn from(e: ComicImportError) -> Self {
        Self::Comic(e)
    }
}
impl From<LocalImportError> for EngineError {
    fn from(e: LocalImportError) -> Self {
        Self::TxtImport(e)
    }
}
impl From<serde_json::Error> for EngineError {
    fn from(e: serde_json::Error) -> Self {
        Self::Storage(StorageError::Json(e))
    }
}

pub struct CoreEngine {
    storage_root: PathBuf,
    storage: Mutex<Storage>,
}

/// RAII rollback guard: if not committed, restores backup dir or removes new dir.
struct PublishGuard {
    final_dir: PathBuf,
    backup_dir: Option<PathBuf>,
    committed: bool,
}

impl Drop for PublishGuard {
    fn drop(&mut self) {
        if self.committed {
            return;
        }
        let _ = fs::remove_dir_all(&self.final_dir);
        if let Some(bak) = &self.backup_dir
            && bak.exists()
        {
            let _ = fs::rename(bak, &self.final_dir);
        }
    }
}

impl CoreEngine {
    pub fn open(root_dir: impl AsRef<Path>) -> Result<Arc<Self>, EngineError> {
        let root = abs_path(root_dir.as_ref());
        let storage = Storage::open(&root)?;
        Ok(Arc::new(Self {
            storage_root: root,
            storage: Mutex::new(storage),
        }))
    }

    pub fn root_dir(&self) -> &Path {
        &self.storage_root
    }

    fn with_storage<T>(
        &self,
        f: impl FnOnce(&Storage) -> Result<T, EngineError>,
    ) -> Result<T, EngineError> {
        let guard = self
            .storage
            .lock()
            .unwrap_or_else(|poisoned| poisoned.into_inner());
        f(&guard)
    }

    pub fn import_local_txt(
        &self,
        filename: &str,
        bytes: &[u8],
        source_key: Option<&str>,
    ) -> Result<BookRecord, EngineError> {
        let parsed = import_txt(filename, bytes)?;
        let key = source_key.unwrap_or(filename);
        let book_id = stable_book_id(ContentKind::Text, key);
        self.with_storage(|st| {
            let existing = st.get_book(&book_id)?;
            let now = now_ms();
            let created = existing.as_ref().map(|b| b.created_at_ms).unwrap_or(now);
            let last_read = existing.as_ref().and_then(|b| b.last_read_at_ms);
            let chapters: Vec<ChapterRecord> = parsed
                .chapters
                .iter()
                .enumerate()
                .map(|(idx, ch)| ChapterRecord {
                    book_id: book_id.clone(),
                    chapter_index: idx as u32,
                    title: ch.title.clone(),
                    char_count: ch.char_count as u64,
                    content_text: parsed.chapter_text(ch).to_string(),
                    page_count: 0,
                    pages: Vec::new(),
                })
                .collect();
            let book = BookRecord {
                id: book_id.clone(),
                kind: ContentKind::Text,
                title: parsed.title.clone(),
                author: None,
                source_path: Some(key.to_string()),
                asset_dir: None,
                cover_path: None,
                chapter_count: chapters.len() as u32,
                page_count_total: None,
                char_count_total: Some(parsed.char_count as u64),
                created_at_ms: created,
                updated_at_ms: now,
                last_read_at_ms: last_read,
            };
            st.upsert_book_with_chapters(&book, &chapters)?;
            Ok(book)
        })
    }

    pub fn import_local_comic_zip(&self, zip_path: &Path) -> Result<BookRecord, EngineError> {
        self.import_local_comic_zip_with_source(zip_path, None, None)
    }

    pub fn import_local_comic_zip_with_source(
        &self,
        zip_path: &Path,
        source_key: Option<&str>,
        title_override: Option<&str>,
    ) -> Result<BookRecord, EngineError> {
        let abs = abs_path(zip_path);
        if !abs.is_file() {
            return Err(EngineError::FileNotFound(
                abs.to_string_lossy().into_owned(),
            ));
        }
        let key = source_key
            .map(str::to_string)
            .unwrap_or_else(|| abs.to_string_lossy().into_owned());
        let book_id = stable_book_id(ContentKind::Image, &key);
        let imported_root = self.storage_root.join("imported");
        fs::create_dir_all(&imported_root).map_err(|e| EngineError::Io(e.to_string()))?;

        let tmp_dir = imported_root.join(format!(".tmp-{book_id}"));
        if tmp_dir.exists() {
            let _ = fs::remove_dir_all(&tmp_dir);
        }
        let mut staged = stage_comic_zip(&abs, &tmp_dir)?;
        if let Some(t) = title_override.map(str::trim).filter(|s| !s.is_empty()) {
            staged.title = t.to_string();
        }
        let title_for_book = staged.title.clone();
        self.publish_staged_to_book(&book_id, &tmp_dir, &key, &title_for_book, |dir| {
            staged
                .chapters
                .iter()
                .map(|ch| chapter_from_names(&book_id, dir, 0, &ch.title, &ch.file_names))
                .enumerate()
                .map(|(idx, mut ch)| {
                    ch.chapter_index = idx as u32;
                    ch
                })
                .collect::<Vec<_>>()
        })
    }

    fn publish_staged_to_book(
        &self,
        book_id: &str,
        tmp_dir: &Path,
        key: &str,
        title: &str,
        make_chapters: impl FnOnce(&Path) -> Vec<ChapterRecord>,
    ) -> Result<BookRecord, EngineError> {
        let imported_root = self.storage_root.join("imported");
        let final_dir = imported_root.join(book_id);
        let bak_dir = imported_root.join(format!(".bak-{book_id}"));
        if bak_dir.exists() {
            let _ = fs::remove_dir_all(&bak_dir);
        }
        let had_old = final_dir.exists();
        if had_old && let Err(e) = fs::rename(&final_dir, &bak_dir) {
            let _ = fs::remove_dir_all(tmp_dir);
            return Err(EngineError::Io(format!("备份旧导入目录失败：{e}")));
        }
        if let Err(e) = fs::rename(tmp_dir, &final_dir) {
            if had_old {
                let _ = fs::rename(&bak_dir, &final_dir);
            }
            let _ = fs::remove_dir_all(tmp_dir);
            return Err(EngineError::Io(format!("发布导入目录失败：{e}")));
        }
        let mut guard = PublishGuard {
            final_dir: final_dir.clone(),
            backup_dir: if had_old { Some(bak_dir.clone()) } else { None },
            committed: false,
        };

        let db_result = self.with_storage(|st| {
            let existing = st.get_book(book_id)?;
            let now = now_ms();
            let created = existing.as_ref().map(|b| b.created_at_ms).unwrap_or(now);
            let last_read = existing.as_ref().and_then(|b| b.last_read_at_ms);
            let chapters = make_chapters(&final_dir);
            let total_pages: u64 = chapters.iter().map(|c| u64::from(c.page_count)).sum();
            let cover = chapters.first().and_then(|c| c.pages.first().cloned());
            let book = BookRecord {
                id: book_id.to_string(),
                kind: ContentKind::Image,
                title: title.to_string(),
                author: None,
                source_path: Some(key.to_string()),
                asset_dir: Some(final_dir.to_string_lossy().into_owned()),
                cover_path: cover,
                chapter_count: chapters.len() as u32,
                page_count_total: Some(total_pages),
                char_count_total: None,
                created_at_ms: created,
                updated_at_ms: now,
                last_read_at_ms: last_read,
            };
            st.upsert_book_with_chapters(&book, &chapters)?;
            Ok(book)
        });

        match db_result {
            Ok(book) => {
                guard.committed = true;
                if had_old {
                    let _ = fs::remove_dir_all(&bak_dir);
                }
                Ok(book)
            }
            Err(e) => Err(e), // guard Drop restores backup / removes partial final_dir
        }
    }

    /// Import files already streamed by the platform shell (for example SAF
    /// DocumentTree) into staging_dir. entries is (logical_name, staged_file).
    /// Rust owns validation, natural sort/grouping, atomic publish and DB writes.
    pub fn import_local_staged_files(
        &self,
        title: &str,
        source_key: &str,
        staging_dir: &Path,
        entries: &[(String, String)],
    ) -> Result<BookRecord, EngineError> {
        if entries.is_empty() {
            return Err(EngineError::Comic(ComicImportError::NoReadablePages));
        }
        if staging_dir
            .components()
            .any(|c| matches!(c, std::path::Component::ParentDir))
        {
            return Err(EngineError::BadRequest("staging_dir 不能包含 ..".into()));
        }
        let mut name_to_file: HashMap<String, String> = HashMap::new();
        let mut names = Vec::new();
        for (name, file) in entries {
            if image_ext_lower(name).is_none() {
                return Err(EngineError::BadRequest(format!(
                    "包含不支持的图片类型：{name}"
                )));
            }
            if !is_safe_zip_rel(name) {
                return Err(EngineError::BadRequest(format!("不安全的相对名称：{name}")));
            }
            if file.is_empty()
                || file.contains('/')
                || file.contains('\\')
                || file == "."
                || file == ".."
            {
                return Err(EngineError::BadRequest(format!(
                    "staging 文件名不合法：{file}"
                )));
            }
            if name_to_file.insert(name.clone(), file.clone()).is_some() {
                return Err(EngineError::BadRequest(format!("相对名称重复：{name}")));
            }
            let src = staging_dir.join(file);
            if !src.is_file() {
                return Err(EngineError::FileNotFound(
                    src.to_string_lossy().into_owned(),
                ));
            }
            names.push(name.clone());
        }

        let clean_title = if title.trim().is_empty() {
            "本地漫画"
        } else {
            title.trim()
        };
        let key = if source_key.trim().is_empty() {
            staging_dir.to_string_lossy().into_owned()
        } else {
            source_key.to_string()
        };
        let book_id = stable_book_id(ContentKind::Image, &key);
        let imported_root = self.storage_root.join("imported");
        fs::create_dir_all(&imported_root).map_err(|e| EngineError::Io(e.to_string()))?;
        let tmp_target = imported_root.join(format!(".tmp-{book_id}"));
        if tmp_target.exists() {
            fs::remove_dir_all(&tmp_target).map_err(|e| EngineError::Io(e.to_string()))?;
        }
        fs::create_dir_all(&tmp_target).map_err(|e| EngineError::Io(e.to_string()))?;

        let grouped = group_rel_paths(&names, clean_title);
        let move_result: Result<(), EngineError> = (|| {
            for (ch_idx, (_, group_names)) in grouped.iter().enumerate() {
                for (p_idx, name) in group_names.iter().enumerate() {
                    let staged_file = name_to_file
                        .get(name)
                        .ok_or_else(|| EngineError::BadRequest("内部名称映射缺失".into()))?;
                    let ext = image_ext_lower(name).unwrap_or_else(|| "jpg".into());
                    let dst_name = format!("c{:04}_p{:06}.{}", ch_idx + 1, p_idx + 1, ext);
                    let src = staging_dir.join(staged_file);
                    let dst = tmp_target.join(&dst_name);
                    if fs::rename(&src, &dst).is_err() {
                        fs::copy(&src, &dst)
                            .map_err(|e| EngineError::Io(format!("迁移暂存图片失败：{e}")))?;
                        fs::remove_file(&src).map_err(|e| EngineError::Io(e.to_string()))?;
                    }
                }
            }
            Ok(())
        })();
        if let Err(e) = move_result {
            let _ = fs::remove_dir_all(&tmp_target);
            return Err(e);
        }
        let _ = fs::remove_dir(staging_dir);

        let book_id_for_closure = book_id.clone();
        self.publish_staged_to_book(&book_id, &tmp_target, &key, clean_title, move |dir| {
            let mut out = Vec::new();
            for (ch_idx, (ch_title, group_names)) in grouped.iter().enumerate() {
                let names_for_ch: Vec<String> = group_names
                    .iter()
                    .enumerate()
                    .map(|(p_idx, name)| {
                        let ext = image_ext_lower(name).unwrap_or_else(|| "jpg".into());
                        format!("c{:04}_p{:06}.{}", ch_idx + 1, p_idx + 1, ext)
                    })
                    .collect();
                out.push(chapter_from_names(
                    &book_id_for_closure,
                    dir,
                    ch_idx as u32,
                    ch_title,
                    &names_for_ch,
                ));
            }
            out
        })
    }

    pub fn import_local_comic_folder(&self, folder: &Path) -> Result<BookRecord, EngineError> {
        let abs = abs_path(folder);
        let fc = list_folder_images(&abs)?;
        let key = abs.to_string_lossy().into_owned();
        let book_id = stable_book_id(ContentKind::Image, &key);
        self.with_storage(|st| {
            let existing = st.get_book(&book_id)?;
            let now = now_ms();
            let created = existing.as_ref().map(|b| b.created_at_ms).unwrap_or(now);
            let last_read = existing.as_ref().and_then(|b| b.last_read_at_ms);
            let page_count = fc.page_paths.len() as u32;
            let ch = ChapterRecord {
                book_id: book_id.clone(),
                chapter_index: 0,
                title: fc.title.clone(),
                char_count: 0,
                content_text: String::new(),
                page_count,
                pages: fc.page_paths.clone(),
            };
            let book = BookRecord {
                id: book_id.clone(),
                kind: ContentKind::Image,
                title: fc.title.clone(),
                author: None,
                source_path: Some(key.clone()),
                asset_dir: None,
                cover_path: fc.page_paths.first().cloned(),
                chapter_count: 1,
                page_count_total: Some(u64::from(page_count)),
                char_count_total: None,
                created_at_ms: created,
                updated_at_ms: now,
                last_read_at_ms: last_read,
            };
            st.upsert_book_with_chapters(&book, &[ch])?;
            Ok(book)
        })
    }

    // Remove book from library DB (cascades progress/bookmarks/chapters).
    // Deletes extracted assets ONLY if asset_dir is exactly our managed folder
    // <storage_root>/imported/<book_id>. Never touches source_path or user folders.
    // ---------------- Typed Rust API for Windows in-process shell (no JSON roundtrip) ----------------

    pub fn list_books_typed(
        &self,
        kind: Option<ContentKind>,
    ) -> Result<Vec<BookRecord>, EngineError> {
        self.with_storage(|st| Ok(st.list_books(kind)?))
    }

    pub fn get_book_typed(&self, book_id: &str) -> Result<Option<BookRecord>, EngineError> {
        self.with_storage(|st| Ok(st.get_book(book_id)?))
    }

    pub fn list_chapters_typed(&self, book_id: &str) -> Result<Vec<ChapterMeta>, EngineError> {
        self.with_storage(|st| Ok(st.list_chapter_meta(book_id)?))
    }

    pub fn get_chapter_typed(
        &self,
        book_id: &str,
        chapter_index: u32,
        include_text: bool,
    ) -> Result<Option<ChapterRecord>, EngineError> {
        self.with_storage(|st| Ok(st.get_chapter(book_id, chapter_index, include_text)?))
    }

    pub fn get_progress_typed(&self, book_id: &str) -> Result<Option<ProgressRecord>, EngineError> {
        self.with_storage(|st| Ok(st.get_progress(book_id)?))
    }

    pub fn save_progress_typed(
        &self,
        book_id: &str,
        chapter_index: u32,
        locator: Locator,
    ) -> Result<ProgressRecord, EngineError> {
        self.with_storage(|st| {
            let book = st
                .get_book(book_id)?
                .ok_or_else(|| StorageError::BookNotFound(book_id.to_string()))?;
            let rec = ProgressRecord {
                book_id: book_id.to_string(),
                kind: book.kind,
                chapter_index,
                locator,
                updated_at_ms: now_ms(),
            };
            st.save_progress(&rec)?;
            Ok(rec)
        })
    }

    pub fn get_setting_typed(&self, key: &str) -> Result<Option<Value>, EngineError> {
        self.with_storage(|st| Ok(st.get_setting(key)?))
    }

    pub fn set_setting_typed(&self, key: &str, value: &Value) -> Result<(), EngineError> {
        self.with_storage(|st| {
            st.set_setting(key, value)?;
            Ok(())
        })
    }

    pub fn remove_book(&self, book_id: &str) -> Result<bool, EngineError> {
        let removed = self.with_storage(|st| Ok(st.remove_book(book_id)?))?;
        if let Some(book) = &removed
            && let Some(asset) = &book.asset_dir
        {
            let expected = self.storage_root.join("imported").join(book_id);
            if Path::new(asset) == expected {
                let _ = fs::remove_dir_all(&expected);
            }
        }
        Ok(removed.is_some())
    }

    pub fn clear_cache(&self) -> Result<(usize, usize), EngineError> {
        let counts = self.with_storage(|st| Ok(st.clear_cache()?))?;
        let cache_dir = self.storage_root.join("cache");
        if cache_dir.is_dir()
            && let Ok(rd) = fs::read_dir(&cache_dir)
        {
            for entry in rd.flatten() {
                let p = entry.path();
                if p.is_dir() {
                    let _ = fs::remove_dir_all(&p);
                } else {
                    let _ = fs::remove_file(&p);
                }
            }
        }
        Ok(counts)
    }

    fn save_progress_json(&self, args: &Value) -> Result<ProgressRecord, EngineError> {
        let book_id = req_str(args, "book_id")?;
        let chapter_index = req_u32(args, "chapter_index")?;
        let loc_val = args
            .get("locator")
            .cloned()
            .ok_or_else(|| EngineError::BadRequest("缺少 locator".into()))?;
        let locator: Locator = serde_json::from_value(loc_val)
            .map_err(|e| EngineError::BadRequest(format!("locator 格式不正确：{e}")))?;
        let updated_at_ms = args
            .get("updated_at_ms")
            .and_then(Value::as_i64)
            .unwrap_or_else(now_ms);
        self.with_storage(|st| {
            let book = st
                .get_book(&book_id)?
                .ok_or_else(|| StorageError::BookNotFound(book_id.clone()))?;
            let rec = ProgressRecord {
                book_id: book_id.clone(),
                kind: book.kind,
                chapter_index,
                locator,
                updated_at_ms,
            };
            st.save_progress(&rec)?;
            Ok(rec)
        })
    }

    pub fn handle_verb(&self, verb: &str, args: &Value) -> Result<Value, EngineError> {
        match verb {
            "core.init" | "core.health" => self.with_storage(|st| {
                Ok(json!({
                    "schema_version": SCHEMA_VERSION,
                    "app_id": crate::APP_ID,
                    "core_version": env!("CARGO_PKG_VERSION"),
                    "storage_root": self.storage_root.to_string_lossy(),
                    "user_db": st.user_db_path().to_string_lossy(),
                    "cache_db": st.cache_db_path().to_string_lossy(),
                    "counts": st.counts()?,
                    "supported_locators": ["char_offset", "page_offset"],
                }))
            }),
            "library.list" => {
                let kind = match args.get("kind").and_then(Value::as_str) {
                    None | Some("") => None,
                    Some("text") => Some(ContentKind::Text),
                    Some("image") => Some(ContentKind::Image),
                    Some(other) => {
                        return Err(EngineError::BadRequest(format!("未知作品类型 {other}")));
                    }
                };
                let (books, progress_map) =
                    self.with_storage(|st| Ok((st.list_books(kind)?, st.list_progress_map()?)))?;
                Ok(json!({ "books": books, "progress": progress_map }))
            }
            "library.get" => {
                let id = req_str(args, "book_id")?;
                let book = self.with_storage(|st| Ok(st.get_book(&id)?))?;
                Ok(json!({ "book": book }))
            }
            "library.chapters" => {
                let id = req_str(args, "book_id")?;
                let chapters = self.with_storage(|st| Ok(st.list_chapter_meta(&id)?))?;
                Ok(json!({ "chapters": chapters }))
            }
            "library.chapter" => {
                let id = req_str(args, "book_id")?;
                let ci = req_u32(args, "chapter_index")?;
                let include_text = args
                    .get("include_text")
                    .and_then(Value::as_bool)
                    .unwrap_or(false);
                let ch = self.with_storage(|st| Ok(st.get_chapter(&id, ci, include_text)?))?;
                Ok(json!({ "chapter": ch }))
            }
            "library.search" => {
                // 本地书全文搜索：直接检索 chapters.content_text（导入时即已落库）。
                // 与 online.search_cached（只扫 cache/chapters 的在线阅读缓存）是两条独立通路。
                let id = req_str(args, "book_id")?;
                let q = req_str(args, "q")?;
                let limit = args.get("limit").and_then(Value::as_u64).unwrap_or(50) as usize;
                let items = self.with_storage(|st| Ok(st.search_chapters(&id, &q, limit)?))?;
                Ok(json!({ "items": items }))
            }
            "library.remove" => {
                let id = req_str(args, "book_id")?;
                let removed = self.remove_book(&id)?;
                Ok(json!({ "removed": removed }))
            }
            "progress.save" => {
                let rec = self.save_progress_json(args)?;
                Ok(json!({ "progress": rec }))
            }
            "progress.get" => {
                let id = req_str(args, "book_id")?;
                let p = self.with_storage(|st| Ok(st.get_progress(&id)?))?;
                Ok(json!({ "progress": p }))
            }
            "bookmark.save" => {
                let book_id = req_str(args, "book_id")?;
                let chapter_index = req_u32(args, "chapter_index")?;
                let loc_val = args
                    .get("locator")
                    .cloned()
                    .ok_or_else(|| EngineError::BadRequest("缺少 locator".into()))?;
                let locator: Locator = serde_json::from_value(loc_val)
                    .map_err(|e| EngineError::BadRequest(format!("locator 格式不正确：{e}")))?;
                let created_at_ms = args
                    .get("created_at_ms")
                    .and_then(Value::as_i64)
                    .unwrap_or_else(now_ms);
                let id = args
                    .get("id")
                    .and_then(Value::as_str)
                    .map(str::to_string)
                    .unwrap_or_else(|| {
                        stable_id("bm", &format!("{book_id}:{chapter_index}:{created_at_ms}"))
                    });
                let label = args
                    .get("label")
                    .and_then(Value::as_str)
                    .unwrap_or("")
                    .to_string();
                let bm = BookmarkRecord {
                    id,
                    book_id,
                    chapter_index,
                    locator,
                    label,
                    created_at_ms,
                };
                self.with_storage(|st| {
                    st.save_bookmark(&bm)?;
                    Ok(())
                })?;
                Ok(json!({ "bookmark": bm }))
            }
            "bookmark.list" => {
                let id = req_str(args, "book_id")?;
                let list = self.with_storage(|st| Ok(st.list_bookmarks(&id)?))?;
                Ok(json!({ "bookmarks": list }))
            }
            "bookmark.delete" => {
                let id = req_str(args, "id")?;
                let deleted = self.with_storage(|st| Ok(st.delete_bookmark(&id)?))?;
                Ok(json!({ "deleted": deleted }))
            }
            "settings.set" => {
                let key = req_str(args, "key")?;
                let value = args
                    .get("value")
                    .cloned()
                    .ok_or_else(|| EngineError::BadRequest("缺少 value".into()))?;
                self.with_storage(|st| {
                    st.set_setting(&key, &value)?;
                    Ok(())
                })?;
                Ok(json!({ "saved": true }))
            }
            "settings.get" => {
                let key = req_str(args, "key")?;
                let value = self.with_storage(|st| Ok(st.get_setting(&key)?))?;
                Ok(json!({ "value": value }))
            }
            "platform.lizi.search" => {
                let keyword = req_str(args, "q")?;
                let page = args.get("page").and_then(Value::as_u64).unwrap_or(1) as u32;
                let items =
                    crate::platforms::lizi::search(&keyword, page).map_err(EngineError::Io)?;
                Ok(json!({ "platform": "lizi", "items": items }))
            }
            "platform.lizi.home" => {
                let refresh = args
                    .get("refresh")
                    .and_then(Value::as_bool)
                    .unwrap_or(false);
                let out = crate::platforms::lizi::home(&self.storage_root, refresh)
                    .map_err(EngineError::Io)?;
                let mut m = json!({ "platform": "lizi" })
                    .as_object()
                    .cloned()
                    .unwrap_or_default();
                if let Some(o) = out.as_object() {
                    for (k, v) in o {
                        m.insert(k.clone(), v.clone());
                    }
                }
                Ok(Value::Object(m))
            }
            "platform.lizi.rank" => {
                let refresh = args
                    .get("refresh")
                    .and_then(Value::as_bool)
                    .unwrap_or(false);
                let out = crate::platforms::lizi::rank(&self.storage_root, refresh)
                    .map_err(EngineError::Io)?;
                let mut m = json!({ "platform": "lizi" })
                    .as_object()
                    .cloned()
                    .unwrap_or_default();
                if let Some(o) = out.as_object() {
                    for (k, v) in o {
                        m.insert(k.clone(), v.clone());
                    }
                }
                Ok(Value::Object(m))
            }
            "platform.jiuai.home" => {
                let refresh = args
                    .get("refresh")
                    .and_then(Value::as_bool)
                    .unwrap_or(false);
                let out = crate::platforms::jiuai::mobile_home_cached(&self.storage_root, refresh)
                    .map_err(EngineError::Io)?;
                let mut m = json!({ "platform": "jiuai" })
                    .as_object()
                    .cloned()
                    .unwrap_or_default();
                if let Some(o) = out.as_object() {
                    for (k, v) in o {
                        m.insert(k.clone(), v.clone());
                    }
                }
                Ok(Value::Object(m))
            }
            "platform.jiuai.sort" => {
                let cat_path = req_str(args, "category_path")?;
                let refresh = args
                    .get("refresh")
                    .and_then(Value::as_bool)
                    .unwrap_or(false);
                let page = args.get("page").and_then(Value::as_u64).unwrap_or(1) as u32;
                let out = crate::platforms::jiuai::sort_page_cached(
                    &self.storage_root,
                    &cat_path,
                    page,
                    refresh,
                )
                .map_err(EngineError::Io)?;
                let mut m = json!({ "platform": "jiuai" })
                    .as_object()
                    .cloned()
                    .unwrap_or_default();
                if let Some(o) = out.as_object() {
                    for (k, v) in o {
                        m.insert(k.clone(), v.clone());
                    }
                }
                Ok(Value::Object(m))
            }
            "platform.jiuai.channel" => {
                let channel = req_str(args, "channel")?;
                let refresh = args
                    .get("refresh")
                    .and_then(Value::as_bool)
                    .unwrap_or(false);
                let out = crate::platforms::jiuai::channel_home_cached(
                    &self.storage_root,
                    &channel,
                    refresh,
                )
                .map_err(EngineError::Io)?;
                let mut m = json!({ "platform": "jiuai", "channel": channel })
                    .as_object()
                    .cloned()
                    .unwrap_or_default();
                if let Some(o) = out.as_object() {
                    for (k, v) in o {
                        m.insert(k.clone(), v.clone());
                    }
                }
                Ok(Value::Object(m))
            }
            "platform.jiuai.rank" => {
                let refresh = args
                    .get("refresh")
                    .and_then(Value::as_bool)
                    .unwrap_or(false);
                let idx = args.get("index").and_then(Value::as_u64).unwrap_or(0) as usize;
                let page = args.get("page").and_then(Value::as_u64).unwrap_or(1) as u32;
                let sections = crate::platforms::jiuai::RANK_SECTIONS;
                if idx >= sections.len() {
                    return Err(EngineError::BadRequest(format!(
                        "榜单序号 {idx} 越界（共 {} 个）",
                        sections.len()
                    )));
                }
                let out = crate::platforms::jiuai::rank_page_cached(
                    &self.storage_root,
                    sections[idx],
                    page,
                    refresh,
                )
                .map_err(EngineError::Io)?;
                let mut m = json!({ "platform": "jiuai" })
                    .as_object()
                    .cloned()
                    .unwrap_or_default();
                if let Some(o) = out.as_object() {
                    for (k, v) in o {
                        m.insert(k.clone(), v.clone());
                    }
                }
                Ok(Value::Object(m))
            }
            "platform.lizi.detail" => {
                let id = req_str(args, "item_id")?;
                let d = crate::platforms::lizi::detail(&id).map_err(EngineError::Io)?;
                Ok(json!({ "detail": d }))
            }
            "platform.lizi.chapter" => {
                let cid = req_str(args, "chapter_id")?;
                let images =
                    crate::platforms::lizi::chapter_images(&cid).map_err(EngineError::Io)?;
                Ok(json!({ "images": images }))
            }
            "platform.jiuai.toc" => {
                let id = req_str(args, "item_id")?;
                let chs = crate::platforms::jiuai::novel_toc(&id).map_err(EngineError::Io)?;
                Ok(json!({ "chapters": chs }))
            }
            "online.novel.toc" => {
                let id = req_str(args, "item_id")?;
                let refresh = args
                    .get("refresh")
                    .and_then(Value::as_bool)
                    .unwrap_or(false);
                // 目录磁盘缓存（TTL 24h）：站不稳时仍能打开目录。
                let key = format!("jiuai:toc:{id}");
                if !refresh
                    && let Some(cc) = crate::platforms::cache::read_cache(&self.storage_root, &key)
                    && crate::platforms::cache::cache_is_fresh(
                        cc.fetched_at_ms,
                        crate::platforms::cache::HOME_TTL_MS,
                    )
                    && let Ok(v) = serde_json::from_slice::<Value>(&cc.body)
                {
                    return Ok(v);
                }
                match crate::platforms::jiuai::novel_toc(&id) {
                    Ok(chs) => {
                        let items: Vec<serde_json::Value> = chs
                            .iter()
                            .map(|ch| {
                                json!({
                                    "url_path": ch.url_path,
                                    "title": ch.title,
                                })
                            })
                            .collect();
                        let out = json!({ "chapters": items, "total": items.len() });
                        let _ = crate::platforms::cache::write_cache(
                            &self.storage_root,
                            &key,
                            &serde_json::to_vec(&out).unwrap_or_default(),
                        );
                        Ok(out)
                    }
                    Err(e) => {
                        if let Some(cc) =
                            crate::platforms::cache::read_cache(&self.storage_root, &key)
                            && let Ok(v) = serde_json::from_slice::<Value>(&cc.body)
                        {
                            return Ok(v);
                        }
                        Err(EngineError::Io(e))
                    }
                }
            }
            "platform.jiuai.content" => {
                let path = req_str(args, "chapter_path")?;
                let refresh = args
                    .get("refresh")
                    .and_then(Value::as_bool)
                    .unwrap_or(false);
                let text = crate::platforms::jiuai::novel_chapter_content_cached(
                    &self.storage_root,
                    &path,
                    refresh,
                )
                .map_err(EngineError::Io)?;
                Ok(json!({ "content": text }))
            }
            "online.cache_novel" => {
                // 用户指令「不一定全本缓存」：只拉目录（轻量），正文阅读时按需逐章取。
                let platform = req_str(args, "platform")?;
                let item_id = req_str(args, "item_id")?;
                if platform != "jiuai" {
                    return Err(EngineError::BadRequest("仅支持就爱文学直连".into()));
                }
                let chs = crate::platforms::jiuai::novel_toc(&item_id).map_err(EngineError::Io)?;
                let items: Vec<serde_json::Value> = chs
                    .iter()
                    .map(|ch| {
                        json!({
                            "url_path": ch.url_path,
                            "title": ch.title,
                        })
                    })
                    .collect();
                Ok(
                    json!({ "chapters": items, "total": items.len(), "platform": platform, "item_id": item_id }),
                )
            }
            "online.comic.detail" => {
                let item_id = req_str(args, "item_id")?;
                let d = crate::platforms::lizi::detail(&item_id).map_err(EngineError::Io)?;
                let chs: Vec<serde_json::Value> = d
                    .chapters
                    .iter()
                    .map(|c| {
                        json!({
                            "id": c.id, "name": c.name,
                        })
                    })
                    .collect();
                Ok(
                    json!({ "book_id": d.id, "title": d.title, "cover_url": d.cover_url,
                           "author": d.author, "chapters": chs, "chapter_count": chs.len() }),
                )
            }
            "online.comic.images" => {
                let chapter_id = req_str(args, "chapter_id")?;
                let images =
                    crate::platforms::lizi::chapter_images(&chapter_id).map_err(EngineError::Io)?;
                Ok(json!({ "images": images }))
            }
            "online.search_cached" => {
                // 全文搜索：只检索已缓存的章节（cache/chapters）。
                let q = req_str(args, "q")?;
                let limit = args.get("limit").and_then(Value::as_u64).unwrap_or(50) as usize;
                let items =
                    crate::platforms::jiuai::search_cached_chapters(&self.storage_root, &q, limit);
                Ok(json!({ "items": items }))
            }
            "online.bookmark.add" => {
                let online_id = req_str(args, "online_id")?;
                let chapter_index = args
                    .get("chapter_index")
                    .and_then(Value::as_i64)
                    .unwrap_or(0);
                let char_offset = args.get("char_offset").and_then(Value::as_i64).unwrap_or(0);
                let label = args
                    .get("label")
                    .and_then(Value::as_str)
                    .unwrap_or_default()
                    .to_string();
                let id = args
                    .get("id")
                    .and_then(Value::as_str)
                    .map(str::to_string)
                    .unwrap_or_else(|| {
                        stable_id(
                            "obm",
                            &format!("{online_id}:{chapter_index}:{char_offset}:{}", now_ms()),
                        )
                    });
                self.with_storage(|st| {
                    Ok(st.save_online_bookmark(
                        &id,
                        &online_id,
                        chapter_index,
                        char_offset,
                        &label,
                    )?)
                })?;
                Ok(
                    json!({ "bookmark": { "id": id, "online_id": online_id, "chapter_index": chapter_index, "char_offset": char_offset, "label": label } }),
                )
            }
            "online.bookmark.list" => {
                let online_id = req_str(args, "online_id")?;
                let list = self.with_storage(|st| Ok(st.list_online_bookmarks(&online_id)?))?;
                Ok(json!({ "bookmarks": list }))
            }
            "online.bookmark.delete" => {
                let id = req_str(args, "id")?;
                let deleted = self.with_storage(|st| Ok(st.delete_online_bookmark(&id)?))?;
                Ok(json!({ "deleted": deleted }))
            }
            "highlight.save" => {
                let book_key = req_str(args, "book_key")?;
                let chapter_index = args
                    .get("chapter_index")
                    .and_then(Value::as_i64)
                    .unwrap_or(0);
                let char_start = args.get("char_start").and_then(Value::as_i64).unwrap_or(0);
                let char_end = args.get("char_end").and_then(Value::as_i64).unwrap_or(0);
                let quote = args
                    .get("quote")
                    .and_then(Value::as_str)
                    .unwrap_or_default()
                    .to_string();
                let kind = args
                    .get("kind")
                    .and_then(Value::as_str)
                    .unwrap_or("underline")
                    .to_string();
                let thought = args
                    .get("thought")
                    .and_then(Value::as_str)
                    .unwrap_or_default()
                    .to_string();
                let id = args
                    .get("id")
                    .and_then(Value::as_str)
                    .map(str::to_string)
                    .unwrap_or_else(|| {
                        stable_id(
                            "hl",
                            &format!("{book_key}:{chapter_index}:{char_start}:{char_end}"),
                        )
                    });
                self.with_storage(|st| {
                    Ok(st.save_highlight(
                        &id,
                        &book_key,
                        chapter_index,
                        char_start,
                        char_end,
                        &quote,
                        &kind,
                        &thought,
                    )?)
                })?;
                Ok(
                    json!({ "highlight": { "id": id, "book_key": book_key, "chapter_index": chapter_index, "char_start": char_start, "char_end": char_end, "quote": quote, "kind": kind, "thought": thought } }),
                )
            }
            "highlight.list" => {
                let book_key = args.get("book_key").and_then(Value::as_str);
                let items = self.with_storage(|st| Ok(st.list_highlights(book_key)?))?;
                Ok(json!({ "items": items }))
            }
            "highlight.books" => {
                let books = self.with_storage(|st| Ok(st.highlight_books()?))?;
                Ok(json!({ "books": books }))
            }
            "highlight.delete" => {
                let id = req_str(args, "id")?;
                let deleted = self.with_storage(|st| Ok(st.delete_highlight(&id)?))?;
                Ok(json!({ "deleted": deleted }))
            }
            "online.record_open" => {
                let online_id = req_str(args, "online_id")?;
                let kind = req_str(args, "kind")?;
                let platform = req_str(args, "platform")?;
                let platform_item_id = req_str(args, "platform_item_id")?;
                let title = req_str(args, "title")?;
                let cover_url = args
                    .get("cover_url")
                    .and_then(Value::as_str)
                    .unwrap_or_default();
                let extra = args.get("extra").cloned().unwrap_or(json!({}));
                self.with_storage(|st| {
                    st.record_online_open(
                        &online_id,
                        &kind,
                        &platform,
                        &platform_item_id,
                        &title,
                        cover_url,
                        &extra,
                    )
                    .map_err(EngineError::Storage)
                })?;
                Ok(json!({ "recorded": true }))
            }
            "online.book.get" => {
                let online_id = req_str(args, "online_id")?;
                let book = self.with_storage(|st| Ok(st.get_online_book(&online_id)?))?;
                Ok(json!({ "book": book }))
            }
            "online.progress.save" => {
                let online_id = req_str(args, "online_id")?;
                let chapter_index = args
                    .get("chapter_index")
                    .and_then(Value::as_i64)
                    .unwrap_or(0);
                let in_chapter = args.get("in_chapter").cloned().unwrap_or(json!({}));
                self.with_storage(|st| {
                    Ok(st.save_online_progress(&online_id, chapter_index, &in_chapter)?)
                })?;
                Ok(json!({ "saved": true }))
            }
            "online.progress.get" => {
                let online_id = req_str(args, "online_id")?;
                let progress = self.with_storage(|st| Ok(st.get_online_progress(&online_id)?))?;
                Ok(json!({ "progress": progress }))
            }
            "history.list" => {
                let kind = args.get("kind").and_then(Value::as_str).unwrap_or("all");
                let limit = args
                    .get("limit")
                    .and_then(Value::as_i64)
                    .unwrap_or(50)
                    .clamp(1, 200);
                let items = self.with_storage(|st| Ok(st.list_history(kind, limit)?))?;
                Ok(json!({ "items": items }))
            }
            "history.clear" => {
                let cleared = self.with_storage(|st| Ok(st.clear_history()?))?;
                Ok(json!({ "cleared": cleared }))
            }
            "book_style.get" => {
                let book_id = req_str(args, "book_id")?;
                let style = self.with_storage(|st| Ok(st.get_book_style(&book_id)?))?;
                Ok(json!({ "style": style }))
            }
            "book_style.set" => {
                let book_id = req_str(args, "book_id")?;
                let style = args
                    .get("style")
                    .cloned()
                    .ok_or_else(|| EngineError::BadRequest("缺少 style".into()))?;
                self.with_storage(|st| Ok(st.set_book_style(&book_id, &style)?))?;
                Ok(json!({ "saved": true }))
            }
            "book_style.clear" => {
                let book_id = req_str(args, "book_id")?;
                let cleared = self.with_storage(|st| Ok(st.clear_book_style(&book_id)?))?;
                Ok(json!({ "cleared": cleared }))
            }
            "import.txt" => {
                if let Some(path) = args.get("path").and_then(Value::as_str) {
                    let p = abs_path(Path::new(path));
                    if !p.is_file() {
                        return Err(EngineError::FileNotFound(p.to_string_lossy().into_owned()));
                    }
                    let meta = fs::metadata(&p).map_err(|e| EngineError::Io(e.to_string()))?;
                    if meta.len() > MAX_TXT_FILE_BYTES {
                        return Err(EngineError::FileTooLarge(format!("{} 字节", meta.len())));
                    }
                    let fname = args
                        .get("filename")
                        .and_then(Value::as_str)
                        .map(str::to_string)
                        .or_else(|| p.file_name().map(|s| s.to_string_lossy().into_owned()))
                        .unwrap_or_else(|| "导入小说.txt".into());
                    let bytes = fs::read(&p).map_err(|e| EngineError::Io(e.to_string()))?;
                    let source_key = args
                        .get("source_key")
                        .and_then(Value::as_str)
                        .unwrap_or(path);
                    let book = self.import_local_txt(&fname, &bytes, Some(source_key))?;
                    Ok(json!({ "book": book }))
                } else if let Some(b64) = args.get("bytes_base64").and_then(Value::as_str) {
                    if b64.len() as u64 > MAX_TXT_FILE_BYTES * 2 {
                        return Err(EngineError::FileTooLarge("base64 内容过大".into()));
                    }
                    let bytes = BASE64_STANDARD.decode(b64).map_err(|e| {
                        EngineError::BadRequest(format!("bytes_base64 解码失败：{e}"))
                    })?;
                    let fname = args
                        .get("filename")
                        .and_then(Value::as_str)
                        .unwrap_or("导入小说.txt");
                    let book = self.import_local_txt(fname, &bytes, None)?;
                    Ok(json!({ "book": book }))
                } else {
                    Err(EngineError::BadRequest(
                        "import.txt 需要 path 或 bytes_base64".into(),
                    ))
                }
            }
            "import.comicZip" => {
                let path = req_str(args, "path")?;
                let source_key = args.get("source_key").and_then(Value::as_str);
                let title = args.get("title").and_then(Value::as_str);
                let book =
                    self.import_local_comic_zip_with_source(Path::new(&path), source_key, title)?;
                Ok(json!({ "book": book }))
            }
            "import.stagedFiles" => {
                let title = req_str(args, "title")?;
                let source_key = args.get("source_key").and_then(Value::as_str).unwrap_or("");
                let staging = req_str(args, "staging_dir")?;
                let arr = args
                    .get("entries")
                    .and_then(Value::as_array)
                    .ok_or_else(|| EngineError::BadRequest("entries 必须是数组".into()))?;
                let mut entries = Vec::with_capacity(arr.len());
                for item in arr {
                    entries.push((req_str(item, "name")?, req_str(item, "file")?));
                }
                let book = self.import_local_staged_files(
                    &title,
                    source_key,
                    Path::new(&staging),
                    &entries,
                )?;
                Ok(json!({ "book": book }))
            }
            "import.comicFolder" => {
                let path = req_str(args, "path")?;
                let book = self.import_local_comic_folder(Path::new(&path))?;
                Ok(json!({ "book": book }))
            }
            "cache.clear" => {
                let (a, b) = self.clear_cache()?;
                Ok(json!({ "cleared_manifest_rows": a, "cleared_image_index_rows": b }))
            }
            other => Err(EngineError::BadRequest(format!("未知命令动词 {other}"))),
        }
    }

    pub fn invoke_value(&self, req: &Value) -> Value {
        let v = req.get("v").and_then(Value::as_i64).unwrap_or(1);
        if v != 1 {
            return json!({ "ok": false, "v": 1, "error": { "code": "UNSUPPORTED_VERSION", "message": format!("不支持的协议版本 {v}") } });
        }
        let verb = req.get("verb").and_then(Value::as_str).unwrap_or("");
        let args = req.get("args").cloned().unwrap_or_else(|| json!({}));
        match self.handle_verb(verb, &args) {
            Ok(data) => json!({ "ok": true, "v": 1, "data": data }),
            Err(e) => {
                json!({ "ok": false, "v": 1, "error": { "code": e.code(), "message": e.to_string() } })
            }
        }
    }

    pub fn invoke(&self, request_json: &str) -> String {
        match serde_json::from_str::<Value>(request_json) {
            Ok(v) => self.invoke_value(&v).to_string(),
            Err(e) => json!({ "ok": false, "v": 1, "error": { "code": "BAD_JSON", "message": format!("请求 JSON 解析失败：{e}") } }).to_string(),
        }
    }
}

#[cfg(test)]
impl CoreEngine {
    fn get_progress_test(&self, id: &str) -> ProgressRecord {
        self.get_progress_test_opt(id).unwrap()
    }
    fn get_progress_test_opt(&self, id: &str) -> Option<ProgressRecord> {
        self.with_storage(|st| Ok(st.get_progress(id)?)).unwrap()
    }
    fn list_books_test(&self, kind: Option<ContentKind>) -> Vec<BookRecord> {
        self.with_storage(|st| Ok(st.list_books(kind)?)).unwrap()
    }
    fn get_chapter_test(&self, id: &str, ci: u32) -> ChapterRecord {
        self.with_storage(|st| Ok(st.get_chapter(id, ci, false)?))
            .unwrap()
            .unwrap()
    }
}

fn chapter_from_names(
    book_id: &str,
    dir: &Path,
    chapter_index: u32,
    title: &str,
    file_names: &[String],
) -> ChapterRecord {
    let pages: Vec<String> = file_names
        .iter()
        .map(|name| dir.join(name).to_string_lossy().into_owned())
        .collect();
    ChapterRecord {
        book_id: book_id.to_string(),
        chapter_index,
        title: title.to_string(),
        char_count: 0,
        content_text: String::new(),
        page_count: pages.len() as u32,
        pages,
    }
}

fn req_str(args: &Value, key: &str) -> Result<String, EngineError> {
    args.get(key)
        .and_then(Value::as_str)
        .map(str::to_string)
        .ok_or_else(|| EngineError::BadRequest(format!("缺少字符串参数 {key}")))
}

fn req_u32(args: &Value, key: &str) -> Result<u32, EngineError> {
    let v = args
        .get(key)
        .and_then(Value::as_u64)
        .ok_or_else(|| EngineError::BadRequest(format!("缺少非负整数参数 {key}")))?;
    u32::try_from(v).map_err(|_| EngineError::BadRequest(format!("参数 {key} 超出 u32 范围")))
}

fn error_envelope(code: &str, message: &str) -> String {
    json!({ "ok": false, "v": 1, "error": { "code": code, "message": message } }).to_string()
}

static GLOBAL_ENGINE: OnceLock<Mutex<Option<Arc<CoreEngine>>>> = OnceLock::new();

fn global_slot() -> &'static Mutex<Option<Arc<CoreEngine>>> {
    GLOBAL_ENGINE.get_or_init(|| Mutex::new(None))
}

/// Process-global entry used by Android JNI. core.init opens the engine lazily;
/// every other verb requires core.init to have succeeded first.
pub fn global_invoke(request_json: &str) -> String {
    let req: Value = match serde_json::from_str(request_json) {
        Ok(v) => v,
        Err(e) => return error_envelope("BAD_JSON", &format!("请求 JSON 解析失败：{e}")),
    };
    let verb = req
        .get("verb")
        .and_then(Value::as_str)
        .unwrap_or("")
        .to_string();
    if verb == "core.init" {
        let dir = req
            .get("args")
            .and_then(|a| a.get("storage_dir"))
            .and_then(Value::as_str);
        let Some(dir) = dir else {
            return error_envelope("BAD_ARGUMENT", "core.init 缺少 storage_dir 参数");
        };
        let target = abs_path(Path::new(dir));
        {
            let mut slot = global_slot().lock().unwrap_or_else(|p| p.into_inner());
            let need_open = match slot.as_ref() {
                Some(eng) => eng.root_dir() != target,
                None => true,
            };
            if need_open {
                match CoreEngine::open(&target) {
                    Ok(eng) => *slot = Some(eng),
                    Err(e) => return error_envelope(e.code(), &e.to_string()),
                }
            }
        }
        let eng = {
            let slot = global_slot().lock().unwrap_or_else(|p| p.into_inner());
            slot.clone()
        };
        return match eng {
            Some(e) => e.invoke_value(&req).to_string(),
            None => error_envelope("INTERNAL", "core.init 状态异常"),
        };
    }

    let eng = {
        let slot = global_slot().lock().unwrap_or_else(|p| p.into_inner());
        slot.clone()
    };
    match eng {
        Some(e) => e.invoke_value(&req).to_string(),
        None => error_envelope("NOT_INITIALIZED", "内核尚未初始化，请先调用 core.init"),
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::test_util::TempDirGuard;
    use std::io::Write;
    use zip::write::SimpleFileOptions;
    use zip::{CompressionMethod, ZipWriter};

    fn build_zip(entries: &[(&str, &[u8])]) -> Vec<u8> {
        let cursor = std::io::Cursor::new(Vec::new());
        let mut zw = ZipWriter::new(cursor);
        let opts = SimpleFileOptions::default().compression_method(CompressionMethod::Deflated);
        for (name, data) in entries {
            zw.start_file(*name, opts).unwrap();
            zw.write_all(data).unwrap();
        }
        zw.finish().unwrap().into_inner()
    }

    fn call_ok(env_json: String) -> Value {
        let v: Value = serde_json::from_str(&env_json).unwrap();
        assert_eq!(
            v.get("ok").and_then(Value::as_bool),
            Some(true),
            "expected ok envelope, got {v}"
        );
        v.get("data").cloned().unwrap()
    }

    fn call_err(env_json: String) -> (String, String) {
        let v: Value = serde_json::from_str(&env_json).unwrap();
        assert_eq!(
            v.get("ok").and_then(Value::as_bool),
            Some(false),
            "expected error envelope, got {v}"
        );
        let err = v.get("error").unwrap();
        (
            err.get("code")
                .and_then(Value::as_str)
                .unwrap_or("")
                .to_string(),
            err.get("message")
                .and_then(Value::as_str)
                .unwrap_or("")
                .to_string(),
        )
    }

    #[test]
    fn envelope_and_global_init_lifecycle_work() {
        let tmp = TempDirGuard::new("global-init");
        let dir = tmp.path().to_string_lossy().into_owned();
        // Unknown verb before init (or already initialized by another parallel test) still returns structured JSON
        let h = global_invoke(
            &json!({"v":1,"verb":"core.init","args":{"storage_dir":dir}}).to_string(),
        );
        let data = call_ok(h);
        assert_eq!(data.get("schema_version").and_then(Value::as_i64), Some(4));
        assert!(Path::new(&tmp.path().join("db").join("library.db")).exists());
        assert!(Path::new(&tmp.path().join("db").join("cache.db")).exists());

        let bad = global_invoke("not json");
        assert_eq!(call_err(bad).0, "BAD_JSON");
        let bad_ver = global_invoke(&json!({"v":99,"verb":"core.health","args":{}}).to_string());
        assert_eq!(call_err(bad_ver).0, "UNSUPPORTED_VERSION");
    }

    #[test]
    fn fifty_fifty_books_and_progress_survive_engine_reopen() {
        let tmp = TempDirGuard::new("fifty-fifty");
        let root = tmp.path().to_path_buf();
        let folder = tmp.path().join("comic-src");
        fs::create_dir_all(&folder).unwrap();
        for name in ["p10.png", "p2.png", "p1.png"] {
            fs::write(folder.join(name), b"page-bytes").unwrap();
        }
        let orig_folder_files = fs::read_dir(&folder).unwrap().count();

        let text_id;
        let comic_id;
        {
            let eng = CoreEngine::open(&root).unwrap();
            let txt = eng
                .import_local_txt(
                    "灯下客.txt",
                    "第一章 起\n雨落下来了，灯还亮着。\n\n第二章 续\n他抬起头看向门外。".as_bytes(),
                    Some("content://txt/1"),
                )
                .unwrap();
            text_id = txt.id.clone();
            assert_eq!(txt.kind, ContentKind::Text);
            assert!(txt.chapter_count >= 2);

            let comic = eng.import_local_comic_folder(&folder).unwrap();
            comic_id = comic.id.clone();
            assert_eq!(comic.kind, ContentKind::Image);
            assert!(
                comic.asset_dir.is_none(),
                "folder comic must reference originals, not copy"
            );

            // Text progress
            call_ok(eng.invoke(&json!({
                "v":1, "verb":"progress.save",
                "args": { "book_id": text_id, "chapter_index": 1, "locator": {"unit":"char_offset","char_offset":5}, "updated_at_ms": 1000 }
            }).to_string()));

            // Comic progress
            call_ok(eng.invoke(&json!({
                "v":1, "verb":"progress.save",
                "args": { "book_id": comic_id, "chapter_index": 0, "locator": {"unit":"page_offset","page_index":2,"page_ratio":0.5}, "updated_at_ms": 2000 }
            }).to_string()));
        }

        // Reopen a fresh engine instance over the same directory
        let eng2 = CoreEngine::open(&root).unwrap();
        let tp = eng2.get_progress_test(&text_id);
        assert_eq!(tp.locator, Locator::CharOffset { char_offset: 5 });
        let cp = eng2.get_progress_test(&comic_id);
        assert_eq!(
            cp.locator,
            Locator::PageOffset {
                page_index: 2,
                page_ratio: 0.5
            }
        );

        let all_books = eng2.list_books_test(None);
        assert_eq!(all_books.len(), 2);
        assert_eq!(eng2.list_books_test(Some(ContentKind::Text)).len(), 1);
        assert_eq!(eng2.list_books_test(Some(ContentKind::Image)).len(), 1);

        let comic_ch = eng2.get_chapter_test(&comic_id, 0);
        assert_eq!(comic_ch.pages.len(), 3);
        assert!(comic_ch.pages[0].ends_with("p1.png"));
        assert!(comic_ch.pages[1].ends_with("p2.png"));
        assert!(comic_ch.pages[2].ends_with("p10.png"));

        // Removing folder-imported comic never deletes user's original files
        assert!(eng2.remove_book(&comic_id).unwrap());
        assert_eq!(fs::read_dir(&folder).unwrap().count(), orig_folder_files);
        for name in ["p1.png", "p2.png", "p10.png"] {
            assert!(folder.join(name).exists());
        }
    }

    #[test]
    #[ignore] // 真实网络：cargo test -p stackview-core jiuai_mobile_home_live -- --ignored --nocapture
    fn jiuai_mobile_home_live() {
        let tmp = TempDirGuard::new("jiuai-mobile-home-live");
        let root = tmp.path().to_path_buf();
        let eng = CoreEngine::open(&root).unwrap();
        let out =
            eng.invoke(&json!({ "v":1, "verb":"platform.jiuai.home", "args": {} }).to_string());
        let data = call_ok(out);
        let picks = data
            .get("editor_picks")
            .and_then(Value::as_array)
            .map(|a| a.len())
            .unwrap_or(0);
        let rank = data
            .get("rank_items")
            .and_then(Value::as_array)
            .map(|a| a.len())
            .unwrap_or(0);
        let hot = data
            .get("hot_items")
            .and_then(Value::as_array)
            .map(|a| a.len())
            .unwrap_or(0);
        let latest = data
            .get("latest_items")
            .and_then(Value::as_array)
            .map(|a| a.len())
            .unwrap_or(0);
        let topics = data
            .get("topic_tags")
            .and_then(Value::as_array)
            .map(|a| a.len())
            .unwrap_or(0);
        let first = |key: &str| -> String {
            data.get(key)
                .and_then(Value::as_array)
                .and_then(|a| a.first())
                .and_then(|i| i.get("title").and_then(Value::as_str))
                .unwrap_or("?")
                .to_string()
        };
        let swipers = data
            .get("swipers")
            .and_then(Value::as_array)
            .map(|a| a.len())
            .unwrap_or(0);
        println!(
            "LIVE home picks={picks} rank={rank} hot={hot} latest={latest} topics={topics} swipers={swipers} source={}",
            data.get("source").and_then(Value::as_str).unwrap_or("?")
        );
        println!(
            "LIVE 首条: 编辑推荐={} | 热门小说={} | 最新小说={}",
            first("editor_picks"),
            first("hot_items"),
            first("latest_items")
        );
        assert!(picks > 0 && rank > 0, "五区解析为空");
    }
    #[test]
    #[ignore] // 真实网络：cargo test -p stackview-core jiuai_channel_live -- --ignored --nocapture
    fn jiuai_channel_live() {
        for ch in ["boy", "girl"] {
            let tmp = TempDirGuard::new("jiuai-channel-live");
            let eng = CoreEngine::open(tmp.path()).unwrap();
            let out = eng.invoke(
                &json!({ "v":1, "verb":"platform.jiuai.channel", "args": { "channel": ch } })
                    .to_string(),
            );
            let data = call_ok(out);
            let guess = data
                .get("guess")
                .and_then(Value::as_array)
                .map(|a| a.len())
                .unwrap_or(0);
            let tabs = data
                .get("hot_tabs")
                .and_then(Value::as_array)
                .map(|a| a.len())
                .unwrap_or(0);
            let hot = data
                .get("hot_items")
                .and_then(Value::as_array)
                .map(|a| a.len())
                .unwrap_or(0);
            let serial = data
                .get("serial_items")
                .and_then(Value::as_array)
                .map(|a| a.len())
                .unwrap_or(0);
            let nav = data
                .get("nav")
                .and_then(Value::as_array)
                .map(|a| a.len())
                .unwrap_or(0);
            let first = data
                .get("guess")
                .and_then(Value::as_array)
                .and_then(|a| a.first())
                .and_then(|i| i.get("title").and_then(Value::as_str))
                .unwrap_or("?")
                .to_string();
            let tab1 = data
                .get("hot_tabs")
                .and_then(Value::as_array)
                .and_then(|a| a.first())
                .and_then(Value::as_str)
                .unwrap_or("?")
                .to_string();
            println!(
                "LIVE {ch}: nav={nav} guess={guess} tabs={tabs} hot={hot} serial={serial} 猜你喜欢首条={first} 热门分类首tab={tab1}"
            );
            assert!(
                guess > 0 && hot > 0 && serial > 0 && nav == 5,
                "频道解析不完整"
            );
        }
    }
    #[test]
    #[ignore] // 真实网络：cargo test -p stackview-core jiuai_chapter_clean_live -- --ignored --nocapture
    fn jiuai_chapter_clean_live() {
        let tmp = TempDirGuard::new("jiuai-chapter-clean");
        let eng = CoreEngine::open(tmp.path()).unwrap();
        let toc = call_ok(eng.invoke(
            &json!({"v":1,"verb":"online.novel.toc","args":{"item_id":"96458"}}).to_string(),
        ));
        let path = toc
            .get("chapters")
            .and_then(Value::as_array)
            .and_then(|a| a.get(53))
            .and_then(|c| c.get("url_path"))
            .and_then(Value::as_str)
            .unwrap_or("/")
            .to_string();
        let out = eng.invoke(
            &json!({"v":1,"verb":"platform.jiuai.content","args":{"chapter_path":path}})
                .to_string(),
        );
        let data = call_ok(out);
        let text = data
            .get("content")
            .and_then(Value::as_str)
            .unwrap_or("")
            .to_string();
        let tail: String = {
            let v: Vec<char> = text.chars().collect();
            v[v.len().saturating_sub(60)..].iter().collect()
        };
        println!("LIVE chapter len={} tail={:?}", text.chars().count(), tail);
        assert!(text.chars().count() > 300, "正文过短");
        for bad in [
            "read3",
            "返回目录",
            "上一页",
            "下一页",
            "最新网址",
            "温馨提示",
        ] {
            assert!(!text.contains(bad), "正文残留 {bad}");
        }
    }
    #[test]
    fn online_search_cached_works() {
        let tmp = TempDirGuard::new("online-search-cached");
        let eng = CoreEngine::open(tmp.path()).unwrap();
        let dir = tmp.path().join("cache").join("chapters");
        std::fs::create_dir_all(&dir).unwrap();
        std::fs::write(
            dir.join("_html_96458_35407858.html.txt"),
            "第2章 动静相合\n\n大运1452年，蛰龙府。关键词：StackViewSearch",
        )
        .unwrap();
        let out = eng.invoke(
            &json!({"v":1,"verb":"online.search_cached","args":{"q":"StackViewSearch"}})
                .to_string(),
        );
        let data = call_ok(out);
        let items = data.get("items").and_then(Value::as_array).unwrap();
        assert_eq!(items.len(), 1);
        assert_eq!(
            items[0].get("path").and_then(Value::as_str),
            Some("/html/96458/35407858.html")
        );
        assert!(
            items[0]
                .get("snippet")
                .and_then(Value::as_str)
                .unwrap()
                .contains("StackViewSearch")
        );
        assert!(items[0].get("offset").and_then(Value::as_u64).unwrap() > 0);
    }
    #[test]
    fn highlight_save_list_books_roundtrip() {
        let tmp = TempDirGuard::new("highlight-roundtrip");
        let eng = CoreEngine::open(tmp.path()).unwrap();
        let out = eng.invoke(
            &json!({"v":1,"verb":"highlight.save","args":{
            "book_key":"jiuai:96458","chapter_index":1,"char_start":12,"char_end":38,
            "quote":"测试引文","kind":"underline","thought":""}})
            .to_string(),
        );
        let d = call_ok(out);
        assert!(d.get("highlight").is_some());
        let list = call_ok(eng.invoke(
            &json!({"v":1,"verb":"highlight.list","args":{"book_key":"jiuai:96458"}}).to_string(),
        ));
        assert_eq!(
            list.get("items").and_then(Value::as_array).map(|a| a.len()),
            Some(1)
        );
        let books =
            call_ok(eng.invoke(&json!({"v":1,"verb":"highlight.books","args":{}}).to_string()));
        assert_eq!(
            books
                .get("books")
                .and_then(Value::as_array)
                .map(|a| a.len()),
            Some(1)
        );
        assert_eq!(books["books"][0]["count"].as_i64(), Some(1));
        let id = d["highlight"]["id"].as_str().unwrap().to_string();
        let del = call_ok(
            eng.invoke(&json!({"v":1,"verb":"highlight.delete","args":{"id":id}}).to_string()),
        );
        assert_eq!(del.get("deleted").and_then(Value::as_bool), Some(true));
    }

    #[test]
    fn online_history_round_trip_filter_and_cascade() {
        let tmp = TempDirGuard::new("online-history");
        let root = tmp.path().to_path_buf();
        let eng = CoreEngine::open(&root).unwrap();

        // record two opens (image + text)
        call_ok(eng.invoke(&json!({
            "v":1, "verb":"online.record_open",
            "args": { "online_id": "lizi:22613", "kind": "image", "platform": "lizi", "platform_item_id": "22613",
                      "title": "栗子书A", "cover_url": "http://img.test/a.jpg", "extra": {"chapter_count": 38} }
        }).to_string()));
        call_ok(eng.invoke(&json!({
            "v":1, "verb":"online.record_open",
            "args": { "online_id": "jiuai:862", "kind": "text", "platform": "jiuai", "platform_item_id": "862",
                      "title": "万古神帝", "cover_url": "http://img.test/b.jpg", "extra": {} }
        }).to_string()));

        // progress save/get
        call_ok(eng.invoke(&json!({
            "v":1, "verb":"online.progress.save",
            "args": { "online_id": "lizi:22613", "chapter_index": 2, "in_chapter": {"page": 5} }
        }).to_string()));
        let out = call_ok(
            eng.invoke(
                &json!({
                    "v":1, "verb":"online.progress.get",
                    "args": { "online_id": "lizi:22613" }
                })
                .to_string(),
            ),
        );
        let prog = out.get("progress").unwrap();
        assert_eq!(prog.get("chapter_index").and_then(Value::as_i64), Some(2));
        assert_eq!(
            prog.pointer("/in_chapter/page").and_then(Value::as_i64),
            Some(5)
        );

        // history list: all + kind filters
        let out = call_ok(
            eng.invoke(
                &json!({ "v":1, "verb":"history.list", "args": { "kind": "all", "limit": 10 } })
                    .to_string(),
            ),
        );
        assert_eq!(out.get("items").unwrap().as_array().unwrap().len(), 2);
        let out = call_ok(
            eng.invoke(
                &json!({ "v":1, "verb":"history.list", "args": { "kind": "image", "limit": 10 } })
                    .to_string(),
            ),
        );
        let arr = out.get("items").unwrap().as_array().unwrap();
        assert_eq!(arr.len(), 1);
        assert_eq!(
            arr[0].get("online_id").and_then(Value::as_str),
            Some("lizi:22613")
        );

        // record_open again updates visited order (lizi first now)
        call_ok(eng.invoke(&json!({
            "v":1, "verb":"online.record_open",
            "args": { "online_id": "lizi:22613", "kind": "image", "platform": "lizi", "platform_item_id": "22613",
                      "title": "栗子书A", "cover_url": "http://img.test/a.jpg", "extra": {"chapter_count": 38} }
        }).to_string()));
        let out = call_ok(
            eng.invoke(
                &json!({ "v":1, "verb":"history.list", "args": { "kind": "all", "limit": 10 } })
                    .to_string(),
            ),
        );
        let arr = out.get("items").unwrap().as_array().unwrap();
        assert_eq!(
            arr[0].get("online_id").and_then(Value::as_str),
            Some("lizi:22613")
        );

        // progress survives reopen; clear_history wipes list only
        drop(eng);
        let eng2 = CoreEngine::open(&root).unwrap();
        let out = call_ok(
            eng2.invoke(
                &json!({
                    "v":1, "verb":"online.progress.get",
                    "args": { "online_id": "lizi:22613" }
                })
                .to_string(),
            ),
        );
        assert_eq!(
            out.pointer("/progress/chapter_index")
                .and_then(Value::as_i64),
            Some(2)
        );
        let out =
            call_ok(eng2.invoke(&json!({ "v":1, "verb":"history.clear", "args": {} }).to_string()));
        assert_eq!(out.get("cleared").and_then(Value::as_i64), Some(2));
        let out = call_ok(
            eng2.invoke(
                &json!({ "v":1, "verb":"history.list", "args": { "kind": "all", "limit": 10 } })
                    .to_string(),
            ),
        );
        assert_eq!(out.get("items").unwrap().as_array().unwrap().len(), 0);
        // online_books 本体不随 clear_history 删除（真源保留）
        let out = call_ok(
            eng2.invoke(
                &json!({ "v":1, "verb":"online.book.get", "args": { "online_id": "lizi:22613" } })
                    .to_string(),
            ),
        );
        assert_eq!(
            out.pointer("/book/title").and_then(Value::as_str),
            Some("栗子书A")
        );
    }
    #[test]
    fn book_style_override_round_trips_and_cascades() {
        let tmp = TempDirGuard::new("book-style");
        let root = tmp.path().to_path_buf();
        let eng = CoreEngine::open(&root).unwrap();
        let txt = eng
            .import_local_txt(
                "样式测试.txt",
                "第一章 起\n灯还亮着。\n\n第二章 续\n他抬起头。".as_bytes(),
                Some("content://txt/style"),
            )
            .unwrap();
        let book_id = txt.id.clone();

        // No override initially.
        let out = call_ok(eng.invoke(
            &json!({"v":1,"verb":"book_style.get","args":{"book_id": book_id}}).to_string(),
        ));
        assert!(out.get("style").unwrap().is_null());

        // Unknown book is rejected.
        let bad = eng.invoke(&json!({"v":1,"verb":"book_style.set","args":{"book_id":"nope","style":{"fontSize":20}}}).to_string());
        assert_eq!(call_err(bad).0, "BOOK_NOT_FOUND");

        // Set + read back verbatim.
        call_ok(
            eng.invoke(&json!({"v":1,"verb":"book_style.set","args":{"book_id": book_id, "style":{"fontSize":22,"lineMult":2.0}}}).to_string()),
        );
        let out = call_ok(eng.invoke(
            &json!({"v":1,"verb":"book_style.get","args":{"book_id": book_id}}).to_string(),
        ));
        let style = out.get("style").unwrap().clone();
        assert_eq!(style.get("fontSize").and_then(Value::as_i64), Some(22));
        assert_eq!(style.get("lineMult").and_then(Value::as_f64), Some(2.0));

        // Survives engine reopen.
        drop(eng);
        let eng2 = CoreEngine::open(&root).unwrap();
        let out = call_ok(eng2.invoke(
            &json!({"v":1,"verb":"book_style.get","args":{"book_id": book_id}}).to_string(),
        ));
        assert_eq!(
            out.get("style")
                .unwrap()
                .get("fontSize")
                .and_then(Value::as_i64),
            Some(22)
        );

        // Clear removes the override only.
        let out = call_ok(eng2.invoke(
            &json!({"v":1,"verb":"book_style.clear","args":{"book_id": book_id}}).to_string(),
        ));
        assert_eq!(out.get("cleared").and_then(Value::as_bool), Some(true));
        let out = call_ok(eng2.invoke(
            &json!({"v":1,"verb":"book_style.get","args":{"book_id": book_id}}).to_string(),
        ));
        assert!(out.get("style").unwrap().is_null());
    }

    #[test]
    fn clear_cache_preserves_extracted_cbz_pages_progress_and_original_zip() {
        let tmp = TempDirGuard::new("cache-clear-safe");
        let root = tmp.path().to_path_buf();
        let zip_bytes = build_zip(&[
            ("3.png", b"page3"),
            ("1.png", b"page1"),
            ("2.png", b"page2"),
        ]);
        let zip_path = root.join("原始漫画.cbz");
        fs::write(&zip_path, &zip_bytes).unwrap();

        let eng = CoreEngine::open(&root).unwrap();
        let book = eng.import_local_comic_zip(&zip_path).unwrap();
        let asset_dir = PathBuf::from(book.asset_dir.clone().unwrap());
        assert!(asset_dir.starts_with(root.join("imported")));
        let ch = eng.get_chapter_test(&book.id, 0);
        assert_eq!(ch.page_count, 3);
        for p in &ch.pages {
            assert!(Path::new(p).exists());
        }

        eng.save_progress_json(&json!({
            "book_id": book.id, "chapter_index": 0, "locator": {"unit":"page_offset","page_index":1,"page_ratio":0.25}
        })).unwrap();
        eng.with_storage(|st| {
            st.seed_test_cache_rows()?;
            Ok(())
        })
        .unwrap();
        let junk_cache_file = root.join("cache").join("thumb.bin");
        fs::write(&junk_cache_file, b"cache").unwrap();

        call_ok(eng.invoke(&json!({"v":1,"verb":"cache.clear","args":{}}).to_string()));
        assert!(!junk_cache_file.exists(), "cache files cleaned");
        assert_eq!(
            eng.with_storage(|st| Ok(st.count_cache_index_rows()?))
                .unwrap(),
            0
        );

        // Book, progress, extracted comic assets and original zip all intact
        assert_eq!(eng.list_books_test(Some(ContentKind::Image)).len(), 1);
        assert!(eng.get_progress_test_opt(&book.id).is_some());
        for p in &ch.pages {
            assert!(Path::new(p).exists());
        }
        assert!(zip_path.exists());

        // Removing book cleans only managed imported dir, never the source CBZ
        assert!(eng.remove_book(&book.id).unwrap());
        assert!(!asset_dir.exists(), "managed extracted asset dir removed");
        assert!(zip_path.exists(), "original CBZ never deleted");
    }

    #[test]
    fn failed_reimport_rolls_back_cleanly_and_keeps_old_book_and_progress() {
        let tmp = TempDirGuard::new("rollback-reimport");
        let root = tmp.path().to_path_buf();
        let zip_path = root.join("same-name.cbz");
        fs::write(&zip_path, build_zip(&[("1.png", b"a1"), ("2.png", b"a2")])).unwrap();

        let eng = CoreEngine::open(&root).unwrap();
        let first = eng.import_local_comic_zip(&zip_path).unwrap();
        let first_pages = eng.get_chapter_test(&first.id, 0).pages;
        eng.save_progress_json(&json!({
            "book_id": first.id, "chapter_index": 0, "locator": {"unit":"page_offset","page_index":1,"page_ratio":0.8}
        })).unwrap();

        // Overwrite zip bytes with a malicious archive at the SAME source path (same book_id)
        fs::write(
            &zip_path,
            build_zip(&[("../evil.png", b"evil"), ("1.png", b"new1")]),
        )
        .unwrap();
        let err = eng.import_local_comic_zip(&zip_path).unwrap_err();
        assert_eq!(err.code(), "UNSAFE_ENTRY_PATH");

        // Old book, pages, progress untouched; no leftover staging/backup dirs
        assert_eq!(eng.get_chapter_test(&first.id, 0).pages, first_pages);
        assert_eq!(
            eng.get_progress_test(&first.id).locator,
            Locator::PageOffset {
                page_index: 1,
                page_ratio: 0.8
            }
        );
        for p in &first_pages {
            assert!(Path::new(p).exists());
        }
        let entries: Vec<_> = fs::read_dir(root.join("imported")).unwrap().collect();
        assert_eq!(
            entries.len(),
            1,
            "only the published book dir remains, no tmp/bak leftovers"
        );
        assert!(!tmp.path().join("evil.png").exists());

        // remove_book with forged asset_dir outside imported/ never deletes it
        let outside_dir = root.join("user-important-photos");
        fs::create_dir_all(&outside_dir).unwrap();
        fs::write(outside_dir.join("keep.jpg"), b"keep").unwrap();
        eng.with_storage(|st| {
            let mut forged = first.clone();
            forged.id = "text-like-forged-id".into();
            forged.source_path = None;
            forged.asset_dir = Some(outside_dir.to_string_lossy().into_owned());
            let ch = ChapterRecord {
                book_id: forged.id.clone(),
                chapter_index: 0,
                title: "t".into(),
                char_count: 0,
                content_text: String::new(),
                page_count: 0,
                pages: vec![],
            };
            st.upsert_book_with_chapters(&forged, &[ch])?;
            Ok(())
        })
        .unwrap();
        eng.remove_book("text-like-forged-id").unwrap();
        assert!(
            outside_dir.join("keep.jpg").exists(),
            "forged asset_dir outside imported/ must never be deleted"
        );
    }

    #[test]
    fn publish_guard_drop_without_commit_restores_old_dir_and_cleans_staging() {
        let tmp = TempDirGuard::new("publish-guard");
        let root = tmp.path();
        let final_dir = root.join("published");
        let staging = root.join("staging");
        let bak_dir = root.join("backup");
        fs::create_dir_all(&final_dir).unwrap();
        fs::write(final_dir.join("old.txt"), b"old-content").unwrap();
        fs::create_dir_all(&staging).unwrap();
        fs::write(staging.join("new.txt"), b"new-content").unwrap();

        fs::rename(&final_dir, &bak_dir).unwrap();
        fs::rename(&staging, &final_dir).unwrap();
        {
            let _guard = PublishGuard {
                final_dir: final_dir.clone(),
                backup_dir: Some(bak_dir.clone()),
                committed: false,
            };
            // Simulate DB write failure: _guard drops here without commit
        }
        assert!(final_dir.join("old.txt").exists(), "old version restored");
        assert!(
            !final_dir.join("new.txt").exists(),
            "uncommitted new files removed"
        );
        assert!(
            !staging.exists() && !bak_dir.exists(),
            "no leftover staging or backup"
        );
    }

    #[test]
    fn staged_files_import_groups_naturally_and_library_list_returns_progress_map() {
        let tmp = TempDirGuard::new("staged-files");
        let root = tmp.path().to_path_buf();
        let staging = root.join("cache").join("saf-stream");
        fs::create_dir_all(&staging).unwrap();
        let rows = [
            ("s0.png", "b章/10.png", b"ten" as &[u8]),
            ("s1.png", "b章/2.png", b"two"),
            ("s2.png", "a章/1.png", b"one"),
        ];
        for (f, _, bytes) in rows {
            fs::write(staging.join(f), bytes).unwrap();
        }
        let eng = CoreEngine::open(&root).unwrap();
        let entries: Vec<(String, String)> = rows
            .iter()
            .map(|(f, n, _)| (n.to_string(), f.to_string()))
            .collect();
        let book = eng
            .import_local_staged_files("测试合集", "content://tree/saf1", &staging, &entries)
            .unwrap();
        assert_eq!(book.kind, ContentKind::Image);
        assert_eq!(book.chapter_count, 2);
        assert_eq!(book.page_count_total, Some(3));
        assert!(!staging.exists(), "empty staging dir removed after move");

        let ch0 = eng.get_chapter_test(&book.id, 0);
        let ch1 = eng.get_chapter_test(&book.id, 1);
        assert_eq!(ch0.title, "a章");
        assert_eq!(ch1.title, "b章");
        assert_eq!(
            fs::read(&ch1.pages[0]).unwrap(),
            b"two",
            "natural sort puts 2 before 10"
        );
        assert_eq!(fs::read(&ch1.pages[1]).unwrap(), b"ten");

        eng.save_progress_json(&json!({
            "book_id": book.id, "chapter_index": 1, "locator": {"unit":"page_offset","page_index":1,"page_ratio":0.3}
        })).unwrap();
        let list_data = call_ok(
            eng.invoke(&json!({"v":1,"verb":"library.list","args":{"kind":"image"}}).to_string()),
        );
        let prog_map = list_data
            .get("progress")
            .and_then(Value::as_object)
            .unwrap();
        assert!(
            prog_map.contains_key(&book.id),
            "library.list includes progress map in one call"
        );

        let bad_entries = vec![("x/1.png".to_string(), "../escape.png".to_string())];
        let err = eng
            .import_local_staged_files("bad", "k-bad", &staging, &bad_entries)
            .unwrap_err();
        assert_eq!(err.code(), "BAD_ARGUMENT");
    }

    #[test]
    fn windows_typed_api_persists_and_matches_json_envelope() {
        let tmp = TempDirGuard::new("win-typed-api");
        let eng = CoreEngine::open(tmp.path()).unwrap();
        let book = eng
            .import_local_txt(
                "win.txt",
                "第一章\n窗前的灯亮了整夜。".as_bytes(),
                Some("win://1"),
            )
            .unwrap();
        eng.save_progress_typed(&book.id, 0, Locator::CharOffset { char_offset: 6 })
            .unwrap();
        let got = eng.get_progress_typed(&book.id).unwrap().unwrap();
        assert_eq!(got.locator, Locator::CharOffset { char_offset: 6 });
        let chs = eng.list_chapters_typed(&book.id).unwrap();
        assert_eq!(chs.len(), 1);
        let ch = eng.get_chapter_typed(&book.id, 0, true).unwrap().unwrap();
        assert!(ch.content_text.contains("窗前"));
        assert_eq!(
            eng.list_books_typed(Some(ContentKind::Text)).unwrap().len(),
            1
        );
        eng.set_setting_typed("font", &json!(22)).unwrap();
        assert_eq!(eng.get_setting_typed("font").unwrap(), Some(json!(22)));
    }

    #[test]
    fn cross_type_locators_and_out_of_bounds_rejected_over_envelope() {
        let tmp = TempDirGuard::new("envelope-validation");
        let eng = CoreEngine::open(tmp.path()).unwrap();
        let txt = eng
            .import_local_txt("t.txt", "第一章\n你好世界".as_bytes(), Some("mem://txt1"))
            .unwrap();
        let ci = 0u32;
        // Text book receiving page locator
        let (code, _) = call_err(eng.invoke(&json!({
            "v":1,"verb":"progress.save",
            "args":{"book_id":txt.id,"chapter_index":ci,"locator":{"unit":"page_offset","page_index":0,"page_ratio":0.1}}
        }).to_string()));
        assert_eq!(code, "LOCATOR_KIND_MISMATCH");

        // Char offset beyond chapter length
        let (code2, _) = call_err(eng.invoke(&json!({
            "v":1,"verb":"progress.save",
            "args":{"book_id":txt.id,"chapter_index":ci,"locator":{"unit":"char_offset","char_offset":99999}}
        }).to_string()));
        assert_eq!(code2, "OFFSET_OUT_OF_BOUNDS");
    }

    #[test]
    fn library_search_finds_hits_in_local_txt_with_char_offsets() {
        let tmp = TempDirGuard::new("library-search");
        let eng = CoreEngine::open(tmp.path()).unwrap();
        let txt = eng
            .import_local_txt(
                "搜索测试.txt",
                "第一章 屋檐\n雨落在旧屋的瓦上。\n\n第二章 来信\n信是午后到的。".as_bytes(),
                Some("mem://txt/search"),
            )
            .unwrap();

        let out = call_ok(
            eng.invoke(
                &json!({"v":1,"verb":"library.search","args":{
                "book_id": txt.id, "q": "旧屋"}})
                .to_string(),
            ),
        );
        let items = out.get("items").and_then(Value::as_array).unwrap();
        assert_eq!(items.len(), 1, "本地书应命中 1 章");
        assert_eq!(items[0]["chapter_index"].as_u64(), Some(0));
        assert!(items[0]["title"].as_str().unwrap().contains("屋檐"));
        assert!(items[0]["snippet"].as_str().unwrap().contains("旧屋"));

        // 命中偏移是字符口径（不是字节）：在第一章里 "雨落在旧屋" 的 "旧" 是第 3 个字符。
        let offset = items[0]["offset"].as_u64().unwrap();
        let body = "第一章 屋檐\n雨落在旧屋的瓦上。\n\n第二章 来信\n信是午后到的。";
        let chars: Vec<char> = body.chars().collect();
        assert_eq!(chars[offset as usize], '旧', "offset 必须是字符偏移");

        // 跨章也能命中：搜第二章的词。
        let out2 = call_ok(
            eng.invoke(
                &json!({"v":1,"verb":"library.search","args":{
                "book_id": txt.id, "q": "午后"}})
                .to_string(),
            ),
        );
        let items2 = out2.get("items").and_then(Value::as_array).unwrap();
        assert_eq!(items2.len(), 1);
        assert_eq!(items2[0]["chapter_index"].as_u64(), Some(1));

        // 搜不到时返回空数组（不是报错）。
        let out3 = call_ok(
            eng.invoke(
                &json!({"v":1,"verb":"library.search","args":{
                "book_id": txt.id, "q": "不存在的词"}})
                .to_string(),
            ),
        );
        assert_eq!(
            out3.get("items").and_then(Value::as_array).map(|a| a.len()),
            Some(0)
        );
    }
}
