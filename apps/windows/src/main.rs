#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]
// windows-rs 0.101 marks many APIs safe; we keep explicit unsafe blocks for clarity.
#![allow(unused_unsafe)]
// Wide UI drawing helpers legitimately take many geometry/style args.
#![allow(clippy::too_many_arguments)]

mod bitmaps;
mod controls;
mod fonts;
mod library;
mod reader_comic;
mod reader_text;
mod selftest;
mod ui_draw;
mod uia;
mod wic;
mod worker;

use std::collections::{HashMap, HashSet};
use std::ffi::c_void;
use std::fs::OpenOptions;
use std::io::Write;
use std::path::PathBuf;
use std::sync::Arc;
use std::time::{Duration, Instant, SystemTime, UNIX_EPOCH};

use bitmaps::BmpCache;
use reader_comic::{ComicMode, ComicReader, StripItem};
use reader_text::{TextReader, TextStyleCfg};
use stackview_core::command::CoreEngine;
use stackview_core::domain::{BookRecord, ContentKind, Locator, ProgressRecord};
use ui_draw::{
    ACCENT, COVER_COLORS, DEEP_VERMILION, HAIRLINE, INK, INK_SUB, NIGHT_BG, NIGHT_FG, PAPER_BG,
    Painter, SURFACE, UI_BG, VERMILION, make_text_format,
};
use windows::Win32::Foundation::{HINSTANCE, HWND, LPARAM, LRESULT, POINT, RECT, WPARAM};
use windows::Win32::Graphics::Direct2D::Common::{
    D2D_RECT_F, D2D_SIZE_U, D2D1_ALPHA_MODE_PREMULTIPLIED, D2D1_PIXEL_FORMAT,
};
use windows::Win32::Graphics::Direct2D::*;
use windows::Win32::Graphics::DirectWrite::*;
use windows::Win32::Graphics::Dxgi::Common::DXGI_FORMAT_B8G8R8A8_UNORM;
use windows::Win32::Graphics::Gdi::{
    BeginPaint, EndPaint, HFONT, InvalidateRect, PAINTSTRUCT, UpdateWindow,
};
use windows::Win32::System::Com::{CLSCTX_INPROC_SERVER, CoCreateInstance, CoTaskMemFree};
use windows::Win32::System::LibraryLoader::GetModuleHandleW;
use windows::Win32::System::ProcessStatus::{GetProcessMemoryInfo, PROCESS_MEMORY_COUNTERS};
use windows::Win32::System::Threading::GetCurrentProcess;
use windows::Win32::UI::Controls::{DRAWITEMSTRUCT, EM_GETSEL, ODT_BUTTON};
use windows::Win32::UI::HiDpi::{
    DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2, GetDpiForWindow, SetProcessDpiAwarenessContext,
};
use windows::Win32::UI::Input::KeyboardAndMouse::{
    GetFocus, GetKeyState, SetFocus, VK_ADD, VK_CONTROL, VK_DOWN, VK_ESCAPE, VK_LEFT, VK_NEXT,
    VK_OEM_MINUS, VK_OEM_PLUS, VK_PRIOR, VK_RETURN, VK_RIGHT, VK_SPACE, VK_SUBTRACT, VK_TAB, VK_UP,
};
use windows::Win32::UI::Shell::*;
use windows::Win32::UI::WindowsAndMessaging::*;
use windows::core::{PCWSTR, w};
use worker::{DbJob, DecodeJob, UiEvent, WM_APP_CORE, WorkerHandle};

pub static TRACE_PATH_GLOBAL: std::sync::Mutex<Option<PathBuf>> = std::sync::Mutex::new(None);
pub static TICK_HWND_GLOBAL: std::sync::atomic::AtomicUsize =
    std::sync::atomic::AtomicUsize::new(0);
pub static HR_PENDING_GLOBAL: std::sync::atomic::AtomicBool =
    std::sync::atomic::AtomicBool::new(false);
pub const WM_APP_HR_TICK: u32 = windows::Win32::UI::WindowsAndMessaging::WM_APP + 77;
pub const WINDOW_CLASS: PCWSTR = w!("StackViewFormalWindow");
pub const TIMER_MAIN: usize = 7;

pub const ID_EDIT_SEARCH: u16 = 101;
pub const ID_BTN_IMPORT_TXT: u16 = 201;
pub const ID_BTN_IMPORT_CBZ: u16 = 202;
pub const ID_BTN_IMPORT_FOLDER: u16 = 203;
pub const ID_BTN_FILTER_ALL: u16 = 204;
pub const ID_BTN_FILTER_TEXT: u16 = 205;
pub const ID_BTN_FILTER_IMAGE: u16 = 206;
pub const ID_BTN_CONTINUE: u16 = 207;
pub const ID_BTN_CLEAR_CACHE: u16 = 208;
pub const ID_BTN_DISCOVERY: u16 = 209;
pub const ID_BTN_BACK: u16 = 220;
pub const ID_BTN_PREV_CH: u16 = 221;
pub const ID_BTN_NEXT_CH: u16 = 222;
pub const ID_BTN_TOC: u16 = 223;
pub const ID_BTN_BOOKMARK: u16 = 224;
pub const ID_BTN_PREV_PAGE: u16 = 230;
pub const ID_BTN_NEXT_PAGE: u16 = 231;
pub const ID_BTN_NIGHT: u16 = 232;
pub const ID_BTN_FONT_SIZE: u16 = 233;
pub const ID_BTN_FONT_FAMILY: u16 = 234;
pub const ID_BTN_PAPER: u16 = 235;
pub const ID_BTN_MODE_PAGED: u16 = 240;
pub const ID_BTN_MODE_STRIP: u16 = 241;
pub const ID_BTN_COMIC_PREV: u16 = 242;
pub const ID_BTN_COMIC_NEXT: u16 = 243;
pub const ID_BTN_ZOOM_RESET: u16 = 244;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Screen {
    Shelf,
    Text,
    Comic,
    Discovery,
}

#[derive(Clone)]
pub struct Opts {
    pub data_dir: PathBuf,
    pub no_activate: bool,
    pub software_rt: bool,
    pub trace: Option<PathBuf>,
    pub self_test_out: Option<PathBuf>,
    pub hold_ms: u64,
    pub bench_dir: Option<PathBuf>,
    pub win_w_dip: i32,
    pub win_h_dip: i32,
    pub seed_imports: Vec<PathBuf>,
    pub open_book_target: Option<String>,
    pub cache_mb: u32,
}

impl Opts {
    pub fn from_env() -> Self {
        let args: Vec<String> = std::env::args().collect();
        let default_root = std::env::var_os("LOCALAPPDATA")
            .map(PathBuf::from)
            .unwrap_or_else(|| PathBuf::from("."))
            .join("StackView");
        let mut data_dir = default_root;
        let mut no_activate = false;
        let mut software_rt = false;
        let mut trace = None;
        let mut self_test_out = None;
        let mut hold_ms = 0u64;
        let mut bench_dir = None;
        let mut win_w_dip = 1180;
        let mut win_h_dip = 820;
        let mut seed_imports = Vec::new();
        let mut open_book_target = None;
        // Gate W0-3: the bitmap cache budget is a measured parameter, not a constant.
        let mut cache_mb = 24u32;
        let mut i = 1usize;
        while i < args.len() {
            match args[i].as_str() {
                "--data-dir" if i + 1 < args.len() => {
                    data_dir = PathBuf::from(&args[i + 1]);
                    i += 1;
                }
                "--no-activate" => {
                    no_activate = true;
                }
                "--seed-import" if i + 1 < args.len() => {
                    seed_imports.push(PathBuf::from(&args[i + 1]));
                    i += 1;
                }
                "--open-book" if i + 1 < args.len() => {
                    open_book_target = Some(args[i + 1].clone());
                    i += 1;
                }
                "--software-rt" => {
                    software_rt = true;
                }
                "--trace" if i + 1 < args.len() => {
                    trace = Some(PathBuf::from(&args[i + 1]));
                    i += 1;
                }
                "--self-test" if i + 1 < args.len() => {
                    self_test_out = Some(PathBuf::from(&args[i + 1]));
                    i += 1;
                }
                "--hold-ms" if i + 1 < args.len() => {
                    hold_ms = args[i + 1].parse().unwrap_or(0);
                    i += 1;
                }
                "--bench" if i + 1 < args.len() => {
                    bench_dir = Some(PathBuf::from(&args[i + 1]));
                    i += 1;
                }
                "--cache-mb" if i + 1 < args.len() => {
                    cache_mb = args[i + 1].parse().unwrap_or(24).clamp(16, 256);
                    i += 1;
                }
                "--window-dip" if i + 2 < args.len() => {
                    win_w_dip = args[i + 1].parse().unwrap_or(1180);
                    win_h_dip = args[i + 2].parse().unwrap_or(820);
                    i += 2;
                }
                _ => {}
            }
            i += 1;
        }
        Self {
            data_dir,
            no_activate,
            software_rt,
            trace,
            self_test_out,
            hold_ms,
            bench_dir,
            win_w_dip,
            win_h_dip,
            seed_imports,
            open_book_target,
            cache_mb,
        }
    }
}

pub fn now_ms() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

pub fn trace_json(path: &Option<PathBuf>, event: &str, fields: serde_json::Value) {
    if let Some(p) = path {
        let mut map = match fields {
            serde_json::Value::Object(m) => m,
            _ => serde_json::Map::new(),
        };
        map.insert("event".into(), serde_json::json!(event));
        map.insert("t_ms".into(), serde_json::json!(now_ms()));
        if let Ok(line) = serde_json::to_string(&serde_json::Value::Object(map)) {
            if let Some(parent) = p.parent() {
                let _ = std::fs::create_dir_all(parent);
            }
            if let Ok(mut f) = OpenOptions::new().create(true).append(true).open(p) {
                let _ = f.write_all(line.as_bytes());
                let _ = f.write_all(b"\n");
                let _ = f.flush();
            }
        }
    }
}

pub fn trace_ev(app_opts: &Opts, event: &str, fields: serde_json::Value) {
    trace_json(&app_opts.trace, event, fields);
}

pub fn mem_mb() -> (f64, f64, f64) {
    unsafe {
        let mut pmc: PROCESS_MEMORY_COUNTERS = std::mem::zeroed();
        pmc.cb = std::mem::size_of::<PROCESS_MEMORY_COUNTERS>() as u32;
        let _ = GetProcessMemoryInfo(GetCurrentProcess(), &mut pmc, pmc.cb);
        (
            pmc.WorkingSetSize as f64 / 1048576.0,
            pmc.PagefileUsage as f64 / 1048576.0,
            pmc.PeakWorkingSetSize as f64 / 1048576.0,
        )
    }
}

pub fn client_rect_px(hwnd: HWND) -> (i32, i32) {
    unsafe {
        let mut rc = RECT::default();
        let _ = GetClientRect(hwnd, &mut rc);
        ((rc.right - rc.left).max(1), (rc.bottom - rc.top).max(1))
    }
}

pub fn client_size_dip(hwnd: HWND, dpi: f32) -> (f32, f32) {
    let (w, h) = client_rect_px(hwnd);
    (w as f32 * 96.0 / dpi, h as f32 * 96.0 / dpi)
}

pub fn open_core_offthread(root: PathBuf) -> Arc<CoreEngine> {
    std::thread::Builder::new()
        .name("sv-open-db".into())
        .spawn(move || CoreEngine::open(&root).expect("CoreEngine::open failed"))
        .expect("spawn open-db")
        .join()
        .expect("open-db join")
}

#[derive(Debug, Clone, PartialEq)]
pub struct LayoutKey {
    pub chapter: usize,
    pub font_bits: u32,
    pub line_mult_bits: u32,
    pub indent: bool,
    pub family: u8,
    pub w: u32,
    pub h: u32,
    pub chrome: bool,
}

impl LayoutKey {
    pub fn from_reader(tr: &TextReader, w: f32, h: f32) -> Self {
        Self {
            chapter: tr.chapter_index,
            font_bits: tr.style.font_size.to_bits(),
            line_mult_bits: tr.style.line_mult.to_bits(),
            indent: tr.style.indent,
            family: tr.style.family_idx,
            w: w as u32,
            h: h as u32,
            chrome: tr.chrome,
        }
    }
}

pub struct App {
    pub opts: Opts,
    pub workers: Option<WorkerHandle>,
    pub factory: ID2D1Factory,
    pub dwrite: IDWriteFactory,
    pub wenkan: fonts::WenKaiFontPack,
    pub target: Option<ID2D1HwndRenderTarget>,
    pub dpi: f32,
    pub ui_fonts: library::UiFonts,
    pub text_title_font: IDWriteTextFormat,
    pub text_eyebrow_font: IDWriteTextFormat,
    pub ui_gdi_font: windows::Win32::Graphics::Gdi::HFONT,
    pub cache: BmpCache,
    pub shelf: library::ShelfState,
    pub cover_keys: HashMap<String, String>,
    pub cover_bounds_requested: HashSet<String>,
    pub pending_images: HashSet<String>,
    /// In-flight window-slice decodes (each carries a ~7MB pixel buffer).
    pub pending_window_decodes: usize,
    pub text_reader: Option<TextReader>,
    pub comic_reader: Option<ComicReader>,
    pub text_style: TextStyleCfg,
    pub text_style_loaded: bool,
    pub layout_key_cur: Option<LayoutKey>,
    pub pending_snap_to_page_top: bool,
    pub screen: Screen,
    pub discovery_raw: Option<String>,
    /// 0 = 小说, 1 = 漫画 (V2 discovery rails switch independently of the shelf).
    pub discovery_rail: u8,
    pub open_gen: u64,
    pub chapter_gen: u64,
    pub pending_open_book: Option<String>,
    pub h_search_lbl: HWND,
    pub h_search: HWND,
    pub buttons: Vec<(u16, HWND, String)>,
    pub dirty: bool,
    pub timer_running: bool,
    pub auto_open_done: bool,
    pub hr_ticker: Option<std::sync::Arc<std::sync::atomic::AtomicBool>>,
    pub suppress_search_event: bool,
    pub ctrl_down: bool,
    pub shift_down: bool,
    pub toc_scroll: usize,
    pub last_wheel_turn: Instant,
    pub strip_settle_since: Option<Instant>,
    pub last_saved_key: String,
    pub max_bitmap_h: u32,
    pub max_bitmap_w: u32,
    pub peak_cache_mb: f64,
    pub decode_failed_count: usize,
    pub decode_ok_count: usize,
    pub decoded_keys_seen: std::collections::HashSet<String>,
    pub last_import_ms: u64,
    pub db_gen: u64,
    pub last_imported: Option<BookRecord>,
    pub last_import_error: Option<String>,
    pub last_search_text: String,
    /// Per-book style override currently active (opened book with an override row).
    pub book_style_override: Option<serde_json::Value>,
    /// The book the override belongs to (None when the reader has no override row).
    pub book_style_book_id: Option<String>,
    pub render_times_ms: Vec<f64>,
    pub selftest: Option<selftest::SelfTestState>,
    pub bench: Option<selftest::BenchState>,
    pub selftest_started: bool,
}

fn family_wide(name: &str) -> Vec<u16> {
    name.encode_utf16().chain(std::iter::once(0)).collect()
}

/// family_idx 0 = optional WenKai pack (lazily materialized); 1/2 are system fonts.
pub fn tr_family_is_wenkai(family_idx: u8) -> bool {
    family_idx == 0
}

pub fn build_text_title_fonts(
    dwrite: &IDWriteFactory,
    style: &TextStyleCfg,
    wenkai_name: &str,
    wenkai_col: Option<&IDWriteFontCollection>,
) -> windows::core::Result<(IDWriteTextFormat, IDWriteTextFormat)> {
    unsafe {
        let fw = family_wide(wenkai_name);
        // family 0 (optional WenKai) falls back to the system font when the pack
        // has not been materialized (load failure) — text must never fail to draw.
        let (fam_pc, col): (PCWSTR, Option<&IDWriteFontCollection>) = match style.family_idx {
            0 => (PCWSTR(fw.as_ptr()), wenkai_col),
            1 => (w!("SimSun"), None),
            _ => (w!("Microsoft YaHei"), None),
        };
        let (fam_pc, col) = match style.family_idx {
            0 if col.is_none() => (w!("Microsoft YaHei"), None),
            _ => (fam_pc, col),
        };
        let t = make_text_format(
            dwrite,
            fam_pc,
            col,
            style.font_size * 1.38,
            DWRITE_FONT_WEIGHT_SEMI_BOLD,
            false,
            false,
        )?;
        let e = make_text_format(
            dwrite,
            w!("Microsoft YaHei UI"),
            None,
            11.0,
            DWRITE_FONT_WEIGHT_NORMAL,
            false,
            false,
        )?;
        Ok((t, e))
    }
}

impl App {
    pub fn new(
        opts: Opts,
        factory: ID2D1Factory,
        dwrite: IDWriteFactory,
        wenkan: fonts::WenKaiFontPack,
        dpi: f32,
    ) -> windows::core::Result<Self> {
        let ui_fonts = library::UiFonts::new(&dwrite)?;
        let text_style = TextStyleCfg::default();
        let (text_title_font, text_eyebrow_font) = build_text_title_fonts(
            &dwrite,
            &text_style,
            &wenkan.family_name,
            wenkan.wenkai_collection.as_ref(),
        )?;
        let ui_gdi_font = controls::create_ui_font(dpi as u32, 13);
        let cache_budget = (opts.cache_mb as usize).saturating_mul(1024 * 1024);
        Ok(Self {
            opts,
            workers: None,
            factory,
            dwrite,
            wenkan,
            target: None,
            dpi,
            ui_fonts,
            text_title_font,
            text_eyebrow_font,
            ui_gdi_font,
            cache: BmpCache::new(cache_budget),
            shelf: library::ShelfState::default(),
            cover_keys: HashMap::new(),
            cover_bounds_requested: HashSet::new(),
            pending_images: HashSet::new(),
            pending_window_decodes: 0,
            text_reader: None,
            comic_reader: None,
            text_style,
            text_style_loaded: false,
            layout_key_cur: None,
            pending_snap_to_page_top: false,
            screen: Screen::Shelf,
            discovery_raw: None,
            discovery_rail: 0,
            open_gen: 0,
            chapter_gen: 0,
            pending_open_book: None,
            h_search_lbl: HWND(std::ptr::null_mut()),
            h_search: HWND(std::ptr::null_mut()),
            buttons: Vec::new(),
            dirty: true,
            timer_running: false,
            auto_open_done: false,
            hr_ticker: None,
            suppress_search_event: false,
            ctrl_down: false,
            shift_down: false,
            toc_scroll: 0,
            last_wheel_turn: Instant::now() - Duration::from_millis(1000),
            strip_settle_since: None,
            last_saved_key: String::new(),
            max_bitmap_h: 0,
            max_bitmap_w: 0,
            peak_cache_mb: 0.0,
            decode_failed_count: 0,
            decode_ok_count: 0,
            decoded_keys_seen: std::collections::HashSet::new(),
            last_import_ms: 0,
            db_gen: 100,
            last_imported: None,
            last_import_error: None,
            book_style_override: None,
            book_style_book_id: None,
            last_search_text: String::new(),
            render_times_ms: Vec::new(),
            selftest: None,
            bench: None,
            selftest_started: false,
        })
    }

    pub fn w(&self) -> &WorkerHandle {
        self.workers.as_ref().expect("workers initialized")
    }

    pub fn trace(&self, ev: &str, val: serde_json::Value) {
        trace_ev(&self.opts, ev, val);
    }

    pub fn refresh_text_fonts(&mut self) {
        // Optional WenKai: only materialize the 13.3MB pack when the user selects it.
        if self.text_style.family_idx == 0
            && let Err(e) = self.wenkan.ensure_loaded(&self.dwrite)
        {
            self.trace("wenkai_load_fail", serde_json::json!({"err": e}));
        }
        if let Ok((t, e)) = build_text_title_fonts(
            &self.dwrite,
            &self.text_style,
            &self.wenkan.family_name,
            self.wenkan.wenkai_collection.as_ref(),
        ) {
            self.text_title_font = t;
            self.text_eyebrow_font = e;
        }
    }

    pub fn ensure_target(&mut self, hwnd: HWND) -> windows::core::Result<()> {
        let (px_w, px_h) = client_rect_px(hwnd);
        if px_w <= 1 || px_h <= 1 {
            return Ok(());
        }
        let dpi = unsafe { GetDpiForWindow(hwnd) }.max(96) as f32;
        self.dpi = dpi;
        if self.target.is_some() {
            return Ok(());
        }
        let rt_type = if self.opts.software_rt {
            D2D1_RENDER_TARGET_TYPE_SOFTWARE
        } else {
            D2D1_RENDER_TARGET_TYPE_DEFAULT
        };
        let props = D2D1_RENDER_TARGET_PROPERTIES {
            r#type: rt_type,
            pixelFormat: D2D1_PIXEL_FORMAT {
                alphaMode: D2D1_ALPHA_MODE_PREMULTIPLIED,
                format: DXGI_FORMAT_B8G8R8A8_UNORM,
            },
            dpiX: dpi,
            dpiY: dpi,
            usage: D2D1_RENDER_TARGET_USAGE_NONE,
            minLevel: D2D1_FEATURE_LEVEL_DEFAULT,
        };
        let hprops = D2D1_HWND_RENDER_TARGET_PROPERTIES {
            hwnd,
            pixelSize: D2D_SIZE_U {
                width: px_w as u32,
                height: px_h as u32,
            },
            presentOptions: D2D1_PRESENT_OPTIONS_NONE,
        };
        let target = unsafe { self.factory.CreateHwndRenderTarget(&props, &hprops)? };
        self.target = Some(target);
        self.cache.clear();
        self.pending_images.clear();
        self.pending_window_decodes = 0;
        Ok(())
    }

    pub fn rebuild_ui_font_for_dpi(&mut self, hwnd: HWND) {
        if !self.ui_gdi_font.0.is_null() {
            unsafe {
                let _ = windows::Win32::Graphics::Gdi::DeleteObject(
                    windows::Win32::Graphics::Gdi::HGDIOBJ(self.ui_gdi_font.0),
                );
            }
        }
        self.ui_gdi_font = controls::create_ui_font(self.dpi as u32, 13);
        controls::set_hwnd_font(self.h_search_lbl, self.ui_gdi_font);
        controls::set_hwnd_font(self.h_search, self.ui_gdi_font);
        for (_, bh, _) in &self.buttons {
            controls::set_hwnd_font(*bh, self.ui_gdi_font);
        }
        self.layout_controls(hwnd);
        unsafe {
            let _ = InvalidateRect(Some(hwnd), None, false);
        }
    }

    pub fn create_native_controls(&mut self, hwnd: HWND, instance: HINSTANCE) {
        unsafe {
            self.h_search_lbl = CreateWindowExW(
                WINDOW_EX_STYLE(0),
                w!("STATIC"),
                w!("书架搜索"),
                WINDOW_STYLE(WS_CHILD.0),
                20,
                20,
                76,
                24,
                Some(hwnd),
                None,
                Some(instance),
                None,
            )
            .unwrap_or_default();
            controls::set_hwnd_font(self.h_search_lbl, self.ui_gdi_font);
        }
        self.h_search = controls::create_edit(hwnd, instance, ID_EDIT_SEARCH, false);
        controls::set_cue_banner(self.h_search, "搜索书名 / 作者（Ctrl+K 聚焦）");
        controls::set_hwnd_font(self.h_search, self.ui_gdi_font);

        let defs: &[(u16, &str)] = &[
            (ID_BTN_IMPORT_TXT, "导入 TXT"),
            (ID_BTN_IMPORT_CBZ, "导入 CBZ"),
            (ID_BTN_IMPORT_FOLDER, "导入图片夹"),
            (ID_BTN_FILTER_ALL, "全部"),
            (ID_BTN_FILTER_TEXT, "小说"),
            (ID_BTN_FILTER_IMAGE, "漫画"),
            (ID_BTN_CONTINUE, "继续读"),
            (ID_BTN_CLEAR_CACHE, "清缓存"),
            (ID_BTN_DISCOVERY, "发现"),
            (ID_BTN_BACK, "返回书架"),
            (ID_BTN_PREV_CH, "上一章"),
            (ID_BTN_NEXT_CH, "下一章"),
            (ID_BTN_TOC, "目录"),
            (ID_BTN_BOOKMARK, "加书签"),
            (ID_BTN_PREV_PAGE, "上一页"),
            (ID_BTN_NEXT_PAGE, "下一页"),
            (ID_BTN_NIGHT, "夜间"),
            (ID_BTN_FONT_SIZE, "字号+"),
            (ID_BTN_FONT_FAMILY, "字体:文楷"),
            (ID_BTN_PAPER, "纸色"),
            (ID_BTN_MODE_PAGED, "页漫"),
            (ID_BTN_MODE_STRIP, "条漫"),
            (ID_BTN_COMIC_PREV, "上一页"),
            (ID_BTN_COMIC_NEXT, "下一页"),
            (ID_BTN_ZOOM_RESET, "适合宽度"),
        ];
        for &(id, label) in defs {
            let h = controls::create_owner_button(hwnd, instance, id, label, self.ui_gdi_font);
            self.buttons.push((id, h, label.to_string()));
        }
        self.layout_controls(hwnd);
    }

    pub fn set_btn_label(&self, id: u16, text: &str) {
        if let Some((_, h, _)) = self.buttons.iter().find(|(bid, _, _)| *bid == id) {
            controls::set_text(*h, text);
        }
    }

    pub fn is_accent_button(&self, id: u16) -> bool {
        match id {
            ID_BTN_CONTINUE => true,
            ID_BTN_DISCOVERY => self.screen == Screen::Discovery,
            ID_BTN_FILTER_ALL => self.shelf.filter == library::ShelfFilter::All,
            ID_BTN_FILTER_TEXT => self.shelf.filter == library::ShelfFilter::Text,
            ID_BTN_FILTER_IMAGE => self.shelf.filter == library::ShelfFilter::Image,
            ID_BTN_MODE_PAGED => self
                .comic_reader
                .as_ref()
                .map(|c| c.mode == ComicMode::Paged)
                .unwrap_or(false),
            ID_BTN_MODE_STRIP => self
                .comic_reader
                .as_ref()
                .map(|c| c.mode == ComicMode::Strip)
                .unwrap_or(false),
            _ => false,
        }
    }

    pub fn layout_controls(&self, hwnd: HWND) {
        let (w, h) = client_size_dip(hwnd, self.dpi);
        let scale = self.dpi / 96.0;
        let px = |v: f32| (v * scale).round() as i32;
        let place_btn = |id: u16, rect: (f32, f32, f32, f32), vis: bool| {
            if let Some((_, bh, _)) = self.buttons.iter().find(|(bid, _, _)| *bid == id) {
                controls::set_pos(*bh, px(rect.0), px(rect.1), px(rect.2), px(rect.3), vis);
            }
        };
        let shelf_vis = self.screen == Screen::Shelf;
        controls::set_pos(
            self.h_search_lbl,
            px(28.0),
            px(81.0),
            px(76.0),
            px(24.0),
            shelf_vis,
        );
        controls::set_pos(
            self.h_search,
            px(108.0),
            px(75.0),
            px((w * 0.32).clamp(180.0, 320.0)),
            px(32.0),
            shelf_vis,
        );
        place_btn(ID_BTN_FILTER_ALL, (w - 276.0, 75.0, 62.0, 32.0), shelf_vis);
        place_btn(ID_BTN_FILTER_TEXT, (w - 208.0, 75.0, 62.0, 32.0), shelf_vis);
        place_btn(
            ID_BTN_FILTER_IMAGE,
            (w - 140.0, 75.0, 62.0, 32.0),
            shelf_vis,
        );
        place_btn(ID_BTN_IMPORT_TXT, (28.0, 112.0, 104.0, 32.0), shelf_vis);
        place_btn(ID_BTN_IMPORT_CBZ, (140.0, 112.0, 104.0, 32.0), shelf_vis);
        place_btn(ID_BTN_IMPORT_FOLDER, (252.0, 112.0, 116.0, 32.0), shelf_vis);
        place_btn(ID_BTN_CLEAR_CACHE, (376.0, 112.0, 88.0, 32.0), shelf_vis);
        place_btn(ID_BTN_DISCOVERY, (476.0, 112.0, 88.0, 32.0), shelf_vis);

        let notice_present = self.shelf.importing || self.shelf.notice.is_some();
        let sl = library::shelf_layout(w, h, self.shelf.continue_book().is_some(), notice_present);
        if let Some((hx, hy, hw, hh)) = sl.hero {
            place_btn(
                ID_BTN_CONTINUE,
                (hx + hw - 124.0, hy + hh * 0.5 - 18.0, 108.0, 36.0),
                shelf_vis,
            );
        } else {
            place_btn(ID_BTN_CONTINUE, (0.0, 0.0, 1.0, 1.0), false);
        }

        // Reader controls
        let is_text = self.screen == Screen::Text;
        let is_comic = self.screen == Screen::Comic;
        let chrome = if is_text {
            self.text_reader.as_ref().map(|t| t.chrome).unwrap_or(false)
        } else if is_comic {
            self.comic_reader
                .as_ref()
                .map(|c| c.chrome)
                .unwrap_or(false)
        } else {
            false
        };
        let top_vis = is_text || is_comic;
        let is_discovery = self.screen == Screen::Discovery;
        if is_discovery {
            place_btn(ID_BTN_BACK, (w - 124.0, 16.0, 104.0, 32.0), true);
        } else {
            place_btn(ID_BTN_BACK, (16.0, 10.0, 92.0, 32.0), top_vis);
        }
        place_btn(ID_BTN_TOC, (116.0, 10.0, 76.0, 32.0), top_vis && chrome);
        place_btn(
            ID_BTN_BOOKMARK,
            (200.0, 10.0, 86.0, 32.0),
            top_vis && chrome,
        );
        place_btn(ID_BTN_PREV_CH, (294.0, 10.0, 84.0, 32.0), top_vis && chrome);
        place_btn(ID_BTN_NEXT_CH, (386.0, 10.0, 84.0, 32.0), top_vis && chrome);

        if is_text {
            let fam_name = match self.text_style.family_idx {
                0 => "字体:文楷",
                1 => "字体:宋",
                _ => "字体:黑",
            };
            self.set_btn_label(ID_BTN_FONT_FAMILY, fam_name);
            self.set_btn_label(
                ID_BTN_FONT_SIZE,
                &format!("字号 {}", self.text_style.font_size.round() as u32),
            );
            self.set_btn_label(
                ID_BTN_NIGHT,
                if self.text_style.night {
                    "日间"
                } else {
                    "夜间"
                },
            );
        }
        if is_comic {
            self.set_btn_label(
                ID_BTN_COMIC_PREV,
                if self
                    .comic_reader
                    .as_ref()
                    .map(|c| c.mode == ComicMode::Strip)
                    .unwrap_or(false)
                {
                    "上滚"
                } else {
                    "上一页"
                },
            );
            self.set_btn_label(
                ID_BTN_COMIC_NEXT,
                if self
                    .comic_reader
                    .as_ref()
                    .map(|c| c.mode == ComicMode::Strip)
                    .unwrap_or(false)
                {
                    "下滚"
                } else {
                    "下一页"
                },
            );
        }
        place_btn(
            ID_BTN_FONT_FAMILY,
            (w - 316.0, 10.0, 100.0, 32.0),
            is_text && chrome,
        );
        place_btn(
            ID_BTN_FONT_SIZE,
            (w - 208.0, 10.0, 92.0, 32.0),
            is_text && chrome,
        );
        place_btn(
            ID_BTN_NIGHT,
            (w - 108.0, 10.0, 88.0, 32.0),
            is_text && chrome,
        );
        place_btn(
            ID_BTN_PREV_PAGE,
            (24.0, h - 50.0, 96.0, 34.0),
            is_text && chrome,
        );
        place_btn(
            ID_BTN_NEXT_PAGE,
            (128.0, h - 50.0, 96.0, 34.0),
            is_text && chrome,
        );
        place_btn(
            ID_BTN_PAPER,
            (232.0, h - 50.0, 84.0, 34.0),
            is_text && chrome,
        );

        place_btn(
            ID_BTN_MODE_PAGED,
            (24.0, h - 50.0, 80.0, 34.0),
            is_comic && chrome,
        );
        place_btn(
            ID_BTN_MODE_STRIP,
            (110.0, h - 50.0, 80.0, 34.0),
            is_comic && chrome,
        );
        place_btn(
            ID_BTN_COMIC_PREV,
            (200.0, h - 50.0, 86.0, 34.0),
            is_comic && chrome,
        );
        place_btn(
            ID_BTN_COMIC_NEXT,
            (292.0, h - 50.0, 86.0, 34.0),
            is_comic && chrome,
        );
        place_btn(
            ID_BTN_ZOOM_RESET,
            (386.0, h - 50.0, 96.0, 34.0),
            is_comic && chrome,
        );

        let _ = (
            VK_ESCAPE,
            VK_TAB,
            VK_RETURN,
            ODT_BUTTON,
            D2D_RECT_F::default(),
        );
    }
}

fn wide_vec(s: &str) -> Vec<u16> {
    s.encode_utf16().chain(std::iter::once(0)).collect()
}

pub fn position_ime_for_caret(edit: HWND) -> (bool, i32, i32) {
    unsafe {
        if edit.0.is_null() {
            return (false, 0, 0);
        }
        let mut s_pos: u32 = 0;
        let mut e_pos: u32 = 0;
        SendMessageW(
            edit,
            EM_GETSEL,
            Some(WPARAM(&mut s_pos as *mut u32 as usize)),
            Some(LPARAM(&mut e_pos as *mut u32 as isize)),
        );
        // Measure caret pixel x using the edit control's own font over text before caret
        let len = GetWindowTextLengthW(edit).max(0) as usize;
        let mut buf = vec![0u16; len + 1];
        let got = GetWindowTextW(edit, &mut buf);
        let upto = (e_pos as usize).min(got.max(0) as usize);
        let prefix: &[u16] = &buf[..upto];
        // For multiline find last newline in prefix
        let line_prefix: &[u16] = match prefix.iter().rposition(|&c| c == 10u16) {
            Some(nl) => &prefix[nl + 1..],
            None => prefix,
        };
        let hdc = windows::Win32::Graphics::Gdi::GetDC(Some(edit));
        let hf = HFONT(SendMessageW(edit, WM_GETFONT, None, None).0 as *mut c_void);
        let old = if !hf.0.is_null() {
            windows::Win32::Graphics::Gdi::SelectObject(
                hdc,
                windows::Win32::Graphics::Gdi::HGDIOBJ(hf.0),
            )
        } else {
            windows::Win32::Graphics::Gdi::HGDIOBJ(std::ptr::null_mut())
        };
        let mut sz = windows::Win32::Foundation::SIZE::default();
        let _ = windows::Win32::Graphics::Gdi::GetTextExtentPoint32W(
            hdc,
            line_prefix,
            &mut sz as *mut windows::Win32::Foundation::SIZE,
        );
        if !old.0.is_null() {
            windows::Win32::Graphics::Gdi::SelectObject(hdc, old);
        }
        windows::Win32::Graphics::Gdi::ReleaseDC(Some(edit), hdc);
        let cx = (sz.cx + 6).max(4);
        let line_h = sz.cy.max(18);
        let cand_pos = POINT {
            x: cx,
            y: line_h + 6,
        };
        let comp = windows::Win32::UI::Input::Ime::COMPOSITIONFORM {
            dwStyle: windows::Win32::UI::Input::Ime::CFS_POINT,
            ptCurrentPos: cand_pos,
            rcArea: RECT::default(),
        };
        let cand = windows::Win32::UI::Input::Ime::CANDIDATEFORM {
            dwIndex: 0,
            dwStyle: windows::Win32::UI::Input::Ime::CFS_CANDIDATEPOS,
            ptCurrentPos: cand_pos,
            rcArea: RECT::default(),
        };
        use windows::Win32::UI::Input::Ime::*;
        let himc = ImmGetContext(edit);
        if himc.0.is_null() {
            return (false, cand_pos.x, cand_pos.y);
        }
        let r1 = ImmSetCompositionWindow(himc, &comp).as_bool();
        let r2 = ImmSetCandidateWindow(himc, &cand).as_bool();
        let _ = ImmReleaseContext(edit, himc);
        (r1 && r2, cand_pos.x, cand_pos.y)
    }
}

pub fn pick_file_dialog(hwnd: HWND, kind: &str) -> Option<PathBuf> {
    unsafe {
        let dlg: IFileOpenDialog =
            CoCreateInstance(&FileOpenDialog, None, CLSCTX_INPROC_SERVER).ok()?;
        dlg.SetOptions(FOS_FORCEFILESYSTEM).ok()?;
        let n1 = wide_vec(if kind == "cbz" {
            "漫画包 (*.cbz;*.zip)"
        } else {
            "TXT 小说 (*.txt)"
        });
        let s1 = wide_vec(if kind == "cbz" {
            "*.cbz;*.zip"
        } else {
            "*.txt"
        });
        let n2 = wide_vec("全部文件 (*.*)");
        let s2 = wide_vec("*.*");
        let specs = [
            windows::Win32::UI::Shell::Common::COMDLG_FILTERSPEC {
                pszName: PCWSTR(n1.as_ptr()),
                pszSpec: PCWSTR(s1.as_ptr()),
            },
            windows::Win32::UI::Shell::Common::COMDLG_FILTERSPEC {
                pszName: PCWSTR(n2.as_ptr()),
                pszSpec: PCWSTR(s2.as_ptr()),
            },
        ];
        let _ = dlg.SetFileTypes(&specs);
        if dlg.Show(Some(hwnd)).is_err() {
            return None;
        }
        let item = dlg.GetResult().ok()?;
        let pw = item.GetDisplayName(SIGDN_FILESYSPATH).ok()?;
        let s = pw.to_string().ok();
        if !pw.is_null() {
            CoTaskMemFree(Some(pw.0 as *const c_void));
        }
        s.map(PathBuf::from)
    }
}

pub fn pick_folder_dialog(hwnd: HWND) -> Option<PathBuf> {
    unsafe {
        let dlg: IFileOpenDialog =
            CoCreateInstance(&FileOpenDialog, None, CLSCTX_INPROC_SERVER).ok()?;
        dlg.SetOptions(FOS_FORCEFILESYSTEM | FOS_PICKFOLDERS).ok()?;
        if dlg.Show(Some(hwnd)).is_err() {
            return None;
        }
        let item = dlg.GetResult().ok()?;
        let pw = item.GetDisplayName(SIGDN_FILESYSPATH).ok()?;
        let s = pw.to_string().ok();
        if !pw.is_null() {
            CoTaskMemFree(Some(pw.0 as *const c_void));
        }
        s.map(PathBuf::from)
    }
}

pub fn paged_target_width(w_dip: f32, dpi: f32, chrome: bool) -> u32 {
    let area_w = if chrome { w_dip - 48.0 } else { w_dip - 24.0 };
    ((area_w.max(120.0) * dpi / 96.0) as u32).clamp(600, 2000)
}

pub fn strip_col_w(w_dip: f32) -> f32 {
    (w_dip - 48.0).clamp(200.0, 900.0)
}
pub fn strip_col_x(w_dip: f32) -> f32 {
    ((w_dip - strip_col_w(w_dip)) * 0.5).max(0.0)
}

impl App {
    pub fn post_import_path(&mut self, path: PathBuf) {
        self.shelf.importing = true;
        self.shelf.notice = None;
        self.dirty = true;
        self.trace(
            "import_started",
            serde_json::json!({ "path": path.to_string_lossy(), "is_dir": path.is_dir() }),
        );
        if path.is_dir() {
            self.w().post_db(DbJob::ImportFolder { job_gen: 1, path });
        } else {
            self.w().post_db(DbJob::ImportFile { job_gen: 1, path });
        }
    }

    pub fn open_book(&mut self, hwnd: HWND, book_id: &str) {
        self.db_gen += 1;
        self.open_gen = self.db_gen;
        self.pending_open_book = Some(book_id.to_string());
        self.trace("open_requested", serde_json::json!({ "book_id": book_id }));
        self.w().post_db(DbJob::OpenBook {
            job_gen: self.open_gen,
            book_id: book_id.to_string(),
        });
        // Eagerly load comic mode preference so restored mode is exact on first paint
        self.w().post_db(DbJob::LoadSetting {
            job_gen: self.open_gen,
            key: format!("comic_mode:{}", book_id),
        });
        // Per-book style override (M2.3): load after OpenBook so the reader opens
        // with the book's own style; falls back to the global default when none.
        self.w().post_db(DbJob::LoadBookStyle {
            job_gen: self.open_gen,
            book_id: book_id.to_string(),
        });
        self.dirty = true;
        let _ = hwnd;
    }

    /// Enter (or refresh) the V2 editorial discovery screen. Online fetch stays
    /// on the DB worker; a forced refresh asks the shared core to bypass its TTL.
    pub fn enter_discovery(&mut self, hwnd: HWND, force_refresh: bool) {
        self.screen = Screen::Discovery;
        self.uia_update_snapshot();
        let g = self.w().next_gen();
        self.w().post_db(DbJob::DiscoveryLoad {
            job_gen: g,
            force_refresh,
        });
        self.layout_controls(hwnd);
        self.dirty = true;
        unsafe {
            let _ = InvalidateRect(Some(hwnd), None, false);
        }
    }

    pub fn request_text_body(&mut self, ch: u32) {
        let Some(tr) = self.text_reader.as_ref() else {
            return;
        };
        if ch as usize >= tr.chapters.len() {
            return;
        }
        if tr.bodies.contains_key(&ch) || tr.requested_bodies.contains(&ch) {
            return;
        }
        let book_id = tr.book.id.clone();
        if let Some(trm) = self.text_reader.as_mut() {
            trm.requested_bodies.insert(ch);
        }
        self.w().post_db(DbJob::LoadChapter {
            job_gen: self.chapter_gen,
            book_id,
            chapter_index: ch,
        });
    }

    pub fn request_comic_chapter(&mut self, ch: u32) {
        let Some(cr) = self.comic_reader.as_ref() else {
            return;
        };
        if ch >= cr.chapters.len() as u32 {
            return;
        }
        if cr.pages_by_ch.contains_key(&ch) || cr.requested_chs.contains(&ch) {
            return;
        }
        let book_id = cr.book.id.clone();
        if let Some(crm) = self.comic_reader.as_mut() {
            crm.requested_chs.insert(ch);
        }
        self.w().post_db(DbJob::LoadChapter {
            job_gen: self.chapter_gen,
            book_id,
            chapter_index: ch,
        });
    }

    pub fn save_progress_now(&mut self, reason: &str) {
        let (book_id, kind, ch, loc, key, ratio_f) = match self.screen {
            Screen::Text => {
                let Some(tr) = self.text_reader.as_ref() else {
                    return;
                };
                let loc = Locator::CharOffset {
                    char_offset: tr.anchor_char,
                };
                let key = format!("{}:{}:c:{}", tr.book.id, tr.chapter_index, tr.anchor_char);
                (
                    tr.book.id.clone(),
                    ContentKind::Text,
                    tr.chapter_index as u32,
                    loc,
                    key,
                    0.0f32,
                )
            }
            Screen::Comic => {
                let Some(cr) = self.comic_reader.as_ref() else {
                    return;
                };
                let r = cr.anchor.ratio.clamp(0.0, 1.0);
                let loc = Locator::PageOffset {
                    page_index: cr.anchor.page,
                    page_ratio: r,
                };
                let key = format!(
                    "{}:{}:p:{}:{:.4}",
                    cr.book.id, cr.anchor.chapter, cr.anchor.page, r
                );
                (
                    cr.book.id.clone(),
                    ContentKind::Image,
                    cr.anchor.chapter,
                    loc,
                    key,
                    r,
                )
            }
            Screen::Shelf => return,
            Screen::Discovery => {
                return;
            }
        };
        if self.last_saved_key == key {
            return;
        }
        self.last_saved_key = key.clone();
        self.w().post_db(DbJob::SaveProgress {
            book_id: book_id.clone(),
            chapter_index: ch,
            locator: loc,
        });
        let rec = ProgressRecord {
            book_id: book_id.clone(),
            kind,
            chapter_index: ch,
            locator: loc,
            updated_at_ms: now_ms(),
        };
        self.shelf.progress.insert(book_id.clone(), rec);
        self.trace("progress_queued", serde_json::json!({
            "book_id": book_id, "chapter": ch, "locator": loc, "ratio": ratio_f, "reason": reason
        }));
        self.trace("pos", match self.screen {
            Screen::Text => {
                let (c, o) = self.text_reader.as_ref().map(|t| (t.chapter_index as u32, t.anchor_char)).unwrap_or((ch, 0));
                serde_json::json!({ "book_id": book_id, "unit": "char_offset", "chapter": c, "offset": o, "mode": "novel" })
            }
            _ => {
                let (c, pg, r, m) = self.comic_reader.as_ref().map(|cr| (cr.anchor.chapter, cr.anchor.page, cr.anchor.ratio, if cr.mode == ComicMode::Strip { "strip" } else { "paged" })).unwrap_or((ch, 0, 0.0, "paged"));
                serde_json::json!({ "book_id": book_id, "unit": "page_offset", "chapter": c, "offset": pg, "ratio": r, "mode": m })
            }
        });
    }

    /// Keep the UIA snapshot in sync with the visible screen (Gate W0-1).
    pub fn uia_update_snapshot(&self) {
        let summary = match self.screen {
            Screen::Shelf => {
                let (all, t, c) = self.shelf.counts();
                let _ = all;
                format!("书架：小说 {t} · 漫画 {c}")
            }
            Screen::Text => match self.text_reader.as_ref() {
                Some(tr) => {
                    let ch = tr
                        .chapters
                        .get(tr.chapter_index)
                        .map(|c| c.title.clone())
                        .unwrap_or_default();
                    format!("小说阅读：{} · {}", tr.book.title, ch)
                }
                None => "小说阅读".to_string(),
            },
            Screen::Comic => match self.comic_reader.as_ref() {
                Some(cr) => {
                    let ch = cr
                        .chapters
                        .get(cr.anchor.chapter as usize)
                        .map(|c| c.title.clone())
                        .unwrap_or_default();
                    format!("漫画阅读：{} · {}", cr.book.title, ch)
                }
                None => "漫画阅读".to_string(),
            },
            Screen::Discovery => "在线发现".to_string(),
        };
        uia::set_snapshot("StackView", &summary);
    }
    pub fn go_back_shelf(&mut self, hwnd: HWND) {
        self.book_style_override = None;
        self.book_style_book_id = None;
        self.save_progress_now("leave_reader");
        // V2 memory hygiene: a closed book's decoded pages/windows must not stay
        // resident while the next (possibly tall-strip) book opens.
        self.w().bump_gen();
        self.cache.clear();
        self.pending_images.clear();
        self.pending_window_decodes = 0;
        self.cover_keys.clear();
        self.cover_bounds_requested.clear();
        self.screen = Screen::Shelf;
        self.uia_update_snapshot();
        self.text_reader = None;
        self.comic_reader = None;
        self.pending_open_book = None;
        self.layout_key_cur = None;
        self.w().post_db(DbJob::RefreshShelf { job_gen: 1 });
        self.layout_controls(hwnd);
        self.dirty = true;
        self.trace("shelf_shown", serde_json::json!({}));
    }

    pub fn apply_text_style(&mut self, hwnd: HWND) {
        self.refresh_text_fonts();
        self.layout_key_cur = None;
        if let Some(tr) = self.text_reader.as_mut() {
            tr.style = self.text_style;
            // Build fresh cur layout keeping anchor_char
            tr.layout_prev = None;
            tr.layout_next = None;
        }
        self.w().post_db(DbJob::SaveSetting {
            key: "text_style".into(),
            value: self.text_style.to_json(),
        });
        // M2.3 per-book override: style changes while reading update BOTH the global
        // default and the opened book's override row, so reopening this book restores
        // exactly what the user tuned, while new books pick up the latest default.
        if let Some(bid) = self.book_style_book_id.clone() {
            self.book_style_override = Some(self.text_style.to_json());
            self.w().post_db(DbJob::SaveBookStyle {
                book_id: bid,
                style: self.text_style.to_json(),
            });
        }
        self.layout_controls(hwnd);
        self.dirty = true;
    }

    pub fn handle_worker_events(&mut self, hwnd: HWND) {
        let events = self.w().drain();
        if events.is_empty() {
            return;
        }
        for ev in events {
            match ev {
                UiEvent::DiscoveryLoaded { job_gen, raw } => {
                    if job_gen != self.w().current_gen() {
                        continue;
                    }
                    self.discovery_raw = Some(raw);
                    self.dirty = true;
                }
                UiEvent::ShelfLoaded {
                    books, progress, ..
                } => {
                    let (all_n, t_n, i_n) = (
                        books.len(),
                        books.iter().filter(|b| b.kind == ContentKind::Text).count(),
                        books
                            .iter()
                            .filter(|b| b.kind == ContentKind::Image)
                            .count(),
                    );
                    self.shelf.books = books;
                    for (k, v) in progress {
                        self.shelf.progress.insert(k, v);
                    }
                    self.trace(
                        "shelf_loaded",
                        serde_json::json!({ "total": all_n, "text": t_n, "image": i_n }),
                    );
                    if !self.auto_open_done
                        && let Some(target) = self.opts.open_book_target.clone()
                    {
                        let chosen = if target == "auto:text" {
                            self.shelf
                                .books
                                .iter()
                                .find(|b| b.kind == ContentKind::Text)
                                .map(|b| b.id.clone())
                        } else if target == "auto:image" {
                            self.shelf
                                .books
                                .iter()
                                .find(|b| b.kind == ContentKind::Image)
                                .map(|b| b.id.clone())
                        } else if self.shelf.books.iter().any(|b| b.id == target) {
                            Some(target)
                        } else {
                            None
                        };
                        if let Some(bid) = chosen {
                            self.auto_open_done = true;
                            self.open_book(hwnd, &bid);
                        }
                    }
                    self.queue_cover_decodes();
                    self.layout_controls(hwnd);
                    self.dirty = true;
                }
                UiEvent::ImportDone {
                    result,
                    took_ms,
                    is_folder,
                    ..
                } => {
                    self.shelf.importing = false;
                    self.last_import_ms = took_ms;
                    match result {
                        Ok(book) => {
                            self.shelf.notice = Some(format!(
                                "已导入「{}」· {} 章 / {} 页 · 后台耗时 {} ms",
                                book.title,
                                book.chapter_count,
                                book.page_count_total.unwrap_or(0),
                                took_ms
                            ));
                            self.shelf.notice_error = false;
                            self.trace("import_done", serde_json::json!({
                                "ok": true, "book_id": book.id, "kind": if book.kind == ContentKind::Image { "image" } else { "text" },
                                "title": book.title, "chapters": book.chapter_count, "pages": book.page_count_total.unwrap_or(0),
                                "chars": book.char_count_total.unwrap_or(0), "took_ms": took_ms, "is_folder": is_folder
                            }));
                            self.last_imported = Some(book);
                            self.last_import_error = None;
                        }
                        Err(e) => {
                            self.shelf.notice = Some(format!("导入未完成：{}", e));
                            self.shelf.notice_error = true;
                            self.trace("import_done", serde_json::json!({ "ok": false, "error": e, "took_ms": took_ms, "is_folder": is_folder }));
                            self.last_import_error = Some(e);
                        }
                    }
                    self.queue_cover_decodes();
                    self.layout_controls(hwnd);
                    self.dirty = true;
                }
                UiEvent::BookOpened {
                    job_gen,
                    book,
                    chapters,
                    progress,
                } => {
                    if job_gen != self.open_gen
                        || self.pending_open_book.as_deref() != Some(book.id.as_str())
                    {
                        continue;
                    }
                    self.pending_open_book = None;
                    self.w().bump_gen();
                    self.cache.clear();
                    self.pending_images.clear();
                    self.pending_window_decodes = 0;
                    if let Some(p) = &progress {
                        self.shelf.progress.insert(book.id.clone(), p.clone());
                    }
                    self.db_gen += 1;
                    self.chapter_gen = self.db_gen;
                    if book.kind == ContentKind::Text {
                        let tr = TextReader::new(
                            book.clone(),
                            chapters,
                            progress.clone(),
                            self.text_style,
                        );
                        let ch0 = tr.chapter_index as u32;
                        let off0 = tr.anchor_char;
                        self.trace("restored", serde_json::json!({ "book_id": book.id, "kind": "text", "unit": "char_offset", "chapter": ch0, "offset": off0, "ratio": 0.0, "mode": "novel" }));
                        self.text_reader = Some(tr);
                        self.comic_reader = None;
                        self.screen = Screen::Text;
                        self.uia_update_snapshot();
                        self.layout_key_cur = None;
                        self.pending_snap_to_page_top = false;
                        self.last_saved_key.clear();
                        self.request_text_body(ch0);
                        self.request_text_body(ch0 + 1);
                        if ch0 > 0 {
                            self.request_text_body(ch0 - 1);
                        }
                        self.w().post_db(DbJob::ListBookmarks {
                            job_gen: self.open_gen,
                            book_id: book.id.clone(),
                        });
                    } else {
                        let cr = ComicReader::new(
                            book.clone(),
                            chapters,
                            progress.clone(),
                            ComicMode::Paged,
                        );
                        self.trace("restored", serde_json::json!({ "book_id": book.id, "kind": "image", "unit": "page_offset", "chapter": cr.anchor.chapter, "offset": cr.anchor.page, "ratio": cr.anchor.ratio, "mode": "paged" }));
                        let ch0 = cr.anchor.chapter;
                        self.comic_reader = Some(cr);
                        self.text_reader = None;
                        self.screen = Screen::Comic;
                        self.uia_update_snapshot();
                        self.strip_settle_since = None;
                        self.last_saved_key.clear();
                        self.request_comic_chapter(ch0);
                        self.request_comic_chapter(ch0 + 1);
                        if ch0 > 0 {
                            self.request_comic_chapter(ch0 - 1);
                        }
                        self.w().post_db(DbJob::ListBookmarks {
                            job_gen: self.open_gen,
                            book_id: book.id.clone(),
                        });
                    }
                    self.layout_controls(hwnd);
                    self.dirty = true;
                }
                UiEvent::ChapterLoaded {
                    job_gen,
                    chapter_index,
                    chapter,
                } => {
                    if job_gen != self.chapter_gen {
                        continue;
                    }
                    let Some(ch_rec) = chapter else { continue };
                    if let Some(tr) = self.text_reader.as_mut()
                        && tr.book.id == ch_rec.book_id
                    {
                        tr.bodies.insert(chapter_index, ch_rec.content_text);
                        tr.requested_bodies.remove(&chapter_index);
                        if chapter_index as usize == tr.chapter_index {
                            self.layout_key_cur = None;
                            tr.layout_cur = None;
                        }
                        if chapter_index as usize == tr.chapter_index.wrapping_sub(1)
                            || chapter_index as usize == tr.chapter_index + 1
                        {
                            // neighbor arrived
                            if chapter_index as usize > tr.chapter_index {
                                tr.layout_next = None;
                            } else {
                                tr.layout_prev = None;
                            }
                        }
                    }
                    let mut missing_paths: Vec<String> = Vec::new();
                    if let Some(cr) = self.comic_reader.as_mut()
                        && cr.book.id == ch_rec.book_id
                    {
                        missing_paths = ch_rec
                            .pages
                            .iter()
                            .filter(|p| !cr.bounds.contains_key(p.as_str()))
                            .cloned()
                            .collect();
                        cr.pages_by_ch.insert(chapter_index, ch_rec.pages);
                        cr.requested_chs.remove(&chapter_index);
                    }
                    if !missing_paths.is_empty() {
                        let g = self.w().current_gen();
                        self.w().post_decode(DecodeJob::Bounds {
                            job_gen: g,
                            paths: missing_paths,
                        });
                    }
                    self.dirty = true;
                }
                UiEvent::ImageDecodeFailed {
                    job_gen,
                    key,
                    path,
                    error,
                } => {
                    if job_gen != self.w().current_gen() {
                        continue;
                    }
                    self.pending_images.remove(&key);
                    if key.starts_with("win:") {
                        self.pending_window_decodes = self.pending_window_decodes.saturating_sub(1);
                    }
                    self.decode_failed_count += 1;
                    self.trace(
                        "image_decode_failed",
                        serde_json::json!({ "key": key, "path": path, "error": error }),
                    );
                    self.dirty = true;
                }
                UiEvent::ImageReady {
                    job_gen,
                    key,
                    width,
                    height,
                    src_top,
                    src_height,
                    pixels,
                    ..
                } => {
                    if job_gen != self.w().current_gen() {
                        continue;
                    }
                    if key.starts_with("win:") {
                        static WIN_RD_N: std::sync::atomic::AtomicUsize =
                            std::sync::atomic::AtomicUsize::new(0);
                        if WIN_RD_N.fetch_add(1, std::sync::atomic::Ordering::Relaxed) < 25 {
                            self.trace("win_img_ready", serde_json::json!({ "key": key, "w": width, "h": height, "src_top": src_top, "src_h": src_height }));
                        }
                    }
                    self.pending_images.remove(&key);
                    if key.starts_with("win:") {
                        self.pending_window_decodes = self.pending_window_decodes.saturating_sub(1);
                    }
                    self.decode_ok_count += 1;
                    self.decoded_keys_seen.insert(key.clone());
                    if let Some(rt) = &self.target {
                        let props = D2D1_BITMAP_PROPERTIES {
                            pixelFormat: D2D1_PIXEL_FORMAT {
                                format: DXGI_FORMAT_B8G8R8A8_UNORM,
                                alphaMode: D2D1_ALPHA_MODE_PREMULTIPLIED,
                            },
                            dpiX: 96.0,
                            dpiY: 96.0,
                        };
                        if let Ok(bmp) = unsafe {
                            rt.CreateBitmap(
                                D2D_SIZE_U { width, height },
                                Some(pixels.as_ptr() as *const c_void),
                                width * 4,
                                &props,
                            )
                        } {
                            self.max_bitmap_w = self.max_bitmap_w.max(width);
                            self.max_bitmap_h = self.max_bitmap_h.max(height);
                            self.cache
                                .insert(key, bmp, width, height, src_top, src_height);
                            self.peak_cache_mb = self.peak_cache_mb.max(self.cache.total_mb());
                        }
                    }
                    self.dirty = true;
                }
                UiEvent::BoundsReady { job_gen, items } => {
                    if job_gen != self.w().current_gen() {
                        continue;
                    }
                    let mut cover_jobs = Vec::new();
                    for (p, w, h) in items {
                        if let Some(cr) = self.comic_reader.as_mut() {
                            cr.bounds.insert(p.clone(), (w, h));
                        }
                        for b in &self.shelf.books {
                            if b.cover_path.as_deref() == Some(p.as_str())
                                && b.kind == ContentKind::Image
                            {
                                let ck = cover_key_for(b);
                                self.cover_keys.insert(b.id.clone(), ck.clone());
                                if !self.cache.peek(&ck) && !self.pending_images.contains(&ck) {
                                    let sh = ((w as f32 * 1.4) as u32).min(h).max(1);
                                    cover_jobs.push((ck, p.clone(), sh));
                                }
                            }
                        }
                    }
                    for (ck, path, sh) in cover_jobs {
                        self.pending_images.insert(ck.clone());
                        self.w().post_decode(DecodeJob::Window {
                            job_gen: self.w().current_gen(),
                            key: ck,
                            path,
                            src_top: 0,
                            src_height: sh,
                            target_w: 360,
                        });
                    }
                    self.dirty = true;
                }
                UiEvent::SettingLoaded { key, value, .. } => {
                    if key == "text_style" {
                        self.text_style_loaded = true;
                        if let Some(v) = value {
                            self.text_style = TextStyleCfg::from_json(&v);
                            if let Some(tr) = self.text_reader.as_mut() {
                                tr.style = self.text_style;
                            }
                            self.refresh_text_fonts();
                            self.layout_key_cur = None;
                            self.layout_controls(hwnd);
                            self.dirty = true;
                        }
                    } else if let Some(bid) = key.strip_prefix("comic_mode:")
                        && let Some(m) = value.and_then(|v| v.as_str().map(|s| s.to_string()))
                    {
                        let mut emit_r: Option<(String, u32, u32, f32)> = None;
                        if let Some(cr) = self.comic_reader.as_mut()
                            && cr.book.id == bid
                        {
                            let want = if m == "strip" {
                                ComicMode::Strip
                            } else {
                                ComicMode::Paged
                            };
                            if cr.mode != want {
                                cr.set_mode(want);
                                emit_r = Some((
                                    cr.book.id.clone(),
                                    cr.anchor.chapter,
                                    cr.anchor.page,
                                    cr.anchor.ratio,
                                ));
                            }
                        }
                        if let Some((bid2, ch2, pg2, r2)) = emit_r {
                            self.trace("restored", serde_json::json!({ "book_id": bid2, "kind": "image", "unit": "page_offset", "chapter": ch2, "offset": pg2, "ratio": r2, "mode": m, "from_setting": true }));
                            self.layout_controls(hwnd);
                            self.dirty = true;
                        }
                    }
                }
                UiEvent::BookStyleLoaded {
                    job_gen,
                    book_id,
                    style,
                } => {
                    if job_gen == self.open_gen {
                        self.book_style_book_id = if style.is_some() {
                            Some(book_id.clone())
                        } else {
                            None
                        };
                        self.book_style_override = style.clone();
                        if let Some(v) = style {
                            let st = TextStyleCfg::from_json(&v);
                            self.text_style = st;
                            if let Some(tr) = self.text_reader.as_mut() {
                                tr.style = st;
                            }
                            self.refresh_text_fonts();
                            self.layout_key_cur = None;
                            self.layout_controls(hwnd);
                            self.dirty = true;
                        }
                    }
                }
                UiEvent::BookmarksLoaded { json, .. } => {
                    if let Some(tr) = self.text_reader.as_mut() {
                        tr.bookmarks = json;
                    }
                    if let Some(cr) = self.comic_reader.as_mut() {
                        let _ = cr;
                    }
                    self.dirty = true;
                }
                UiEvent::BookmarkSaved { ok, .. } => {
                    self.trace("bookmark_saved", serde_json::json!({ "ok": ok }));
                    self.shelf.notice = Some(if ok {
                        "已加入书签（写入 SQLite）".into()
                    } else {
                        "书签保存失败".into()
                    });
                    self.shelf.notice_error = !ok;
                    self.dirty = true;
                }
                UiEvent::ProgressSaved {
                    book_id,
                    chapter_index,
                    locator,
                    ok,
                } => {
                    self.trace("progress_committed", serde_json::json!({ "book_id": book_id, "chapter": chapter_index, "locator": locator, "ok": ok }));
                }
                UiEvent::ClearCacheDone {
                    cleared_a,
                    cleared_b,
                    ok,
                    ..
                } => {
                    self.shelf.notice = Some(format!(
                        "清缓存完成（{} 项 / {} 目录），进度与已导入本地书不受影响",
                        cleared_a, cleared_b
                    ));
                    self.shelf.notice_error = !ok;
                    self.trace("cache_cleared", serde_json::json!({ "ok": ok, "cleared_a": cleared_a, "cleared_b": cleared_b }));
                    self.dirty = true;
                }
            }
        }
    }

    pub fn queue_cover_decodes(&mut self) {
        let mut bounds_paths = Vec::new();
        for b in &self.shelf.books {
            if b.kind != ContentKind::Image {
                continue;
            }
            let Some(cp) = b.cover_path.as_ref() else {
                continue;
            };
            let ck = cover_key_for(b);
            self.cover_keys.insert(b.id.clone(), ck.clone());
            if !self.cache.peek(&ck)
                && !self.pending_images.contains(&ck)
                && !self.cover_bounds_requested.contains(cp)
            {
                self.cover_bounds_requested.insert(cp.clone());
                bounds_paths.push(cp.clone());
            }
        }
        if !bounds_paths.is_empty() {
            self.w().post_decode(DecodeJob::Bounds {
                job_gen: self.w().current_gen(),
                paths: bounds_paths,
            });
        }
    }

    pub fn handle_button(&mut self, hwnd: HWND, id: u16) {
        self.trace("button_invoked", serde_json::json!({ "id": id }));
        match id {
            ID_BTN_IMPORT_TXT => {
                if let Some(p) = pick_file_dialog(hwnd, "txt") {
                    self.post_import_path(p);
                }
            }
            ID_BTN_IMPORT_CBZ => {
                if let Some(p) = pick_file_dialog(hwnd, "cbz") {
                    self.post_import_path(p);
                }
            }
            ID_BTN_IMPORT_FOLDER => {
                if let Some(p) = pick_folder_dialog(hwnd) {
                    self.post_import_path(p);
                }
            }
            ID_BTN_FILTER_ALL => {
                self.shelf.filter = library::ShelfFilter::All;
                self.shelf.scroll_y = 0.0;
            }
            ID_BTN_FILTER_TEXT => {
                self.shelf.filter = library::ShelfFilter::Text;
                self.shelf.scroll_y = 0.0;
            }
            ID_BTN_FILTER_IMAGE => {
                self.shelf.filter = library::ShelfFilter::Image;
                self.shelf.scroll_y = 0.0;
            }
            ID_BTN_CLEAR_CACHE => {
                self.w().post_db(DbJob::ClearCache { job_gen: 1 });
                self.shelf.importing = false;
            }
            ID_BTN_DISCOVERY => self.enter_discovery(hwnd, false),
            ID_BTN_CONTINUE => {
                if let Some(cb) = self.shelf.continue_book().cloned() {
                    self.open_book(hwnd, &cb.id);
                }
            }
            ID_BTN_BACK => self.go_back_shelf(hwnd),
            ID_BTN_PREV_CH => self.jump_chapter(hwnd, -1),
            ID_BTN_NEXT_CH => self.jump_chapter(hwnd, 1),
            ID_BTN_TOC => {
                if let Some(tr) = self.text_reader.as_mut() {
                    tr.toc_open = !tr.toc_open;
                    tr.chrome = true;
                }
                if let Some(cr) = self.comic_reader.as_mut() {
                    cr.chrome = !cr.chrome;
                }
            }
            ID_BTN_BOOKMARK => self.add_bookmark_now(),
            ID_BTN_PREV_PAGE => {
                self.turn_text_or_comic(hwnd, false);
            }
            ID_BTN_NEXT_PAGE => {
                self.turn_text_or_comic(hwnd, true);
            }
            ID_BTN_NIGHT => {
                if self.screen == Screen::Comic {
                    if let Some(cr) = self.comic_reader.as_mut() {
                        cr.night = !cr.night;
                        cr.chrome = true;
                    }
                } else {
                    if let Some(tr) = self.text_reader.as_mut() {
                        tr.chrome = true;
                    }
                    self.text_style.night = !self.text_style.night;
                    self.apply_text_style(hwnd);
                }
            }
            ID_BTN_FONT_SIZE => {
                let sizes = [16.0f32, 18.0, 20.0, 22.0, 25.0];
                let cur = self.text_style.font_size;
                let next = sizes
                    .iter()
                    .copied()
                    .find(|s| *s > cur + 0.5)
                    .unwrap_or(16.0);
                self.text_style.font_size = next;
                if let Some(tr) = self.text_reader.as_mut() {
                    tr.chrome = true;
                }
                self.apply_text_style(hwnd);
                self.trace("font_size_changed", serde_json::json!({ "font_size": next, "anchor_char": self.text_reader.as_ref().map(|t| t.anchor_char).unwrap_or(0), "chapter": self.text_reader.as_ref().map(|t| t.chapter_index).unwrap_or(0) }));
            }
            ID_BTN_FONT_FAMILY => {
                self.text_style.family_idx = (self.text_style.family_idx + 1) % 3;
                if let Some(tr) = self.text_reader.as_mut() {
                    tr.chrome = true;
                }
                self.apply_text_style(hwnd);
            }
            ID_BTN_PAPER => {
                self.text_style.paper_idx = (self.text_style.paper_idx + 1) % 3;
                self.apply_text_style(hwnd);
            }
            ID_BTN_MODE_PAGED => self.set_comic_mode(hwnd, ComicMode::Paged),
            ID_BTN_MODE_STRIP => self.set_comic_mode(hwnd, ComicMode::Strip),
            ID_BTN_COMIC_PREV => self.comic_action_step(hwnd, false),
            ID_BTN_COMIC_NEXT => self.comic_action_step(hwnd, true),
            ID_BTN_ZOOM_RESET => {
                if let Some(cr) = self.comic_reader.as_mut() {
                    cr.zoom = 1.0;
                }
            }
            _ => {}
        }
        self.layout_controls(hwnd);
        self.dirty = true;
        unsafe {
            let _ = InvalidateRect(Some(hwnd), None, false);
        }
    }

    pub fn add_bookmark_now(&mut self) {
        if let Some(tr) = self.text_reader.as_ref() {
            let ch = tr.chapter_index as u32;
            let off = tr.anchor_char;
            let label = format!("第 {} 章 · 字 {}", ch + 1, off);
            self.w().post_db(DbJob::SaveBookmark {
                job_gen: 1,
                book_id: tr.book.id.clone(),
                chapter_index: ch,
                locator: Locator::CharOffset { char_offset: off },
                label,
            });
        } else if let Some(cr) = self.comic_reader.as_ref() {
            let ch = cr.anchor.chapter;
            let pg = cr.anchor.page;
            let r = cr.anchor.ratio;
            let label = format!("第 {} 话 · 第 {} 页", ch + 1, pg + 1);
            self.w().post_db(DbJob::SaveBookmark {
                job_gen: 1,
                book_id: cr.book.id.clone(),
                chapter_index: ch,
                locator: Locator::PageOffset {
                    page_index: pg,
                    page_ratio: r,
                },
                label,
            });
        }
    }

    pub fn jump_chapter(&mut self, hwnd: HWND, delta: i32) {
        let _ = hwnd;
        if let Some(tr) = self.text_reader.as_mut() {
            let next = tr.chapter_index as i32 + delta;
            if next >= 0 && (next as usize) < tr.chapters.len() {
                let from = tr.chapter_index;
                let off = if delta > 0 {
                    0
                } else {
                    (tr.chapters[next as usize].char_count as u32).saturating_sub(1)
                };
                tr.commit_navigation(next as usize, off);
                self.pending_snap_to_page_top = delta < 0;
                self.request_text_body(next as u32);
                self.request_text_body((next as u32).saturating_sub(1));
                self.request_text_body(next as u32 + 1);
                self.trace("cross_turn", serde_json::json!({ "kind": "text", "from_ch": from, "to_ch": next, "to_offset": off, "via": "chapter_button" }));
            }
        } else if let Some(cr) = self.comic_reader.as_mut() {
            let next = cr.anchor.chapter as i32 + delta;
            if next >= 0 && (next as usize) < cr.chapters.len() {
                let from = cr.anchor.chapter;
                let pc = cr.chapters[next as usize].page_count.max(1);
                let pg = if delta > 0 { 0 } else { pc - 1 };
                cr.anchor.chapter = next as u32;
                cr.anchor.page = pg;
                cr.anchor.ratio = 0.0;
                cr.anim = None;
                cr.scroll_dirty_from_anchor = true;
                self.request_comic_chapter(next as u32);
                self.trace("cross_turn", serde_json::json!({ "kind": "image", "from_ch": from, "to_ch": next, "to_page": pg, "via": "chapter_button" }));
            }
        }
    }

    pub fn set_comic_mode(&mut self, hwnd: HWND, mode: ComicMode) {
        let mut info: Option<(String, u32, u32, f32)> = None;
        if let Some(cr) = self.comic_reader.as_mut()
            && cr.mode != mode
        {
            cr.set_mode(mode);
            info = Some((
                cr.book.id.clone(),
                cr.anchor.chapter,
                cr.anchor.page,
                cr.anchor.ratio,
            ));
        }
        if let Some((bid, ch, pg, r)) = info {
            self.w().post_db(DbJob::SaveSetting {
                key: format!("comic_mode:{}", bid),
                value: serde_json::json!(if mode == ComicMode::Strip {
                    "strip"
                } else {
                    "paged"
                }),
            });
            self.trace("mode_switch", serde_json::json!({ "book_id": bid, "mode": if mode == ComicMode::Strip { "strip" } else { "paged" }, "chapter": ch, "page": pg, "ratio": r }));
        }
        let _ = hwnd;
    }

    pub fn turn_text_or_comic(&mut self, hwnd: HWND, next: bool) {
        let _ = hwnd;
        if self.screen == Screen::Text {
            let Some(tr) = self.text_reader.as_mut() else {
                return;
            };
            let before_ch = tr.chapter_index;
            if tr.request_turn(next) {
                if tr.is_animating() {
                    self.dirty = true;
                    self.ensure_anim_timer_running(hwnd);
                } else if tr.chapter_index == before_ch {
                    // within chapter page turn: anchor updated
                    let ch = tr.chapter_index as u32;
                    let _off = tr.anchor_char;
                    self.request_text_body(ch + 1);
                    self.request_text_body(ch.saturating_sub(1));
                    self.save_progress_now("turn");
                    self.dirty = true;
                } else {
                    self.dirty = true;
                }
            }
        } else if self.screen == Screen::Comic {
            self.comic_action_step(hwnd, next);
        }
    }

    pub fn comic_action_step(&mut self, hwnd: HWND, next: bool) {
        if self.screen != Screen::Comic {
            return;
        }
        let (w_dip, h_dip) = client_size_dip(hwnd, self.dpi);
        let strip_w = strip_col_w(w_dip);
        let step_dir = if next { 1.0f32 } else { -1.0f32 };
        let Some(cr) = self.comic_reader.as_mut() else {
            return;
        };
        if cr.mode == ComicMode::Paged {
            let fm = cr.flat_map();
            let cur = cr.cur_flat();
            let target = if next { cur + 1 } else { cur.saturating_sub(1) };
            if target < fm.total() && (next || cur > 0) {
                let (from_ch, _) = fm.from_flat(cur);
                let (to_ch, to_pg) = fm.from_flat(target);
                cr.set_paged_flat(target, &fm);
                cr.anim = Some(reader_comic::ComicTurnAnim {
                    from_flat: cur,
                    to_flat: target,
                    forward: next,
                    start: Instant::now(),
                    duration_ms: 170,
                });
                if from_ch != to_ch {
                    self.request_comic_chapter(to_ch as u32);
                    self.request_comic_chapter((to_ch as u32).saturating_sub(1));
                    self.request_comic_chapter(to_ch as u32 + 1);
                    self.trace("cross_turn", serde_json::json!({ "kind": "image", "from_ch": from_ch, "to_ch": to_ch, "to_page": to_pg, "mode": "paged" }));
                }
                self.save_progress_now("comic_paged_turn");
                self.dirty = true;
            }
        } else {
            // Strip step scrolls by 80% viewport and settles into anchor
            cr.on_strip_scrolled((cr.scroll_y + step_dir * h_dip * 0.78).max(0.0), strip_w);
            self.strip_settle_since = Some(Instant::now());
            self.dirty = true;
        }
    }

    pub fn ensure_text_layouts(&mut self, hwnd: HWND) {
        if self.screen != Screen::Text {
            return;
        }
        let (w, h) = client_size_dip(hwnd, self.dpi);
        let key = self
            .text_reader
            .as_ref()
            .map(|tr| LayoutKey::from_reader(tr, w, h));
        let key_changed = self.layout_key_cur != key;
        if key_changed {
            self.layout_key_cur = key;
        }
        let mut logs: Vec<(String, serde_json::Value)> = Vec::new();
        let mut req_chs: Vec<u32> = Vec::new();
        {
            let dwrite = &self.dwrite;
            // Optional WenKai: materialize the pack only when the user selected it.
            if tr_family_is_wenkai(self.text_style.family_idx)
                && let Err(e) = self.wenkan.ensure_loaded(&self.dwrite)
            {
                self.trace("wenkai_load_fail", serde_json::json!({"err": e}));
            }
            let wenkai_name = &self.wenkan.family_name;
            let wenkai_col = self.wenkan.wenkai_collection.as_ref();
            let Some(tr) = self.text_reader.as_mut() else {
                return;
            };
            if key_changed {
                tr.layout_cur = None;
                tr.layout_prev = None;
                tr.layout_next = None;
            }
            let top_pad = 28.0 + if tr.chrome { 54.0 } else { 0.0 };
            let bottom_h = if tr.chrome { 96.0 } else { 26.0 };
            let avail_h = (h - top_pad - bottom_h).max(80.0);
            let max_w = reader_text::body_max_width(w);
            if tr.layout_cur.is_none() {
                if let Some(body) = tr.bodies.get(&(tr.chapter_index as u32)).cloned() {
                    let title = tr
                        .chapters
                        .get(tr.chapter_index)
                        .map(|c| c.title.clone())
                        .unwrap_or_default();
                    let t0 = Instant::now();
                    match reader_text::build_paginated_chapter(
                        dwrite,
                        &title,
                        &body,
                        tr.chapter_index + 1,
                        tr.chapters.len(),
                        &tr.style,
                        wenkai_name,
                        wenkai_col,
                        max_w,
                        avail_h,
                    ) {
                        Ok(lay) => {
                            let us = t0.elapsed().as_micros() as u64;
                            let n = lay.pages.len();
                            let _lay_lc = lay.line_count;
                            let _body_chars_n = body.chars().count() as u32;
                            tr.layout_cur = Some(lay);
                            if self.pending_snap_to_page_top {
                                if let Some(l) = &tr.layout_cur
                                    && !l.pages.is_empty()
                                {
                                    tr.anchor_char = l.pages[l.pages.len() - 1].start_char;
                                }
                                self.pending_snap_to_page_top = false;
                            }
                            logs.push(("paginate".into(), serde_json::json!({ "chapter": tr.chapter_index, "pages": n, "took_us": us, "font_size": tr.style.font_size, "anchor_char": tr.anchor_char })));
                        }
                        Err(e) => {
                            logs.push(("paginate_error".into(), serde_json::json!({ "err": e })));
                        }
                    }
                } else {
                    req_chs.push(tr.chapter_index as u32);
                }
            }
            if tr.chapter_index + 1 < tr.chapters.len() && tr.layout_next.is_none() {
                if let Some(body) = tr.bodies.get(&((tr.chapter_index + 1) as u32)).cloned() {
                    let title = tr.chapters[tr.chapter_index + 1].title.clone();
                    if let Ok(lay) = reader_text::build_paginated_chapter(
                        dwrite,
                        &title,
                        &body,
                        tr.chapter_index + 2,
                        tr.chapters.len(),
                        &tr.style,
                        wenkai_name,
                        wenkai_col,
                        max_w,
                        avail_h,
                    ) {
                        tr.layout_next = Some(lay);
                    }
                } else {
                    req_chs.push((tr.chapter_index + 1) as u32);
                }
            }
            if tr.chapter_index > 0 && tr.layout_prev.is_none() {
                if let Some(body) = tr.bodies.get(&((tr.chapter_index - 1) as u32)).cloned() {
                    let title = tr.chapters[tr.chapter_index - 1].title.clone();
                    if let Ok(lay) = reader_text::build_paginated_chapter(
                        dwrite,
                        &title,
                        &body,
                        tr.chapter_index,
                        tr.chapters.len(),
                        &tr.style,
                        wenkai_name,
                        wenkai_col,
                        max_w,
                        avail_h,
                    ) {
                        tr.layout_prev = Some(lay);
                    }
                } else {
                    req_chs.push((tr.chapter_index - 1) as u32);
                }
            }
        }
        for ch in req_chs {
            self.request_text_body(ch);
        }
        for (ev, v) in logs {
            self.trace(&ev, v);
        }
    }

    pub fn ensure_anim_timer_running(&mut self, hwnd: HWND) {
        self.dirty = true;
        unsafe {
            if !self.timer_running {
                let _ = SetTimer(Some(hwnd), TIMER_MAIN, 16, None);
                self.timer_running = true;
            }
        }
    }

    pub fn ensure_comic_visible_data(&mut self, hwnd: HWND) {
        if self.screen != Screen::Comic {
            return;
        }
        let (w_dip, _h_dip) = client_size_dip(hwnd, self.dpi);
        let mut req_chs: Vec<u32> = Vec::new();
        let mut bounds_req: Vec<String> = Vec::new();
        if let Some(cr) = self.comic_reader.as_mut() {
            if cr.mode == ComicMode::Strip && cr.scroll_dirty_from_anchor {
                let strip_w = strip_col_w(w_dip);
                let path_opt = cr
                    .page_path(cr.anchor.chapter, cr.anchor.page)
                    .map(|s| s.to_string());
                let bounds_ready = path_opt
                    .as_ref()
                    .map(|p| cr.bounds.contains_key(p))
                    .unwrap_or(false);
                let pages_known = cr.pages_by_ch.contains_key(&cr.anchor.chapter);
                if bounds_ready || (pages_known && path_opt.is_none()) {
                    cr.sync_anchor_to_scroll(strip_w);
                }
            }
            let ch = cr.anchor.chapter;
            req_chs.push(ch);
            req_chs.push(ch + 1);
            if ch > 0 {
                req_chs.push(ch.saturating_sub(1));
            }
            let pages_snapshot: Vec<String> = cr.pages_by_ch.get(&ch).cloned().unwrap_or_default();
            for p in pages_snapshot {
                if !cr.bounds.contains_key(&p) && bounds_req.len() < 32 {
                    bounds_req.push(p);
                }
            }
        }
        for c in req_chs {
            self.request_comic_chapter(c);
        }
        if !bounds_req.is_empty() {
            let g = self.w().current_gen();
            self.w().post_decode(DecodeJob::Bounds {
                job_gen: g,
                paths: bounds_req,
            });
        }
    }

    pub fn tick(&mut self, hwnd: HWND) -> bool {
        self.handle_worker_events(hwnd);
        self.ensure_text_layouts(hwnd);
        self.ensure_comic_visible_data(hwnd);
        let mut active = false;

        // Text cross-chapter animation completion
        if self.screen == Screen::Text {
            let mut turn_info: Option<(usize, usize, u32)> = None;
            let mut tr_anim = false;
            if let Some(tr) = self.text_reader.as_mut() {
                if let Some((to_ch, to_off)) = tr.tick_anim() {
                    let from_ch = tr.chapter_index;
                    let backward = to_ch < from_ch;
                    tr.commit_navigation(to_ch, to_off);
                    if backward {
                        self.pending_snap_to_page_top = true;
                    }
                    turn_info = Some((from_ch, to_ch, to_off));
                    self.layout_key_cur = None;
                    self.dirty = true;
                }
                if tr.is_animating() {
                    tr_anim = true;
                    self.dirty = true;
                }
            }
            if let Some((from_ch, to_ch, to_off)) = turn_info {
                self.request_text_body(to_ch as u32);
                self.request_text_body(to_ch as u32 + 1);
                self.trace("cross_turn", serde_json::json!({ "kind": "text", "from_ch": from_ch, "to_ch": to_ch, "to_offset": to_off, "mode": "novel", "via": "chapter_edge_anim" }));
                self.save_progress_now("cross_chapter_anim_done");
            }
            if tr_anim {
                active = true;
            }
        }
        // Comic paged slide animation completion
        if self.screen == Screen::Comic {
            let mut comic_anim_done = false;
            if let Some(cr) = self.comic_reader.as_mut()
                && let Some(a) = &cr.anim
            {
                if a.start.elapsed().as_millis() as u64 >= a.duration_ms {
                    cr.anim = None;
                    comic_anim_done = true;
                    self.dirty = true;
                } else {
                    active = true;
                    self.dirty = true;
                }
            }
            if comic_anim_done {
                self.save_progress_now("comic_anim_done");
            }
        }
        // Strip scroll settle -> save progress
        if self.screen == Screen::Comic
            && let Some(since) = self.strip_settle_since
        {
            if since.elapsed().as_millis() >= 380 {
                self.strip_settle_since = None;
                self.save_progress_now("strip_scroll_settle");
            } else {
                active = true;
            }
        }

        if let Some(bench) = self.bench.as_mut() {
            let _ = bench;
            active = true;
            selftest::tick_bench(self, hwnd);
        }
        if self.selftest.is_some()
            || (self.opts.self_test_out.is_some() && !self.selftest_started)
            || (self.opts.bench_dir.is_some() && self.bench.is_none() && !self.selftest_started)
        {
            active = true;
            selftest::tick_startup_tasks(self, hwnd);
        }
        if self.dirty {
            active = true;
        }

        // Persistent WM_TIMER heartbeat at 40ms when idle (zero drawing if !dirty) + high-res 16ms ticker during animation/bench.
        // Never KillTimer on idle: avoids the classic "state changes while timer stopped and nothing wakes tick()" deadlock.
        let want_hr = active || self.bench.is_some();
        if want_hr && self.hr_ticker.is_none() {
            self.start_hr_ticker(hwnd);
        } else if !want_hr && self.hr_ticker.is_some() {
            self.stop_hr_ticker();
        }
        unsafe {
            if !self.timer_running {
                let _ = SetTimer(Some(hwnd), TIMER_MAIN, 40, None);
                self.timer_running = true;
            }
            if self.dirty {
                let _ = InvalidateRect(Some(hwnd), None, false);
                self.dirty = false;
            }
        }
        active
    }
}

pub fn cover_key_for(b: &BookRecord) -> String {
    format!("cover:{}", b.id)
}

pub fn ease_out_cubic(t: f32) -> f32 {
    let u = 1.0 - t.clamp(0.0, 1.0);
    1.0 - u * u * u
}

pub const TOC_W_MAX: f32 = 390.0;

impl App {
    pub fn focus_next_tabstop(&self, _hwnd: HWND, backwards: bool) -> bool {
        unsafe {
            let mut ordered: Vec<HWND> = Vec::new();
            // Use creation order stored in our vectors (search then buttons), filtered by visible & WS_TABSTOP & enabled
            let mut cand: Vec<HWND> = vec![self.h_search];
            for (_, bh, _) in &self.buttons {
                cand.push(*bh);
            }
            for h in cand {
                if h.0.is_null() {
                    continue;
                }
                if !IsWindowVisible(h).as_bool() {
                    continue;
                }
                let st = GetWindowLongW(h, GWL_STYLE) as u32;
                if (st & WS_DISABLED.0) != 0 {
                    continue;
                }
                if (st & WS_TABSTOP.0) != 0 {
                    ordered.push(h);
                }
            }
            if ordered.is_empty() {
                return false;
            }
            let cur = GetFocus();
            let pos = ordered.iter().position(|&h| h == cur);
            let next_idx = match (pos, backwards) {
                (Some(i), false) => (i + 1) % ordered.len(),
                (Some(i), true) => {
                    if i == 0 {
                        ordered.len() - 1
                    } else {
                        i - 1
                    }
                }
                (None, false) => 0,
                (None, true) => ordered.len() - 1,
            };
            let target = ordered[next_idx];
            let _ = SetFocus(Some(target));
            GetFocus() == target
        }
    }

    pub fn toc_geometry(&self, w: f32, h: f32) -> (f32, f32, f32, f32, usize) {
        let tw = (w * 0.38).clamp(250.0, TOC_W_MAX);
        let rows = (((h - 186.0) / 36.0).floor().max(1.0)) as usize;
        (12.0, 54.0, tw, (rows as f32 * 36.0) + 118.0, rows)
    }

    pub fn draw_text_screen(&self, p: &mut Painter, w: f32, h: f32) {
        let Some(tr) = self.text_reader.as_ref() else {
            p.clear(PAPER_BG);
            p.text(
                "正在从 Rust SQLite 载入小说正文…",
                &self.ui_fonts.section,
                w * 0.5 - 150.0,
                h * 0.45,
                320.0,
                30.0,
                INK,
            );
            return;
        };
        let (bg, _fg, accent) = tr.style.colors();
        p.clear(bg);
        // Four-edge paper page feel (M1 verified token)
        for i in 0..5 {
            let a = 0.05 - i as f32 * 0.009;
            p.rect(i as f32, 0.0, 1.0, h, 0x2B2824, a);
            p.rect(w - 1.0 - i as f32, 0.0, 1.0, h, 0x2B2824, a);
        }
        let total_ch = tr.chapters.len();
        if let Some(anim) = tr.anim_info() {
            let (t, forward) = anim;
            let e = ease_out_cubic(t);
            if forward {
                if let Some(cur) = &tr.layout_cur {
                    let pi = tr.current_page();
                    p.rect(-e * w, 0.0, w, h, bg, 1.0);
                    reader_text::draw_text_page(
                        p,
                        &self.text_title_font,
                        &self.text_eyebrow_font,
                        cur,
                        pi,
                        tr.chapters[tr.chapter_index].title.as_str(),
                        tr.chapter_index + 1,
                        total_ch,
                        &tr.style,
                        w,
                        h,
                        tr.chrome,
                        -e * w,
                    );
                }
                let nx_title = tr
                    .chapters
                    .get(tr.chapter_index + 1)
                    .map(|c| c.title.as_str())
                    .unwrap_or("下一章");
                if let Some(nxt) = &tr.layout_next {
                    p.rect((1.0 - e) * w, 0.0, w, h, bg, 1.0);
                    reader_text::draw_text_page(
                        p,
                        &self.text_title_font,
                        &self.text_eyebrow_font,
                        nxt,
                        0,
                        nx_title,
                        (tr.chapter_index + 2).min(total_ch),
                        total_ch,
                        &tr.style,
                        w,
                        h,
                        tr.chrome,
                        (1.0 - e) * w,
                    );
                } else {
                    let sx = (1.0 - e) * w;
                    p.rect(sx, 0.0, w, h, bg, 1.0);
                    p.text(
                        nx_title,
                        &self.text_title_font,
                        sx + 60.0,
                        120.0,
                        w - 120.0,
                        40.0,
                        _fg,
                    );
                }
            } else {
                if let Some(cur) = &tr.layout_cur {
                    let pi = tr.current_page();
                    p.rect(e * w, 0.0, w, h, bg, 1.0);
                    reader_text::draw_text_page(
                        p,
                        &self.text_title_font,
                        &self.text_eyebrow_font,
                        cur,
                        pi,
                        tr.chapters[tr.chapter_index].title.as_str(),
                        tr.chapter_index + 1,
                        total_ch,
                        &tr.style,
                        w,
                        h,
                        tr.chrome,
                        e * w,
                    );
                }
                let pv_title = tr
                    .chapters
                    .get(tr.chapter_index.saturating_sub(1))
                    .map(|c| c.title.as_str())
                    .unwrap_or("上一章");
                if let Some(pv) = &tr.layout_prev {
                    let pi = pv.pages.len().saturating_sub(1);
                    let sx = (e - 1.0) * w;
                    p.rect(sx, 0.0, w, h, bg, 1.0);
                    reader_text::draw_text_page(
                        p,
                        &self.text_title_font,
                        &self.text_eyebrow_font,
                        pv,
                        pi,
                        pv_title,
                        tr.chapter_index,
                        total_ch,
                        &tr.style,
                        w,
                        h,
                        tr.chrome,
                        sx,
                    );
                } else {
                    let sx = (e - 1.0) * w;
                    p.rect(sx, 0.0, w, h, bg, 1.0);
                    p.text(
                        pv_title,
                        &self.text_title_font,
                        sx + 60.0,
                        120.0,
                        w - 120.0,
                        40.0,
                        _fg,
                    );
                }
            }
        } else if let Some(cur) = &tr.layout_cur {
            reader_text::draw_text_page(
                p,
                &self.text_title_font,
                &self.text_eyebrow_font,
                cur,
                tr.current_page(),
                tr.chapters
                    .get(tr.chapter_index)
                    .map(|c| c.title.as_str())
                    .unwrap_or(""),
                tr.chapter_index + 1,
                total_ch.max(1),
                &tr.style,
                w,
                h,
                tr.chrome,
                0.0,
            );
        } else {
            p.text(
                "正在排版本章…",
                &self.ui_fonts.section,
                64.0,
                140.0,
                320.0,
                30.0,
                accent,
            );
        }

        // Progress hairline at bottom
        let frac = ((tr.chapter_index as f32
            + (tr.current_page() as f32 + 1.0) / tr.current_page_count().max(1) as f32)
            / total_ch.max(1) as f32)
            .clamp(0.0, 1.0);
        p.rect(0.0, h - 3.0, w * frac, 3.0, accent, 0.9);

        if tr.toc_open {
            self.draw_toc_panel(
                p,
                tr.chapters.iter().map(|c| c.title.as_str()).collect(),
                tr.chapter_index,
                tr.bookmarks.len(),
                w,
                h,
            );
        }
    }

    pub fn draw_toc_panel(
        &self,
        p: &mut Painter,
        titles: Vec<&str>,
        cur_ch: usize,
        bm_count: usize,
        w: f32,
        h: f32,
    ) {
        let (px, py, tw, th, rows) = self.toc_geometry(w, h);
        p.rect(0.0, 0.0, w, h, 0x000000, 0.18);
        p.round_rect(px, py, tw, th, 14.0, SURFACE, 1.0);
        p.outline(px, py, tw, th, 14.0, HAIRLINE, 1.0);
        p.text(
            "目录",
            &self.ui_fonts.section,
            px + 18.0,
            py + 12.0,
            120.0,
            28.0,
            INK,
        );
        p.text(
            &format!("共 {} 章 · 书签 {} 条", titles.len(), bm_count),
            &self.ui_fonts.small,
            px + 70.0,
            py + 19.0,
            tw - 88.0,
            20.0,
            INK_SUB,
        );
        let max_scroll = titles.len().saturating_sub(rows);
        let start = self.toc_scroll.min(max_scroll);
        for (i, title) in titles.iter().enumerate().skip(start).take(rows) {
            let ry = py + 52.0 + ((i - start) as f32) * 36.0;
            if i == cur_ch {
                p.round_rect(px + 8.0, ry, tw - 16.0, 33.0, 8.0, 0xFBECE6, 1.0);
            }
            let col = if i == cur_ch { DEEP_VERMILION } else { INK };
            let label = format!("{}  {}", if i == cur_ch { "▶" } else { "" }, title);
            p.text(
                &label,
                &self.ui_fonts.body,
                px + 20.0,
                ry + 5.0,
                tw - 40.0,
                26.0,
                col,
            );
        }
    }

    pub fn draw_comic_screen(&mut self, p: &mut Painter, w: f32, h: f32) {
        let mut jobs: Vec<DecodeJob> = Vec::new();
        let mut missing_bounds_strip: Vec<String> = Vec::new();
        let font_sm = &self.ui_fonts.small;
        let font_body = &self.ui_fonts.body;
        let font_sec = &self.ui_fonts.section;
        if let Some(cr) = self.comic_reader.as_mut() {
            let bg = if cr.night { 0x18181A } else { 0xECEBE7 };
            let fg = if cr.night { NIGHT_FG } else { INK };
            let sub = if cr.night { 0xA39E95 } else { INK_SUB };
            p.clear(bg);
            let job_gen = self.workers.as_ref().map(|w| w.current_gen()).unwrap_or(1);
            let dpi = self.dpi;

            match cr.mode {
                ComicMode::Paged => {
                    let area = if cr.chrome {
                        (24.0, 52.0, (w - 48.0).max(120.0), (h - 114.0).max(120.0))
                    } else {
                        (12.0, 8.0, (w - 24.0).max(120.0), (h - 16.0).max(120.0))
                    };
                    let target_w = paged_target_width(w, dpi, cr.chrome);
                    let fm = cr.flat_map();
                    let mut draw_flat =
                        |p: &mut Painter,
                         cache: &mut BmpCache,
                         pending: &mut HashSet<String>,
                         flat: usize,
                         shift_x: f32,
                         cr: &mut ComicReader,
                         jobs: &mut Vec<DecodeJob>| {
                            let (ch, pg) = fm.from_flat(flat);
                            let bx0 = area.0 + shift_x;
                            p.rect(
                                bx0,
                                area.1,
                                area.2,
                                area.3,
                                if cr.night { 0x202022 } else { 0xF8F7F4 },
                                1.0,
                            );
                            let Some(path) =
                                cr.page_path(ch as u32, pg as u32).map(|s| s.to_string())
                            else {
                                p.text(
                                    &format!("第 {} 话 · 第 {} 页（载入中）", ch + 1, pg + 1),
                                    font_body,
                                    bx0 + 20.0,
                                    area.1 + 30.0,
                                    area.2 - 40.0,
                                    26.0,
                                    sub,
                                );
                                return;
                            };
                            let bounds = cr.bounds.get(&path).copied();
                            let Some((sw, sh_px)) = bounds else {
                                missing_bounds_strip.push(path.clone());
                                p.text(
                                    "读取图像尺寸中…",
                                    font_body,
                                    bx0 + 20.0,
                                    area.1 + 30.0,
                                    area.2 - 40.0,
                                    26.0,
                                    sub,
                                );
                                return;
                            };
                            let base_scale =
                                (area.2 / sw.max(1) as f32).min(area.3 / sh_px.max(1) as f32);
                            let scale = base_scale * cr.zoom.clamp(0.5, 3.0);
                            let disp_w = sw as f32 * scale;
                            let disp_h = sh_px as f32 * scale;
                            let bx = bx0 + (area.2 - disp_w) * 0.5;
                            let by = area.1 + (area.3 - disp_h) * 0.5;
                            p.clip_push(area.0, area.1, area.2, area.3);
                            if sh_px > 4096 {
                                let win_src_h = 2048u32;
                                let num_win = sh_px.div_ceil(win_src_h);
                                for wi in 0..num_win {
                                    let src_top = wi * win_src_h;
                                    let sh = (sh_px - src_top).min(win_src_h);
                                    let wy = by + src_top as f32 * scale;
                                    let wh = sh as f32 * scale;
                                    if wy + wh < area.1 || wy > area.1 + area.3 {
                                        continue;
                                    }
                                    // Off-screen windows must never be drawn or counted as hits: a "hit" that
                                    // painted outside the viewport was exactly what hid the blank strip.
                                    if wy + wh <= 0.0 || wy >= h {
                                        continue;
                                    }
                                    let key = reader_comic::window_key(&path, wi, target_w);
                                    if let Some(entry) = cache.get(&key) {
                                        draw_slice_bitmap(
                                            p, &entry.bmp, bx, wy, disp_w, wh, entry.w, entry.h,
                                        );
                                    } else {
                                        p.rect(bx, wy, disp_w, wh, 0xF3F1EC, 1.0);
                                        if pending.insert(key.clone()) {
                                            jobs.push(DecodeJob::Window {
                                                job_gen,
                                                key,
                                                path: path.clone(),
                                                src_top,
                                                src_height: sh,
                                                target_w,
                                            });
                                        }
                                    }
                                }
                            } else {
                                let key = reader_comic::page_key(&path, target_w);
                                if let Some(entry) = cache.get(&key) {
                                    let dst = D2D_RECT_F {
                                        left: bx,
                                        top: by,
                                        right: bx + disp_w,
                                        bottom: by + disp_h,
                                    };
                                    unsafe {
                                        p.rt.DrawBitmap(
                                            &entry.bmp,
                                            Some(&dst as *const D2D_RECT_F),
                                            1.0,
                                            D2D1_BITMAP_INTERPOLATION_MODE_LINEAR,
                                            None,
                                        );
                                    }
                                } else {
                                    p.text(
                                        "正在解码本页…",
                                        font_body,
                                        bx + 24.0,
                                        by + 24.0,
                                        (disp_w - 48.0).max(80.0),
                                        24.0,
                                        sub,
                                    );
                                    if pending.insert(key.clone()) {
                                        jobs.push(DecodeJob::Page {
                                            job_gen,
                                            key,
                                            path: path.clone(),
                                            target_w,
                                        });
                                    }
                                }
                            }
                            p.clip_pop();
                        };

                    let cur_flat = cr.cur_flat();
                    if let Some(a) = cr.anim {
                        let t = ease_out_cubic(
                            a.start.elapsed().as_secs_f32() * 1000.0 / a.duration_ms as f32,
                        );
                        if a.forward {
                            draw_flat(
                                p,
                                &mut self.cache,
                                &mut self.pending_images,
                                a.from_flat,
                                -t * w,
                                cr,
                                &mut jobs,
                            );
                            draw_flat(
                                p,
                                &mut self.cache,
                                &mut self.pending_images,
                                a.to_flat,
                                (1.0 - t) * w,
                                cr,
                                &mut jobs,
                            );
                        } else {
                            draw_flat(
                                p,
                                &mut self.cache,
                                &mut self.pending_images,
                                a.from_flat,
                                t * w,
                                cr,
                                &mut jobs,
                            );
                            draw_flat(
                                p,
                                &mut self.cache,
                                &mut self.pending_images,
                                a.to_flat,
                                (t - 1.0) * w,
                                cr,
                                &mut jobs,
                            );
                        }
                    } else {
                        draw_flat(
                            p,
                            &mut self.cache,
                            &mut self.pending_images,
                            cur_flat,
                            0.0,
                            cr,
                            &mut jobs,
                        );
                    }
                    // Prefetch next 2 pages
                    for ahead in 1..=2usize {
                        let f = cur_flat + ahead;
                        if f >= fm.total() {
                            break;
                        }
                        let (c2, p2) = fm.from_flat(f);
                        if let Some(path) =
                            cr.page_path(c2 as u32, p2 as u32).map(|s| s.to_string())
                            && cr
                                .bounds
                                .get(&path)
                                .map(|&(_, hh)| hh <= 4096)
                                .unwrap_or(false)
                        {
                            let key = reader_comic::page_key(&path, target_w);
                            if !self.cache.peek(&key) && self.pending_images.insert(key.clone()) {
                                jobs.push(DecodeJob::Page {
                                    job_gen,
                                    key,
                                    path: path.clone(),
                                    target_w,
                                });
                            }
                        }
                    }
                    // Comic chapter strip/chapter status
                    if cr.chrome {
                        let caption = format!(
                            "第 {} / {} 话 · 第 {} 页 · 全书第 {} / {} 页",
                            cr.anchor.chapter + 1,
                            cr.chapters.len(),
                            cr.anchor.page + 1,
                            cur_flat + 1,
                            fm.total()
                        );
                        p.text(
                            &caption,
                            font_sm,
                            492.0,
                            20.0,
                            (w - 512.0).max(100.0),
                            22.0,
                            sub,
                        );
                    }
                    let frac = if fm.total() > 0 {
                        (cur_flat + 1) as f32 / fm.total() as f32
                    } else {
                        0.0
                    };
                    p.rect(0.0, h - 3.0, w * frac, 3.0, VERMILION, 0.95);
                }
                ComicMode::Strip => {
                    let strip_w = strip_col_w(w);
                    let strip_x = strip_col_x(w);
                    let items = cr.strip_items();
                    let heights = cr.strip_heights(strip_w);
                    let mut tops = Vec::with_capacity(items.len());
                    let mut acc = 0.0f32;
                    for hh in &heights {
                        tops.push(acc);
                        acc += *hh;
                    }
                    let total_h = acc;
                    let max_scroll = (total_h - h + 80.0).max(0.0);
                    if cr.scroll_y > max_scroll {
                        cr.scroll_y = max_scroll;
                    }

                    p.rect(
                        strip_x - 12.0,
                        0.0,
                        strip_w + 24.0,
                        h,
                        if cr.night { 0x121214 } else { 0xF7F6F2 },
                        1.0,
                    );
                    p.clip_push(0.0, 0.0, w, h);
                    let view_top = cr.scroll_y - strip_w * 1.5;
                    let view_bot = cr.scroll_y + h + strip_w * 1.5;
                    let target_w = ((strip_w * dpi / 96.0) as u32).clamp(720, 1920);
                    let mut dbg_pages = 0usize;
                    let mut dbg_tall_slices = 0usize;
                    let mut dbg_hits = 0usize;
                    let mut dbg_misses = 0usize;
                    let mut vis_top_dbg = 0.0f32;
                    let mut win_dip_dbg = 0.0f32;
                    for (i, it) in items.iter().enumerate() {
                        let top = tops[i];
                        let sh_item = heights[i];
                        if top + sh_item < view_top || top > view_bot {
                            continue;
                        }
                        let sy = top - cr.scroll_y;
                        match it {
                            StripItem::Seam(ch, title, next_title) => {
                                let bg_card = if cr.night { 0x242226 } else { 0xFBF9F4 };
                                p.round_rect(
                                    strip_x + 16.0,
                                    sy + 14.0,
                                    strip_w - 32.0,
                                    sh_item - 28.0,
                                    14.0,
                                    bg_card,
                                    1.0,
                                );
                                p.rect(
                                    strip_x + 36.0,
                                    sy + 30.0,
                                    3.0,
                                    sh_item - 60.0,
                                    VERMILION,
                                    1.0,
                                );
                                let next_line = match next_title {
                                    Some(nt) => format!("下一话：{}  →", nt),
                                    None => "已到最后话 · 本书读完".to_string(),
                                };
                                p.text(
                                    &format!("第 {} 话「{}」完", ch + 1, title),
                                    font_body,
                                    strip_x + 52.0,
                                    sy + 24.0,
                                    strip_w - 100.0,
                                    28.0,
                                    fg,
                                );
                                p.text(
                                    &next_line,
                                    font_sm,
                                    strip_x + 52.0,
                                    sy + 58.0,
                                    strip_w - 100.0,
                                    22.0,
                                    DEEP_VERMILION,
                                );
                            }
                            StripItem::Page(ch, pg) => {
                                let Some(path) = cr.page_path(*ch, *pg).map(|s| s.to_string())
                                else {
                                    p.rect(strip_x, sy, strip_w, sh_item, 0xEFEDE8, 1.0);
                                    p.text(
                                        &format!(
                                            "第 {} 话 · 第 {} 页（载入页清单）",
                                            ch + 1,
                                            pg + 1
                                        ),
                                        font_sm,
                                        strip_x + 20.0,
                                        sy + 18.0,
                                        strip_w - 40.0,
                                        22.0,
                                        sub,
                                    );
                                    continue;
                                };
                                let Some((sw, sh_px)) = cr.bounds.get(&path).copied() else {
                                    // Bounds not known yet: NEVER request whole-image decode (tall strips must be sliced).
                                    if missing_bounds_strip.len() < 16
                                        && !missing_bounds_strip.contains(&path)
                                    {
                                        missing_bounds_strip.push(path.clone());
                                    }
                                    p.rect(strip_x, sy, strip_w, sh_item, 0xF1EFE9, 1.0);
                                    p.text(
                                        "读取图像尺寸中…",
                                        font_sm,
                                        strip_x + 20.0,
                                        sy + 20.0,
                                        strip_w - 40.0,
                                        22.0,
                                        sub,
                                    );
                                    continue;
                                };
                                dbg_pages += 1;
                                if sh_px > 4096 {
                                    dbg_tall_slices += 1;
                                    // Long-image window slicing (2048 source-pixel windows)
                                    let page_scale = strip_w / sw.max(1) as f32;
                                    let win_src_h = 2048u32;
                                    let num_win = sh_px.div_ceil(win_src_h);
                                    // ROOT CAUSE FIX (Gate W0-2): sy is SCREEN space (top - scroll_y), so the
                                    // visible offset inside this page is (scroll_y - top), never (scroll_y - sy).
                                    // The old expression double-counted scroll_y and pushed every chosen window
                                    // far below the viewport: trace showed hits>0 / misses=0 and still blank.
                                    let win_dip = win_src_h as f32 * page_scale;
                                    let vis_top = (cr.scroll_y - top).max(0.0);
                                    let vis_bot = (cr.scroll_y + h - top).max(0.0);
                                    vis_top_dbg = vis_top;
                                    win_dip_dbg = win_dip;
                                    let first_visible = ((vis_top / win_dip).floor() as u32)
                                        .min(num_win.saturating_sub(1));
                                    let last_visible =
                                        ((vis_bot / win_dip).ceil() as u32 + 1).min(num_win);
                                    let w_start = first_visible.saturating_sub(1);
                                    let w_end = (last_visible + 1).min(num_win);
                                    // Gate W0-3 (deep-dive): each in-flight window decode carries a ~7MB
                                    // pixel buffer; unbounded prefetch across 3 worker threads spiked WS by
                                    // ~25-30MB exactly at tall-strip scroll. Visible windows always decode;
                                    // prefetch windows are throttled by a small in-flight budget.
                                    const PREFETCH_DECODE_BUDGET: usize = 2;
                                    for wi in w_start..w_end {
                                        let src_top = wi * win_src_h;
                                        let sh = (sh_px - src_top).min(win_src_h);
                                        let wy = sy + src_top as f32 * page_scale;
                                        let wh = sh as f32 * page_scale;
                                        let key = reader_comic::window_key(&path, wi, target_w);
                                        if let Some(entry) = self.cache.get(&key) {
                                            dbg_hits += 1;
                                            draw_slice_bitmap(
                                                p, &entry.bmp, strip_x, wy, strip_w, wh, entry.w,
                                                entry.h,
                                            );
                                        } else {
                                            dbg_misses += 1;
                                            p.rect(strip_x, wy, strip_w, wh, 0xF1EFE9, 1.0);
                                            let visible = wi >= first_visible && wi < last_visible;
                                            let budget_ok = visible
                                                || self.pending_window_decodes
                                                    < PREFETCH_DECODE_BUDGET;
                                            if budget_ok && self.pending_images.insert(key.clone())
                                            {
                                                self.pending_window_decodes += 1;
                                                jobs.push(DecodeJob::Window {
                                                    job_gen,
                                                    key,
                                                    path: path.clone(),
                                                    src_top,
                                                    src_height: sh,
                                                    target_w,
                                                });
                                            }
                                        }
                                    }
                                } else {
                                    let key = reader_comic::page_key(&path, target_w);
                                    if let Some(entry) = self.cache.get(&key) {
                                        draw_slice_bitmap(
                                            p, &entry.bmp, strip_x, sy, strip_w, sh_item, entry.w,
                                            entry.h,
                                        );
                                    } else {
                                        p.rect(strip_x, sy, strip_w, sh_item, 0xF1EFE9, 1.0);
                                        p.text(
                                            &format!("解码中 · 第 {} 页", pg + 1),
                                            font_sm,
                                            strip_x + 20.0,
                                            sy + 20.0,
                                            strip_w - 40.0,
                                            22.0,
                                            sub,
                                        );
                                        if self.pending_images.insert(key.clone()) {
                                            jobs.push(DecodeJob::Page {
                                                job_gen,
                                                key,
                                                path: path.clone(),
                                                target_w,
                                            });
                                        }
                                    }
                                }
                            }
                        }
                    }
                    p.clip_pop();
                    {
                        static STRIP_DBG_N: std::sync::atomic::AtomicUsize =
                            std::sync::atomic::AtomicUsize::new(0);
                        let sn = STRIP_DBG_N.fetch_add(1, std::sync::atomic::Ordering::Relaxed);
                        if sn < 5 || sn.is_multiple_of(15) {
                            trace_json(
                                &self.opts.trace,
                                "strip_draw_dbg",
                                serde_json::json!({ "n": sn, "scroll_y": cr.scroll_y, "w_dip": w, "dpi": dpi, "strip_w": strip_w, "target_w": target_w, "pages": dbg_pages, "tall_pages": dbg_tall_slices, "hits": dbg_hits, "misses": dbg_misses, "vis_top": vis_top_dbg, "win_dip": win_dip_dbg, "pending_imgs": self.pending_images.len(), "cache_mb": self.cache.total_mb(), "bounds_cnt": cr.bounds.len(), "pages_by_ch": cr.pages_by_ch.len() }),
                            );
                        }
                    }

                    if cr.chrome {
                        p.text(
                            &format!(
                                "条漫 · 第 {} / {} 话 · 第 {} 页",
                                cr.anchor.chapter + 1,
                                cr.chapters.len(),
                                cr.anchor.page + 1
                            ),
                            font_sm,
                            492.0,
                            20.0,
                            (w - 512.0).max(100.0),
                            22.0,
                            sub,
                        );
                    }
                    let frac = if total_h > 0.0 {
                        ((cr.scroll_y + h * 0.5) / total_h).clamp(0.0, 1.0)
                    } else {
                        0.0
                    };
                    p.rect(0.0, h - 3.0, w * frac, 3.0, VERMILION, 0.95);
                }
            }
            if let Some(bm) = self.bench.as_mut() {
                let _ = bm;
            }
            let _ = (font_sec, NIGHT_BG);
        }
        for job in jobs {
            self.w().post_decode(job);
        }
        if !missing_bounds_strip.is_empty() {
            let g = self.w().current_gen();
            self.w().post_decode(DecodeJob::Bounds {
                job_gen: g,
                paths: missing_bounds_strip,
            });
        }
    }

    pub fn render(&mut self, hwnd: HWND) {
        let t0 = Instant::now();
        if self.ensure_target(hwnd).is_err() {
            return;
        }
        let Some(rt) = self.target.clone() else {
            return;
        };
        let (w, h) = client_size_dip(hwnd, self.dpi);
        let mut p = match Painter::new(&rt) {
            Ok(p) => p,
            Err(_) => return,
        };
        p.begin();
        match self.screen {
            Screen::Shelf => {
                let notice_present = self.shelf.importing || self.shelf.notice.is_some();
                let sl = library::shelf_layout(
                    w,
                    h,
                    self.shelf.continue_book().is_some(),
                    notice_present,
                );
                library::draw_shelf(
                    &mut p,
                    &self.ui_fonts,
                    &self.shelf,
                    &sl,
                    &mut self.cache,
                    &self.cover_keys,
                );
            }
            Screen::Discovery => self.draw_discovery_v2(&mut p, w, h),
            Screen::Text => self.draw_text_screen(&mut p, w, h),
            Screen::Comic => self.draw_comic_screen(&mut p, w, h),
        }
        if let Err(e) = p.end()
            && e.code().0 as u32 == 0x8899_000C
        {
            self.target = None;
            self.cache.clear();
        }
        let dt = t0.elapsed().as_secs_f64() * 1000.0;
        if self.render_times_ms.len() < 30000 {
            self.render_times_ms.push(dt);
        }
    }

    pub fn start_hr_ticker(&mut self, _hwnd: HWND) {
        static HR_ENABLED: std::sync::OnceLock<std::sync::Arc<std::sync::atomic::AtomicBool>> =
            std::sync::OnceLock::new();
        static HR_PENDING: std::sync::OnceLock<std::sync::Arc<std::sync::atomic::AtomicBool>> =
            std::sync::OnceLock::new();
        let enabled = HR_ENABLED.get_or_init(|| {
            let en = std::sync::Arc::new(std::sync::atomic::AtomicBool::new(true));
            let en_t = en.clone();
            let pending = std::sync::Arc::new(std::sync::atomic::AtomicBool::new(false));
            let _ = HR_PENDING.set(pending.clone());
            std::thread::Builder::new()
                .name("sv-singleton-hr-ticker".into())
                .spawn(move || {
                    unsafe {
                        let htimer = CreateWaitableTimerExW(
                            std::ptr::null(),
                            PCWSTR(std::ptr::null()),
                            0x2,
                            0x001F0003,
                        );
                        if htimer.is_null() {
                            return;
                        }
                        let due: i64 = -160_000;
                        let _ = SetWaitableTimer(
                            htimer,
                            &due,
                            16,
                            std::ptr::null(),
                            std::ptr::null(),
                            0,
                        );
                        loop {
                            if !en_t.load(std::sync::atomic::Ordering::Relaxed) {
                                std::thread::sleep(std::time::Duration::from_millis(20));
                                continue;
                            }
                            let wr = WaitForSingleObject(htimer, 100);
                            if wr == 0 {
                                {
                                    let pend = &HR_PENDING_GLOBAL;
                                    if !pend.swap(true, std::sync::atomic::Ordering::Relaxed) {
                                        // Coalesced: post ONE frame tick per window queue until consumed
                                        {
                                            let hval = TICK_HWND_GLOBAL
                                                .load(std::sync::atomic::Ordering::Relaxed);
                                            if hval != 0 {
                                                let hwnd_t = HWND(hval as *mut std::ffi::c_void);
                                                let _ = PostMessageW(
                                                    Some(hwnd_t),
                                                    WM_APP_HR_TICK,
                                                    WPARAM(0),
                                                    LPARAM(0),
                                                );
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        // Defensive cleanup: the ticker thread runs for process lifetime (stop() only pauses).
                        #[allow(unreachable_code)]
                        let _ = CancelWaitableTimer(htimer);
                        #[allow(unreachable_code)]
                        let _ = CloseHandle(htimer);
                    }
                })
                .ok();
            en
        });
        enabled.store(true, std::sync::atomic::Ordering::Relaxed);
        self.hr_ticker = Some(enabled.clone());
    }
    pub fn stop_hr_ticker(&mut self) {
        if let Some(stop) = self.hr_ticker.take() {
            stop.store(false, std::sync::atomic::Ordering::Relaxed);
        }
    }

    pub fn flush_db_sync(&self) {
        let (tx, rx) = std::sync::mpsc::channel();
        self.w().post_db(DbJob::Barrier { tx });
        let _ = rx.recv_timeout(Duration::from_millis(2000));
    }

    pub fn toc_click(&mut self, hwnd: HWND, x: f32, y: f32) -> bool {
        let (w, h) = client_size_dip(hwnd, self.dpi);
        let (px, py, tw, _th, rows) = self.toc_geometry(w, h);
        if x < px || x > px + tw || y < py + 50.0 || y > py + 50.0 + rows as f32 * 36.0 {
            return false;
        }
        let row = ((y - (py + 50.0)) / 36.0).floor().max(0.0) as usize;
        let idx = self.toc_scroll + row;
        if self.screen == Screen::Text {
            if let Some(tr) = self.text_reader.as_mut() {
                if idx < tr.chapters.len() && idx != tr.chapter_index {
                    let from = tr.chapter_index;
                    let off = tr
                        .bodies
                        .get(&(idx as u32))
                        .map(|b| b.chars().count() as u32)
                        .unwrap_or(0);
                    let _ = off;
                    tr.commit_navigation(idx, 0);
                    tr.layout_cur = None;
                    tr.toc_open = false;
                    self.layout_key_cur = None;
                    self.request_text_body(idx as u32);
                    self.request_text_body(idx as u32 + 1);
                    self.save_progress_now("toc_jump");
                    self.trace("cross_turn", serde_json::json!({ "kind": "text", "from_ch": from, "to_ch": idx, "via": "toc" }));
                } else {
                    tr.toc_open = false;
                }
            }
        } else if self.screen == Screen::Comic {
            let mut from_c = None;
            if let Some(cr) = self.comic_reader.as_mut()
                && idx < cr.chapters.len()
            {
                from_c = Some(cr.anchor.chapter);
                cr.anchor.chapter = idx as u32;
                cr.anchor.page = 0;
                cr.anchor.ratio = 0.0;
                cr.anim = None;
                cr.scroll_dirty_from_anchor = true;
            }
            if let Some(fc) = from_c {
                self.request_comic_chapter(idx as u32);
                self.save_progress_now("toc_jump");
                self.trace("cross_turn", serde_json::json!({ "kind": "image", "from_ch": fc, "to_ch": idx, "via": "toc" }));
            }
        }
        let _ = (hwnd, w, h);
        true
    }
}

fn draw_slice_bitmap(
    p: &Painter,
    bmp: &windows::Win32::Graphics::Direct2D::ID2D1Bitmap,
    dx: f32,
    dy: f32,
    dw: f32,
    dh: f32,
    bw: u32,
    bh: u32,
) {
    let dst = D2D_RECT_F {
        left: dx,
        top: dy,
        right: dx + dw,
        bottom: dy + dh + 0.5,
    };
    let src = D2D_RECT_F {
        left: 0.0,
        top: 0.0,
        right: bw as f32,
        bottom: bh as f32,
    };
    unsafe {
        p.rt.DrawBitmap(
            bmp,
            Some(&dst as *const D2D_RECT_F),
            1.0,
            D2D1_BITMAP_INTERPOLATION_MODE_LINEAR,
            Some(&src as *const D2D_RECT_F),
        );
    }
}

fn point_dip(_hwnd: HWND, lparam: LPARAM, dpi: f32) -> (f32, f32) {
    let x = (lparam.0 & 0xFFFF) as i16 as f32;
    let y = ((lparam.0 >> 16) & 0xFFFF) as i16 as f32;
    (x * 96.0 / dpi, y * 96.0 / dpi)
}

fn key_pressed(vk: u16) -> bool {
    unsafe { (GetKeyState(vk as i32) & 0x8000u16 as i16) != 0 }
}

static WND_TRACE_COUNT: std::sync::atomic::AtomicUsize = std::sync::atomic::AtomicUsize::new(0);
#[allow(dead_code)]
unsafe fn early_wnd_log(_msg: u32, _tag: &str) {}
unsafe extern "system" fn wnd_proc(
    hwnd: HWND,
    msg: u32,
    wparam: WPARAM,
    lparam: LPARAM,
) -> LRESULT {
    unsafe {
        if msg == WM_NCCREATE {
            let cs = &*(lparam.0 as *const CREATESTRUCTW);
            SetWindowLongPtrW(hwnd, GWLP_USERDATA, cs.lpCreateParams as isize);
        }
        let state_ptr = GetWindowLongPtrW(hwnd, GWLP_USERDATA) as *mut App;

        match msg {
            WM_NCHITTEST => {
                // Never steal user foreground via caption buttons in no-activate test mode
            }
            WM_MOUSEACTIVATE => {
                if !state_ptr.is_null() && (*state_ptr).opts.no_activate {
                    return LRESULT(MA_NOACTIVATE as isize);
                }
            }
            WM_ERASEBKGND => return LRESULT(1),
            WM_GETOBJECT => {
                if let Some(lr) = uia::handle_wm_getobject(hwnd, wparam, lparam) {
                    return lr;
                }
            }
            WM_PAINT => {
                let mut ps = PAINTSTRUCT::default();
                let _ = BeginPaint(hwnd, &mut ps);
                if !state_ptr.is_null() {
                    (*state_ptr).render(hwnd);
                }
                let _ = EndPaint(hwnd, &ps);
                return LRESULT(0);
            }
            WM_SIZE | WM_DPICHANGED => {
                if !state_ptr.is_null() {
                    let app = &mut *state_ptr;
                    if msg == WM_DPICHANGED {
                        app.dpi = GetDpiForWindow(hwnd).max(96) as f32;
                        let rc = &*(lparam.0 as *const RECT);
                        SetWindowPos(
                            hwnd,
                            None,
                            rc.left,
                            rc.top,
                            rc.right - rc.left,
                            rc.bottom - rc.top,
                            SWP_NOACTIVATE | SWP_NOZORDER,
                        )
                        .ok();
                    }
                    if let Some(target) = &app.target {
                        let (pw, ph) = client_rect_px(hwnd);
                        let _ = target.Resize(&D2D_SIZE_U {
                            width: pw as u32,
                            height: ph as u32,
                        });
                    }
                    app.layout_key_cur = None;
                    app.layout_controls(hwnd);
                    if msg == WM_DPICHANGED {
                        app.rebuild_ui_font_for_dpi(hwnd);
                    }
                    app.dirty = true;
                    let _ = InvalidateRect(Some(hwnd), None, false);
                }
                return LRESULT(0);
            }
            WM_DRAWITEM => {
                if lparam.0 != 0 {
                    let dis = &*(lparam.0 as *const DRAWITEMSTRUCT);
                    if dis.CtlType == ODT_BUTTON {
                        let accent = if state_ptr.is_null() {
                            false
                        } else {
                            (*state_ptr).is_accent_button(dis.CtlID as u16)
                        };
                        controls::draw_owner_button(dis, accent);
                        return LRESULT(1);
                    }
                }
            }
            WM_COMMAND => {
                let id = (wparam.0 & 0xFFFF) as u16;
                let code = ((wparam.0 >> 16) & 0xFFFF) as u32;
                if !state_ptr.is_null() {
                    let app = &mut *state_ptr;
                    if id == ID_EDIT_SEARCH && code == EN_CHANGE {
                        if !app.suppress_search_event {
                            let t = controls::get_text(app.h_search);
                            app.shelf.query = t.clone();
                            app.shelf.scroll_y = 0.0;
                            app.last_search_text = t.clone();
                            app.trace("search_changed", serde_json::json!({ "text": t }));
                            position_ime_for_caret(app.h_search);
                            app.dirty = true;
                            let _ = InvalidateRect(Some(hwnd), None, false);
                        }
                        return LRESULT(0);
                    }
                    if code == BN_CLICKED || (code == 0 && id != ID_EDIT_SEARCH) {
                        app.handle_button(hwnd, id);
                        return LRESULT(0);
                    }
                }
            }
            WM_MOUSEWHEEL => {
                if !state_ptr.is_null() {
                    let app = &mut *state_ptr;
                    let delta = ((wparam.0 >> 16) & 0xFFFF) as i16 as f32 / 120.0;
                    let (mx, _my) = point_dip(hwnd, lparam, app.dpi);
                    let (w, h) = client_size_dip(hwnd, app.dpi);
                    match app.screen {
                        Screen::Shelf => {
                            let notice_present = app.shelf.importing || app.shelf.notice.is_some();
                            let sl = library::shelf_layout(
                                w,
                                h,
                                app.shelf.continue_book().is_some(),
                                notice_present,
                            );
                            let n = app.shelf.filtered_books().len();
                            let rows = n.div_ceil(sl.cols);
                            let max_s = (sl.origin_y + rows as f32 * sl.row_step - h).max(0.0);
                            app.shelf.scroll_y =
                                (app.shelf.scroll_y - delta * 90.0).clamp(0.0, max_s);
                            app.dirty = true;
                            let _ = InvalidateRect(Some(hwnd), None, false);
                        }
                        Screen::Text => {
                            if let Some(tr) = app.text_reader.as_mut() {
                                if tr.toc_open && (12.0..=400.0).contains(&mx) {
                                    let max_s =
                                        tr.chapters.len().saturating_sub(app.toc_geometry(w, h).4);
                                    app.toc_scroll = (app.toc_scroll as i32 - (delta * 3.0) as i32)
                                        .clamp(0, max_s as i32)
                                        as usize;
                                    app.dirty = true;
                                    let _ = InvalidateRect(Some(hwnd), None, false);
                                } else if app.last_wheel_turn.elapsed().as_millis() > 160 {
                                    app.last_wheel_turn = Instant::now();
                                    app.turn_text_or_comic(hwnd, delta < 0.0);
                                }
                            }
                        }
                        Screen::Comic => {
                            if let Some(cr) = app.comic_reader.as_mut() {
                                if cr.mode == ComicMode::Strip {
                                    let sw = strip_col_w(w);
                                    cr.on_strip_scrolled(cr.scroll_y - delta * 140.0, sw);
                                    app.strip_settle_since = Some(Instant::now());
                                    app.dirty = true;
                                    let _ = InvalidateRect(Some(hwnd), None, false);
                                } else if app.last_wheel_turn.elapsed().as_millis() > 150 {
                                    app.last_wheel_turn = Instant::now();
                                    app.comic_action_step(hwnd, delta < 0.0);
                                }
                            }
                        }
                        Screen::Discovery => {}
                    }
                }
                return LRESULT(0);
            }
            WM_LBUTTONDOWN => {
                if !state_ptr.is_null() {
                    let app = &mut *state_ptr;
                    let (x, y) = point_dip(hwnd, lparam, app.dpi);
                    let (w, h) = client_size_dip(hwnd, app.dpi);
                    match app.screen {
                        Screen::Shelf => {
                            let notice_present = app.shelf.importing || app.shelf.notice.is_some();
                            let sl = library::shelf_layout(
                                w,
                                h,
                                app.shelf.continue_book().is_some(),
                                notice_present,
                            );
                            let n = app.shelf.filtered_books().len();
                            match library::hit_shelf_scrolled(x, y, &sl, n, app.shelf.scroll_y) {
                                Some(library::ShelfHit::Continue) => {
                                    if let Some(cb) = app.shelf.continue_book().cloned() {
                                        app.open_book(hwnd, &cb.id);
                                    }
                                }
                                Some(library::ShelfHit::Card(i)) => {
                                    let bid_opt =
                                        app.shelf.filtered_books().get(i).map(|b| b.id.clone());
                                    if let Some(bid) = bid_opt {
                                        app.open_book(hwnd, &bid);
                                    }
                                }
                                None => {}
                            }
                        }
                        Screen::Text => {
                            let toc_open = app
                                .text_reader
                                .as_ref()
                                .map(|t| t.toc_open)
                                .unwrap_or(false);
                            if toc_open {
                                let clicked_in_panel =
                                    x >= 12.0 && x <= 12.0 + app.toc_geometry(w, h).2 && y >= 54.0;
                                if clicked_in_panel {
                                    app.toc_click(hwnd, x, y);
                                } else if let Some(tr) = app.text_reader.as_mut() {
                                    tr.toc_open = false;
                                }
                                app.layout_controls(hwnd);
                                app.dirty = true;
                                let _ = InvalidateRect(Some(hwnd), None, false);
                                return LRESULT(0);
                            }
                            let chrome =
                                app.text_reader.as_ref().map(|t| t.chrome).unwrap_or(false);
                            let in_top = chrome && y < 52.0;
                            let in_bot = chrome && y > h - 56.0;
                            if !in_top && !in_bot {
                                if x < w * 0.24 {
                                    app.turn_text_or_comic(hwnd, false);
                                } else if x > w * 0.76 {
                                    app.turn_text_or_comic(hwnd, true);
                                } else if let Some(tr) = app.text_reader.as_mut() {
                                    tr.chrome = !tr.chrome;
                                    app.layout_controls(hwnd);
                                    app.dirty = true;
                                    let _ = InvalidateRect(Some(hwnd), None, false);
                                }
                            }
                        }
                        Screen::Comic => {
                            let chrome =
                                app.comic_reader.as_ref().map(|c| c.chrome).unwrap_or(false);
                            let in_top = chrome && y < 52.0;
                            let in_bot = chrome && y > h - 56.0;
                            if !in_top && !in_bot {
                                if x < w * 0.2 {
                                    app.comic_action_step(hwnd, false);
                                } else if x > w * 0.8 {
                                    app.comic_action_step(hwnd, true);
                                } else if let Some(cr) = app.comic_reader.as_mut() {
                                    cr.chrome = !cr.chrome;
                                    app.layout_controls(hwnd);
                                    app.dirty = true;
                                    let _ = InvalidateRect(Some(hwnd), None, false);
                                }
                            }
                        }
                        Screen::Discovery => {
                            if (86.0..126.0).contains(&y) && (24.0..300.0).contains(&x) {
                                let rail = if x < 148.0 { 0u8 } else { 1u8 };
                                if app.discovery_rail != rail {
                                    app.discovery_rail = rail;
                                    app.dirty = true;
                                    let _ = InvalidateRect(Some(hwnd), None, false);
                                }
                            } else if x >= w - 232.0 && x <= w - 136.0 && (14.0..56.0).contains(&y)
                            {
                                app.enter_discovery(hwnd, true);
                            }
                        }
                    }
                }
                return LRESULT(0);
            }
            WM_KEYDOWN => {
                if !state_ptr.is_null() {
                    let app = &mut *state_ptr;
                    let vk = wparam.0 as u16;
                    let focus = GetFocus();
                    if vk == VK_TAB.0 {
                        let shift =
                            key_pressed(windows::Win32::UI::Input::KeyboardAndMouse::VK_SHIFT.0)
                                || app.shift_down;
                        app.focus_next_tabstop(hwnd, shift);
                        return LRESULT(0);
                    }
                    if focus == app.h_search {
                        if vk == VK_ESCAPE.0 {
                            let _ = SetFocus(Some(hwnd));
                        }
                        return DefWindowProcW(hwnd, msg, wparam, lparam);
                    }
                    if vk == VK_CONTROL.0 {
                        app.ctrl_down = true;
                    }
                    if vk == windows::Win32::UI::Input::KeyboardAndMouse::VK_SHIFT.0 {
                        app.shift_down = true;
                    }
                    let ctrl = app.ctrl_down || key_pressed(VK_CONTROL.0);
                    if vk == 0x44 && app.screen == Screen::Shelf {
                        app.enter_discovery(hwnd, false);
                        return LRESULT(0);
                    }
                    if app.screen == Screen::Discovery {
                        if vk == 0x31 || vk == VK_LEFT.0 {
                            app.discovery_rail = 0;
                            app.dirty = true;
                            let _ = InvalidateRect(Some(hwnd), None, false);
                            return LRESULT(0);
                        }
                        if vk == 0x32 || vk == VK_RIGHT.0 {
                            app.discovery_rail = 1;
                            app.dirty = true;
                            let _ = InvalidateRect(Some(hwnd), None, false);
                            return LRESULT(0);
                        }
                        if vk == 0x52 {
                            app.enter_discovery(hwnd, true);
                            return LRESULT(0);
                        }
                    }
                    if app.screen == Screen::Discovery && vk == VK_ESCAPE.0 {
                        app.go_back_shelf(hwnd);
                        let _ = InvalidateRect(Some(hwnd), None, false);
                        return LRESULT(0);
                    }
                    if ctrl && vk == 0x4B {
                        // Ctrl+K
                        if app.screen == Screen::Shelf {
                            let _ = SetFocus(Some(app.h_search));
                            position_ime_for_caret(app.h_search);
                        }
                        return LRESULT(0);
                    }
                    if vk == VK_ESCAPE.0 {
                        let toc_open = app
                            .text_reader
                            .as_ref()
                            .map(|t| t.toc_open)
                            .unwrap_or(false);
                        if toc_open {
                            if let Some(tr) = app.text_reader.as_mut() {
                                tr.toc_open = false;
                            }
                            app.dirty = true;
                            let _ = InvalidateRect(Some(hwnd), None, false);
                        } else if app.screen != Screen::Shelf {
                            app.go_back_shelf(hwnd);
                            let _ = InvalidateRect(Some(hwnd), None, false);
                        }
                        return LRESULT(0);
                    }
                    if ctrl && vk == 0x30 {
                        // Ctrl+0 reset zoom
                        if let Some(cr) = app.comic_reader.as_mut() {
                            cr.zoom = 1.0;
                        }
                        app.dirty = true;
                        let _ = InvalidateRect(Some(hwnd), None, false);
                        return LRESULT(0);
                    }
                    if ctrl
                        && (vk == VK_OEM_PLUS.0
                            || vk == VK_ADD.0
                            || vk == VK_OEM_MINUS.0
                            || vk == VK_SUBTRACT.0)
                    {
                        let up = vk == VK_OEM_PLUS.0 || vk == VK_ADD.0;
                        if app.screen == Screen::Text {
                            self_font_delta(app, hwnd, up);
                        } else if let Some(cr) = app.comic_reader.as_mut() {
                            cr.zoom = (cr.zoom + if up { 0.1 } else { -0.1 }).clamp(0.5, 3.0);
                            app.dirty = true;
                        }
                        return LRESULT(0);
                    }
                    match app.screen {
                        Screen::Shelf => {
                            if vk == VK_RETURN.0 {
                                if let Some(cb) = app.shelf.continue_book().cloned() {
                                    app.open_book(hwnd, &cb.id);
                                }
                            } else if vk == VK_RIGHT.0 {
                                app.handle_button(hwnd, ID_BTN_FILTER_TEXT);
                            } else if vk == VK_LEFT.0 {
                                app.handle_button(hwnd, ID_BTN_FILTER_IMAGE);
                            }
                        }
                        Screen::Text => match vk {
                            v if v == VK_RIGHT.0
                                || v == VK_DOWN.0
                                || v == VK_SPACE.0
                                || v == VK_NEXT.0 =>
                            {
                                app.turn_text_or_comic(hwnd, true);
                                app.ensure_anim_timer_running(hwnd);
                                let _ = InvalidateRect(Some(hwnd), None, false);
                            }
                            v if v == VK_LEFT.0 || v == VK_UP.0 || v == VK_PRIOR.0 => {
                                app.turn_text_or_comic(hwnd, false);
                                app.ensure_anim_timer_running(hwnd);
                                let _ = InvalidateRect(Some(hwnd), None, false);
                            }
                            _ if vk == 0x4E => app.handle_button(hwnd, ID_BTN_NIGHT), // N night
                            _ if vk == 0x54 => app.handle_button(hwnd, ID_BTN_TOC),   // T toc
                            _ => {}
                        },
                        Screen::Comic => match vk {
                            v if v == VK_RIGHT.0 || v == VK_DOWN.0 || v == VK_NEXT.0 => {
                                app.comic_action_step(hwnd, true)
                            }
                            v if v == VK_LEFT.0 || v == VK_UP.0 || v == VK_PRIOR.0 => {
                                app.comic_action_step(hwnd, false)
                            }
                            _ if vk == 0x4D => {
                                // M toggle mode
                                let cur = app
                                    .comic_reader
                                    .as_ref()
                                    .map(|c| c.mode)
                                    .unwrap_or(ComicMode::Paged);
                                app.set_comic_mode(
                                    hwnd,
                                    if cur == ComicMode::Paged {
                                        ComicMode::Strip
                                    } else {
                                        ComicMode::Paged
                                    },
                                );
                            }
                            _ => {}
                        },
                        Screen::Discovery => {}
                    }
                }
                return LRESULT(0);
            }
            WM_DROPFILES => {
                if !state_ptr.is_null() {
                    let hdrop = HDROP(wparam.0 as *mut c_void);
                    let count = DragQueryFileW(hdrop, 0xFFFFFFFF, None);
                    let app = &mut *state_ptr;
                    for i in 0..count {
                        let len = DragQueryFileW(hdrop, i, None) as usize;
                        let mut buf = vec![0u16; len + 1];
                        let got = DragQueryFileW(hdrop, i, Some(&mut buf)) as usize;
                        if got > 0 {
                            let s = String::from_utf16_lossy(&buf[..got]);
                            app.trace("drop_file", serde_json::json!({ "path": s }));
                            app.post_import_path(PathBuf::from(s));
                        }
                    }
                    DragFinish(hdrop);
                    app.dirty = true;
                    let _ = InvalidateRect(Some(hwnd), None, false);
                }
                return LRESULT(0);
            }
            WM_KEYUP => {
                if !state_ptr.is_null() {
                    if wparam.0 as u16 == VK_CONTROL.0 {
                        (*state_ptr).ctrl_down = false;
                    }
                    if wparam.0 as u16 == windows::Win32::UI::Input::KeyboardAndMouse::VK_SHIFT.0 {
                        (*state_ptr).shift_down = false;
                    }
                }
                if !state_ptr.is_null() {
                    return DefWindowProcW(hwnd, msg, wparam, lparam);
                }
            }
            WM_APP_HR_TICK | WM_TIMER => {
                if (msg == WM_APP_HR_TICK || wparam.0 == TIMER_MAIN) && !state_ptr.is_null() {
                    if msg == WM_APP_HR_TICK {
                        HR_PENDING_GLOBAL.store(false, std::sync::atomic::Ordering::Relaxed);
                        let mut m_extra: MSG = std::mem::zeroed();
                        unsafe {
                            while PeekMessageW(
                                &mut m_extra,
                                Some(hwnd),
                                WM_APP_HR_TICK,
                                WM_APP_HR_TICK,
                                PM_REMOVE,
                            )
                            .as_bool()
                            {}
                        }
                    }
                    selftest::before_app_tick(&mut *state_ptr, hwnd);
                    (*state_ptr).tick(hwnd);
                }
                return LRESULT(0);
            }
            WM_APP_CORE => {
                if !state_ptr.is_null() {
                    (*state_ptr).handle_worker_events(hwnd);
                    (*state_ptr).ensure_text_layouts(hwnd);
                    let _ = InvalidateRect(Some(hwnd), None, false);
                }
                return LRESULT(0);
            }
            WM_CLOSE => {
                if !state_ptr.is_null() {
                    (*state_ptr).save_progress_now("wm_close");
                    (*state_ptr).flush_db_sync();
                }
                DestroyWindow(hwnd).ok();
                return LRESULT(0);
            }
            WM_DESTROY => {
                let _ = KillTimer(Some(hwnd), TIMER_MAIN);
                PostQuitMessage(0);
                return LRESULT(0);
            }
            _ => {}
        }
        DefWindowProcW(hwnd, msg, wparam, lparam)
    }
}

fn self_font_delta(app: &mut App, hwnd: HWND, up: bool) {
    let sizes = [16.0f32, 18.0, 20.0, 22.0, 25.0, 28.0];
    let cur = app.text_style.font_size;
    let next = if up {
        sizes
            .iter()
            .copied()
            .find(|s| *s > cur + 0.5)
            .unwrap_or(28.0)
    } else {
        sizes
            .iter()
            .copied()
            .rev()
            .find(|s| *s < cur - 0.5)
            .unwrap_or(16.0)
    };
    app.text_style.font_size = next;
    app.apply_text_style(hwnd);
}

#[link(name = "ole32")]
unsafe extern "system" {
    fn OleInitialize(pvReserved: *const c_void) -> i32;
}
fn ole32_init() -> i32 {
    unsafe { OleInitialize(std::ptr::null()) }
}

pub fn run_message_loop() -> i32 {
    let ole_hr = ole32_init();
    let entry_mem = mem_mb();
    unsafe {
        SetProcessDpiAwarenessContext(DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2).ok();
    }
    let opts = Opts::from_env();
    trace_json(
        &opts.trace,
        "process_start",
        serde_json::json!({
            "pid": std::process::id(), "ws_mb": entry_mem.0, "private_mb": entry_mem.1, "data_dir": opts.data_dir.to_string_lossy()
        }),
    );

    {
        if let Ok(mut g) = TRACE_PATH_GLOBAL.lock() {
            *g = opts.trace.clone();
        }
    }
    trace_json(
        &opts.trace,
        "boot_step",
        serde_json::json!({"step":"before_core_open"}),
    );
    let core = open_core_offthread(opts.data_dir.clone());
    trace_json(
        &opts.trace,
        "boot_step",
        serde_json::json!({"step":"core_opened"}),
    );
    let factory: ID2D1Factory =
        unsafe { D2D1CreateFactory(D2D1_FACTORY_TYPE_SINGLE_THREADED, None).expect("D2D factory") };
    let dwrite: IDWriteFactory =
        unsafe { DWriteCreateFactory(DWRITE_FACTORY_TYPE_SHARED).expect("DWrite factory") };

    let instance: HINSTANCE = unsafe { GetModuleHandleW(None).expect("module handle").into() };
    let class_name = wide_vec("StackViewFormalWindow");
    let wc = WNDCLASSEXW {
        cbSize: std::mem::size_of::<WNDCLASSEXW>() as u32,
        style: CS_HREDRAW | CS_VREDRAW,
        lpfnWndProc: Some(wnd_proc),
        hInstance: instance,
        hCursor: unsafe { LoadCursorW(None, IDC_ARROW).unwrap_or_default() },
        lpszClassName: PCWSTR(class_name.as_ptr()),
        hbrBackground: windows::Win32::Graphics::Gdi::HBRUSH(std::ptr::null_mut()),
        ..Default::default()
    };
    unsafe {
        if RegisterClassExW(&wc) == 0 {
            let err = windows::core::Error::from_thread();
            // Already registered is fine
            if err.code().0 as u32 != 1410 {
                trace_json(
                    &opts.trace,
                    "boot_fail",
                    serde_json::json!({"stage":"register_class","err":err.to_string()}),
                );
                return 1;
            }
        }
    }

    // Temporary pointer box so CreateWindowExW WM_NCCREATE sees App after creation via SetWindowLongPtr
    let wenkan_pack = match load_fonts_tmp(&opts) {
        Ok(w) => w,
        Err(e) => {
            trace_json(
                &opts.trace,
                "boot_fail",
                serde_json::json!({"stage":"wenkai_load","err":e}),
            );
            return 3;
        }
    };
    trace_json(
        &opts.trace,
        "boot_step",
        serde_json::json!({"step":"wenkai_pack_ok"}),
    );
    let app = Box::new(
        match App::new(opts.clone(), factory, dwrite, wenkan_pack, 96.0) {
            Ok(a) => a,
            Err(e) => {
                trace_json(
                    &opts.trace,
                    "boot_fail",
                    serde_json::json!({"stage":"app_new","err":e.to_string()}),
                );
                return 4;
            }
        },
    );

    let scale_init =
        (unsafe { windows::Win32::UI::HiDpi::GetDpiForSystem() }.max(96) as f32) / 96.0;
    let ex_style = if opts.no_activate {
        WS_EX_NOACTIVATE
    } else {
        WINDOW_EX_STYLE(0)
    };
    let win_w_px = (opts.win_w_dip as f32 * scale_init) as i32;
    let win_h_px = (opts.win_h_dip as f32 * scale_init) as i32;
    let app_raw = Box::into_raw(app);
    let hwnd = unsafe {
        match CreateWindowExW(
            ex_style,
            PCWSTR(class_name.as_ptr()),
            w!("栈View StackView"),
            WS_OVERLAPPEDWINDOW | WS_CLIPCHILDREN,
            80,
            60,
            win_w_px,
            win_h_px,
            None,
            None,
            Some(instance),
            Some(app_raw as *const c_void),
        ) {
            Ok(h) => h,
            Err(e) => {
                trace_json(
                    &opts.trace,
                    "boot_fail",
                    serde_json::json!({"stage":"create_window","err":e.to_string()}),
                );
                return 5;
            }
        }
    };
    let app = unsafe { &mut *app_raw };
    let dpi = unsafe { GetDpiForWindow(hwnd).max(96) as f32 };
    app.dpi = dpi;
    unsafe {
        let mut adj = RECT {
            left: 0,
            top: 0,
            right: (opts.win_w_dip as f32 * dpi / 96.0) as i32,
            bottom: (opts.win_h_dip as f32 * dpi / 96.0) as i32,
        };
        let exs = GetWindowLongW(hwnd, GWL_EXSTYLE) as u32;
        let _ = windows::Win32::UI::HiDpi::AdjustWindowRectExForDpi(
            &mut adj,
            WS_OVERLAPPEDWINDOW,
            false,
            WINDOW_EX_STYLE(exs),
            dpi as u32,
        );
        SetWindowPos(
            hwnd,
            None,
            60,
            40,
            adj.right - adj.left,
            adj.bottom - adj.top,
            SWP_NOACTIVATE | SWP_NOZORDER,
        )
        .ok();
    }
    app.layout_controls(hwnd); // controls not created yet -> h_search null safe

    // Load WenKai font pack into app (already loaded via load_fonts_tmp)
    let wenkan_ok = app.wenkan.family_name.clone();
    trace_json(
        &opts.trace,
        "wenkai_loaded",
        serde_json::json!({ "family": wenkan_ok, "gdi_registered": app.wenkan.gdi_registered() }),
    );

    TICK_HWND_GLOBAL.store(hwnd.0 as usize, std::sync::atomic::Ordering::Relaxed);
    app.uia_update_snapshot();
    app.create_native_controls(hwnd, instance);
    app.rebuild_ui_font_for_dpi(hwnd);
    app.layout_controls(hwnd);
    app.workers = Some(worker::start_workers(core, hwnd.0 as isize));

    // Initial settings & shelf load on worker threads (zero SQLite on UI thread)
    app.w().post_db(DbJob::LoadSetting {
        job_gen: 1,
        key: "text_style".into(),
    });
    app.w().post_db(DbJob::RefreshShelf { job_gen: 1 });
    for sp in app.opts.seed_imports.clone() {
        app.post_import_path(sp);
    }

    unsafe {
        DragAcceptFiles(hwnd, true);
        if opts.no_activate {
            let _ = ShowWindow(hwnd, SW_SHOWNOACTIVATE);
        } else {
            let _ = ShowWindow(hwnd, SW_SHOW);
            let _ = SetForegroundWindow(hwnd).ok();
        }
        let _ = UpdateWindow(hwnd);
        SetTimer(Some(hwnd), TIMER_MAIN, 16, None);
    }

    trace_json(
        &opts.trace,
        "window_shown",
        serde_json::json!({ "ole_init_hr": ole_hr,
            "hwnd": hwnd.0 as usize, "no_activate": opts.no_activate, "dpi": dpi
        }),
    );

    WND_TRACE_COUNT.store(0, std::sync::atomic::Ordering::Relaxed);
    let mut msg = MSG::default();
    trace_json(&opts.trace, "enter_msg_loop", serde_json::json!({}));
    loop {
        let r = unsafe { GetMessageW(&mut msg, None, 0, 0) };
        if r.0 == 0 {
            break;
        }
        if r.0 == -1 {
            break;
        }
        unsafe {
            // Use IsDialogMessageW strictly for Tab/Shift+Tab focus traversal (pure keyboard support)
            if msg.message == WM_KEYDOWN
                && msg.wParam.0 as u16 == VK_TAB.0
                && IsDialogMessageW(hwnd, &msg).as_bool()
            {
                continue;
            }
            let _ = TranslateMessage(&msg);
            DispatchMessageW(&msg);
        }
    }
    trace_json(
        &opts.trace,
        "process_exit",
        serde_json::json!({ "code": 0 }),
    );
    0
}

fn load_fonts_tmp(opts: &Opts) -> Result<fonts::WenKaiFontPack, String> {
    // Load DWrite locally to build font pack (shares shared factory process-wide)
    let dw: IDWriteFactory =
        unsafe { DWriteCreateFactory(DWRITE_FACTORY_TYPE_SHARED).map_err(|e| e.to_string())? };
    fonts::WenKaiFontPack::load(&dw, &opts.data_dir)
}

#[link(name = "kernel32")]
unsafe extern "system" {
    fn CreateWaitableTimerExW(
        lpTimerAttributes: *const std::ffi::c_void,
        lpTimerName: PCWSTR,
        dwFlags: u32,
        dwDesiredAccess: u32,
    ) -> *mut std::ffi::c_void;
    fn SetWaitableTimer(
        hTimer: *mut std::ffi::c_void,
        pDueTime: *const i64,
        lPeriod: i32,
        pfnCompletionRoutine: *const std::ffi::c_void,
        lpArgToCompletionRoutine: *const std::ffi::c_void,
        fResume: i32,
    ) -> i32;
    fn CancelWaitableTimer(hTimer: *mut std::ffi::c_void) -> i32;
    fn WaitForSingleObject(hHandle: *mut std::ffi::c_void, dwMilliseconds: u32) -> u32;
    fn CloseHandle(hObject: *mut std::ffi::c_void) -> i32;
}

#[link(name = "winmm")]
unsafe extern "system" {
    fn timeBeginPeriod(uPeriod: u32) -> u32;
    fn timeEndPeriod(uPeriod: u32) -> u32;
}

fn main() {
    unsafe {
        timeBeginPeriod(1);
    }
    std::panic::set_hook(Box::new(|info| {
        let msg = format!("{}", info);
        let path = TRACE_PATH_GLOBAL.lock().ok().and_then(|g| g.clone());
        if let Some(p) = path
            && let Ok(mut f) = OpenOptions::new().create(true).append(true).open(&p)
        {
            use std::io::Write;
            let _ = writeln!(
                f,
                "{{\"event\":\"panic\",\"msg\":{}}}",
                serde_json::to_string(&msg).unwrap_or_else(|_| "\"unknown\"".into())
            );
        }
    }));
    let args: Vec<String> = std::env::args().collect();
    // Memory baseline probes run before any heavy subsystems
    if let Some(pos) = args.iter().position(|a| a == "--mem-probe")
        && pos + 2 < args.len()
    {
        let mode = args[pos + 1].clone();
        let out = args[pos + 2].clone();
        let code = selftest::run_mem_probe(&mode, &out);
        std::process::exit(code);
    }
    let code = run_message_loop();
    let st_code = selftest::EXIT_CODE.load(std::sync::atomic::Ordering::SeqCst);
    unsafe {
        timeEndPeriod(1);
    }
    std::process::exit(if st_code != 0 { st_code } else { code });
}

impl App {
    /// Windows 端在线发现首版（M2.4 同构第一步）：显示 platform.jiuai.home 的编辑推荐/热门/最新等。
    pub fn draw_discovery_screen(&mut self, p: &mut Painter, w: f32, h: f32) {
        p.rect(0.0, 0.0, w, h, 0xFFFFFF, 1.0);
        p.text(
            "在线发现 · 就爱文学 / 栗子（Windows 首版）",
            &self.ui_fonts.title,
            24.0,
            18.0,
            w - 48.0,
            40.0,
            0x111411,
        );
        let raw = self.discovery_raw.clone().unwrap_or_default();
        if raw.is_empty() {
            p.text(
                "加载中…（按 D 重新加载）",
                &self.ui_fonts.body,
                24.0,
                70.0,
                w - 48.0,
                30.0,
                0x777777,
            );
            return;
        }
        let v: serde_json::Value = serde_json::from_str(&raw).unwrap_or(serde_json::Value::Null);
        let mut y = 64.0f32;
        // 小说轨：就爱文学五区
        p.text(
            "小说 · 就爱文学",
            &self.ui_fonts.section,
            24.0,
            y,
            w - 48.0,
            28.0,
            0xC84B2C,
        );
        y += 30.0;
        if let Some(n) = v.get("novel") {
            for (key, label) in [
                ("editor_picks", "编辑推荐"),
                ("hot_items", "热门小说"),
                ("latest_items", "最新小说"),
            ] {
                if let Some(arr) = n.get(key).and_then(|x| x.as_array()) {
                    p.text(
                        label,
                        &self.ui_fonts.section,
                        24.0,
                        y,
                        w - 48.0,
                        26.0,
                        0x111411,
                    );
                    y += 26.0;
                    for it in arr.iter().take(3) {
                        let title = it.get("title").and_then(|x| x.as_str()).unwrap_or("");
                        p.text(
                            title,
                            &self.ui_fonts.body,
                            44.0,
                            y,
                            w - 88.0,
                            22.0,
                            0x333333,
                        );
                        y += 22.0;
                        if y > h * 0.55 {
                            break;
                        }
                    }
                    y += 6.0;
                }
            }
        }
        // 漫画轨：栗子三大排行
        p.text(
            "漫画 · 栗子",
            &self.ui_fonts.section,
            24.0,
            y,
            w - 48.0,
            28.0,
            0xC84B2C,
        );
        y += 30.0;
        if let Some(c) = v
            .get("comic")
            .and_then(|x| x.get("sections"))
            .and_then(|x| x.as_array())
        {
            for sec in c.iter() {
                let st = sec.get("title").and_then(|x| x.as_str()).unwrap_or("");
                p.text(
                    st,
                    &self.ui_fonts.section,
                    24.0,
                    y,
                    w - 48.0,
                    26.0,
                    0x111411,
                );
                y += 26.0;
                if let Some(arr) = sec.get("items").and_then(|x| x.as_array()) {
                    for it in arr.iter().take(2) {
                        let title = it.get("title").and_then(|x| x.as_str()).unwrap_or("");
                        p.text(
                            title,
                            &self.ui_fonts.body,
                            44.0,
                            y,
                            w - 88.0,
                            22.0,
                            0x333333,
                        );
                        y += 22.0;
                        if y > h - 30.0 {
                            break;
                        }
                    }
                }
                y += 6.0;
                if y > h - 30.0 {
                    break;
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// V2 editorial discovery (Windows)
// ---------------------------------------------------------------------------

#[derive(Clone)]
struct DiscItem {
    title: String,
    badge: String,
    extra: String,
    updated: String,
    meta: String,
}

fn disc_items(v: Option<&serde_json::Value>, key: &str) -> Vec<DiscItem> {
    let Some(arr) = v.and_then(|x| x.get(key)).and_then(|x| x.as_array()) else {
        return Vec::new();
    };
    let mut out = Vec::new();
    for it in arr {
        let Some(o) = it.as_object() else { continue };
        let title = o
            .get("title")
            .or_else(|| o.get("name"))
            .and_then(|x| x.as_str())
            .unwrap_or("")
            .trim()
            .to_string();
        if title.is_empty() {
            continue;
        }
        let badge = o
            .get("badge")
            .and_then(|x| x.as_str())
            .unwrap_or("")
            .trim()
            .to_string();
        let extra = o
            .get("extra")
            .and_then(|x| x.as_str())
            .unwrap_or("")
            .trim()
            .to_string();
        let updated = o
            .get("updated_text")
            .and_then(|x| x.as_str())
            .unwrap_or("")
            .trim()
            .to_string();
        let meta = [badge.as_str(), extra.as_str(), updated.as_str()]
            .into_iter()
            .filter(|s| !s.is_empty())
            .collect::<Vec<_>>()
            .join(" · ");
        out.push(DiscItem {
            title,
            badge,
            extra,
            updated,
            meta,
        });
    }
    out
}

fn disc_strings(v: Option<&serde_json::Value>, key: &str) -> Vec<String> {
    let Some(arr) = v.and_then(|x| x.get(key)).and_then(|x| x.as_array()) else {
        return Vec::new();
    };
    arr.iter()
        .filter_map(|it| {
            it.as_str()
                .or_else(|| {
                    it.as_array()
                        .and_then(|p| p.first())
                        .and_then(|x| x.as_str())
                })
                .map(|s| s.trim().to_string())
        })
        .filter(|s| !s.is_empty())
        .collect()
}

fn disc_err(v: Option<&serde_json::Value>) -> Option<String> {
    let x = v?;
    if x.get("ok").and_then(|b| b.as_bool()) == Some(false) {
        let msg = x
            .get("error")
            .and_then(|e| e.get("message").or(Some(e)))
            .and_then(|m| m.as_str())
            .unwrap_or("来源返回错误");
        return Some(msg.chars().take(120).collect());
    }
    x.get("error")
        .and_then(|e| e.as_str())
        .map(|s| s.chars().take(120).collect())
}

fn disc_sections(v: Option<&serde_json::Value>) -> Vec<(String, Vec<DiscItem>)> {
    let Some(arr) = v.and_then(|x| x.get("sections")).and_then(|x| x.as_array()) else {
        return Vec::new();
    };
    let mut out = Vec::new();
    for sec in arr {
        let title = sec
            .get("title")
            .and_then(|x| x.as_str())
            .unwrap_or("")
            .trim()
            .to_string();
        let Some(items_arr) = sec.get("items").and_then(|x| x.as_array()) else {
            continue;
        };
        let mut items = Vec::new();
        for it in items_arr {
            let Some(o) = it.as_object() else { continue };
            let title = o
                .get("title")
                .and_then(|x| x.as_str())
                .unwrap_or("")
                .trim()
                .to_string();
            if title.is_empty() {
                continue;
            }
            let badge = o
                .get("badge")
                .and_then(|x| x.as_str())
                .unwrap_or("")
                .trim()
                .to_string();
            let extra = o
                .get("extra")
                .and_then(|x| x.as_str())
                .unwrap_or("")
                .trim()
                .to_string();
            let updated = o
                .get("updated_text")
                .and_then(|x| x.as_str())
                .unwrap_or("")
                .trim()
                .to_string();
            let meta = [badge.as_str(), extra.as_str(), updated.as_str()]
                .into_iter()
                .filter(|s| !s.is_empty())
                .collect::<Vec<_>>()
                .join(" · ");
            items.push(DiscItem {
                title,
                badge,
                extra,
                updated,
                meta,
            });
        }
        if !items.is_empty() {
            out.push((title, items));
        }
    }
    out
}

fn disc_status(raw: Option<&serde_json::Value>) -> String {
    let Some(raw) = raw else {
        return "正在读取就爱文学 / 栗子…".to_string();
    };
    let keys = ["novel", "novel_home", "comic", "comic_home"];
    let vals: Vec<&serde_json::Value> = keys.iter().filter_map(|k| raw.get(*k)).collect();
    let ok_any = vals
        .iter()
        .any(|v| v.get("ok").and_then(|b| b.as_bool()) != Some(false));
    let err_any = vals.iter().any(|v| {
        disc_err(Some(v)).is_some() || v.get("ok").and_then(|b| b.as_bool()) == Some(false)
    });
    let stale = vals
        .iter()
        .any(|v| v.get("stale").and_then(|b| b.as_bool()) == Some(true));
    if !ok_any && err_any {
        "来源暂不可用 · R 重试".to_string()
    } else if stale {
        "缓存快照 · R 刷新".to_string()
    } else if ok_any {
        "在线已更新 · R 刷新".to_string()
    } else {
        "等待数据 · R 刷新".to_string()
    }
}

fn disc_cover(
    ui: &library::UiFonts,
    p: &mut Painter,
    x: f32,
    y: f32,
    w: f32,
    h: f32,
    title: &str,
    idx: usize,
    glyph: bool,
) {
    let base = COVER_COLORS[idx % COVER_COLORS.len()];
    p.round_rect(x, y, w, h, 7.0, base, 1.0);
    // Editorial typographic cover (no remote image fetch in this pass).
    p.rect(
        x + w * 0.11,
        y + h * 0.12,
        w * 0.055,
        h * 0.72,
        0xF6F5F3,
        0.20,
    );
    p.rect(x + w * 0.68, y + h * 0.11, w * 0.17, 3.0, ACCENT, 0.95);
    p.rect(x + w * 0.68, y + h * 0.80, w * 0.17, 3.0, 0xF6F5F3, 0.55);
    if glyph {
        let g = title
            .trim_matches(|c| c == '《' || c == '》' || c == '「' || c == '」')
            .chars()
            .find(|c| !c.is_whitespace())
            .map(|c| c.to_string())
            .unwrap_or_else(|| "栈".into());
        p.text(&g, &ui.cover_glyph, x, y + h * 0.29, w, h * 0.42, 0xFCFAF5);
    }
}

fn disc_empty_panel(p: &mut Painter, ui: &library::UiFonts, w: f32, title: &str, detail: &str) {
    p.round_rect(24.0, 150.0, w - 48.0, 252.0, 14.0, SURFACE, 1.0);
    p.outline(24.0, 150.0, w - 48.0, 252.0, 14.0, HAIRLINE, 1.0);
    p.rect(24.0, 150.0, 3.0, 252.0, ACCENT, 1.0);
    p.text(title, &ui.hero, 52.0, 182.0, w - 112.0, 38.0, INK);
    p.text(detail, &ui.body, 52.0, 232.0, w - 112.0, 74.0, INK_SUB);
    p.text(
        "R 重试 · Esc 或右上角“返回书架”离开",
        &ui.small,
        52.0,
        350.0,
        w - 112.0,
        18.0,
        INK_SUB,
    );
}

fn disc_rank_row(
    ui: &library::UiFonts,
    p: &mut Painter,
    x: f32,
    y: f32,
    w: f32,
    item: &DiscItem,
    idx: usize,
) -> f32 {
    disc_cover(ui, p, x, y + 2.0, 48.0, 64.0, &item.title, idx, false);
    let rk = format!("{:02}", idx + 1);
    p.text(
        &rk,
        &ui.body,
        x + 58.0,
        y + 2.0,
        24.0,
        20.0,
        if idx < 3 { DEEP_VERMILION } else { INK_SUB },
    );
    p.text(
        &item.title,
        &ui.body,
        x + 84.0,
        y + 1.0,
        w - 84.0,
        22.0,
        INK,
    );
    let line1 = [item.badge.as_str(), item.extra.as_str()]
        .into_iter()
        .filter(|s| !s.is_empty())
        .collect::<Vec<_>>()
        .join(" · ");
    if !line1.is_empty() {
        p.text(
            &line1,
            &ui.small,
            x + 84.0,
            y + 23.0,
            w - 84.0,
            16.0,
            INK_SUB,
        );
    }
    if !item.updated.is_empty() {
        p.text(
            &item.updated,
            &ui.small,
            x + 84.0,
            y + 40.0,
            w - 84.0,
            16.0,
            INK_SUB,
        );
    }
    p.rect(x, y + 72.0, w, 1.0, HAIRLINE, 1.0);
    78.0
}

fn disc_novel_plain_row(
    ui: &library::UiFonts,
    p: &mut Painter,
    x: f32,
    y: f32,
    w: f32,
    item: &DiscItem,
    idx: usize,
) -> f32 {
    let rk = format!("{:02}", idx + 1);
    p.text(
        &rk,
        &ui.body,
        x,
        y + 2.0,
        24.0,
        20.0,
        if idx < 3 { DEEP_VERMILION } else { INK_SUB },
    );
    p.text(
        &item.title,
        &ui.body,
        x + 28.0,
        y + 1.0,
        w - 28.0,
        22.0,
        INK,
    );
    if !item.meta.is_empty() {
        p.text(
            &item.meta,
            &ui.small,
            x + 28.0,
            y + 23.0,
            w - 28.0,
            16.0,
            INK_SUB,
        );
    }
    p.rect(x, y + 46.0, w, 1.0, HAIRLINE, 1.0);
    52.0
}

impl App {
    pub fn draw_discovery_v2(&mut self, p: &mut Painter, w: f32, h: f32) {
        let raw_text = self.discovery_raw.clone();
        let raw: Option<serde_json::Value> = raw_text
            .as_deref()
            .and_then(|s| serde_json::from_str(s).ok());
        let ui = &self.ui_fonts;

        p.rect(0.0, 0.0, w, h, UI_BG, 1.0);
        p.brand_mark(20.0, 14.0, 34.0);
        p.text("栈View", &ui.brand, 64.0, 8.0, 120.0, 34.0, INK);
        p.text(
            "V2 · 编辑台 / EDITORIAL BENCH",
            &ui.brand_sub,
            64.0,
            41.0,
            320.0,
            16.0,
            INK_SUB,
        );
        p.text(
            "刷新 · R",
            &ui.body,
            w - 226.0,
            23.0,
            84.0,
            22.0,
            DEEP_VERMILION,
        );
        p.rect(20.0, 64.0, (w - 40.0).max(1.0), 1.0, HAIRLINE, 1.0);

        let rail0 = self.discovery_rail == 0;
        p.text(
            "01",
            &ui.small,
            24.0,
            92.0,
            24.0,
            16.0,
            if rail0 { DEEP_VERMILION } else { INK_SUB },
        );
        p.text(
            "小说",
            &ui.title,
            48.0,
            84.0,
            76.0,
            30.0,
            if rail0 { INK } else { INK_SUB },
        );
        if rail0 {
            p.rect(24.0, 120.0, 100.0, 2.0, ACCENT, 1.0);
        }
        p.text(
            "02",
            &ui.small,
            152.0,
            92.0,
            24.0,
            16.0,
            if !rail0 { DEEP_VERMILION } else { INK_SUB },
        );
        p.text(
            "漫画",
            &ui.title,
            176.0,
            84.0,
            76.0,
            30.0,
            if !rail0 { INK } else { INK_SUB },
        );
        if !rail0 {
            p.rect(152.0, 120.0, 100.0, 2.0, ACCENT, 1.0);
        }

        let status = disc_status(raw.as_ref());
        p.text(
            &status,
            &ui.small,
            (w - 566.0).max(324.0),
            94.0,
            318.0,
            18.0,
            INK_SUB,
        );
        p.text(
            "← → 切轨 · R 刷新",
            &ui.small,
            (w - 566.0).max(324.0),
            112.0,
            318.0,
            16.0,
            INK_SUB,
        );

        let Some(raw) = raw else {
            p.text(
                "正在读取在线发现…（就爱文学 / 栗子）",
                &ui.body,
                24.0,
                150.0,
                w - 48.0,
                24.0,
                INK_SUB,
            );
            return;
        };

        let novel = raw.get("novel");
        let novel_home = raw.get("novel_home");
        let comic = raw.get("comic");
        let comic_home = raw.get("comic_home");

        let margin = 24.0;
        let gap = 16.0;
        let col_w = ((w - margin * 2.0 - gap * 2.0) / 3.0).max(220.0);
        let top = 144.0;
        let bottom = (h - 24.0).max(top + 120.0);
        let x0 = margin;
        let x1 = x0 + col_w + gap;
        let x2 = x1 + col_w + gap;

        if rail0 {
            let err = disc_err(novel).or_else(|| disc_err(novel_home));
            let mut guess = disc_items(novel, "guess");
            if guess.is_empty() {
                guess = disc_items(novel_home, "editor_picks");
            }
            if guess.is_empty() {
                guess = disc_items(novel_home, "latest_items");
            }
            let mut hot = disc_items(novel, "hot_items");
            if hot.is_empty() {
                hot = disc_items(novel_home, "hot_items");
            }
            if hot.is_empty() {
                hot = disc_items(novel_home, "rank_items");
            }
            let mut serial = disc_items(novel, "serial_items");
            if serial.is_empty() {
                serial = disc_items(novel_home, "latest_items");
            }
            if guess.is_empty() && hot.is_empty() && serial.is_empty() {
                disc_empty_panel(
                    p,
                    ui,
                    w,
                    "小说发现暂不可用",
                    err.as_deref()
                        .unwrap_or("就爱文学频道与备选首页均无内容，请检查网络或按 R 重试。"),
                );
                return;
            }

            // Column 01 · 猜你喜欢（lead + index rows）
            p.text("01", &ui.small, x0, top + 4.0, 26.0, 16.0, DEEP_VERMILION);
            p.text(
                "猜你喜欢",
                &ui.section,
                x0 + 28.0,
                top,
                col_w - 28.0,
                28.0,
                INK,
            );
            p.rect(x0, top + 34.0, col_w, 1.0, HAIRLINE, 1.0);
            let mut y = top + 48.0;
            if let Some(lead) = guess.first() {
                let tw = (col_w * 0.36).clamp(104.0, 132.0);
                let th = tw * 4.0 / 3.0;
                disc_cover(ui, p, x0, y, tw, th, &lead.title, 0, true);
                let tx = x0 + tw + 14.0;
                let twidth = (col_w - tw - 14.0).max(60.0);
                p.text(&lead.title, &ui.title, tx, y + 2.0, twidth, 56.0, INK);
                if !lead.badge.is_empty() {
                    p.text(
                        &lead.badge,
                        &ui.small,
                        tx,
                        y + 64.0,
                        twidth,
                        16.0,
                        DEEP_VERMILION,
                    );
                }
                if !lead.extra.is_empty() {
                    p.text(&lead.extra, &ui.small, tx, y + 82.0, twidth, 16.0, INK_SUB);
                }
                if !lead.updated.is_empty() {
                    p.text(
                        &lead.updated,
                        &ui.small,
                        tx,
                        y + 100.0,
                        twidth,
                        16.0,
                        INK_SUB,
                    );
                }
                y += th + 16.0;
            }
            if y < bottom - 20.0 {
                p.rect(x0, y, col_w, 1.0, HAIRLINE, 1.0);
                y += 12.0;
            }
            for (i, it) in guess.iter().skip(1).enumerate() {
                if y + 50.0 > bottom {
                    break;
                }
                y += disc_novel_plain_row(ui, p, x0, y, col_w, it, i + 1);
            }

            // Column 02 · 热门分类
            p.text("02", &ui.small, x1, top + 4.0, 26.0, 16.0, DEEP_VERMILION);
            p.text(
                "热门分类",
                &ui.section,
                x1 + 28.0,
                top,
                col_w - 28.0,
                28.0,
                INK,
            );
            let tabs = disc_strings(novel, "hot_tabs");
            if tabs.is_empty() {
                p.rect(x1, top + 34.0, col_w, 1.0, HAIRLINE, 1.0);
            } else {
                p.text(
                    &tabs.join(" / "),
                    &ui.small,
                    x1 + 28.0,
                    top + 30.0,
                    col_w - 28.0,
                    16.0,
                    INK_SUB,
                );
                p.rect(x1, top + 50.0, col_w, 1.0, HAIRLINE, 1.0);
            }
            let mut y2 = if tabs.is_empty() {
                top + 48.0
            } else {
                top + 62.0
            };
            if hot.is_empty() {
                p.text("热门分类暂无内容", &ui.small, x1, y2, col_w, 18.0, INK_SUB);
            }
            for (i, it) in hot.iter().enumerate() {
                if y2 + 76.0 > bottom {
                    break;
                }
                y2 += disc_rank_row(ui, p, x1, y2, col_w, it, i);
            }

            // Column 03 · 火热连载
            p.text("03", &ui.small, x2, top + 4.0, 26.0, 16.0, DEEP_VERMILION);
            p.text(
                "火热连载",
                &ui.section,
                x2 + 28.0,
                top,
                col_w - 28.0,
                28.0,
                INK,
            );
            p.rect(x2, top + 34.0, col_w, 1.0, HAIRLINE, 1.0);
            let mut y3 = top + 48.0;
            if serial.is_empty() {
                p.text("连载列表暂无内容", &ui.small, x2, y3, col_w, 18.0, INK_SUB);
            }
            for (i, it) in serial.iter().enumerate() {
                if y3 + 76.0 > bottom {
                    break;
                }
                y3 += disc_rank_row(ui, p, x2, y3, col_w, it, i);
            }
        } else {
            let err = disc_err(comic).or_else(|| disc_err(comic_home));
            let sections = disc_sections(comic);
            if sections.is_empty() {
                disc_empty_panel(
                    p,
                    ui,
                    w,
                    "漫画发现暂不可用",
                    err.as_deref()
                        .unwrap_or("栗子排行暂无内容，请检查网络或按 R 重试。"),
                );
                return;
            }
            let tags = disc_strings(comic_home, "tab_tags");
            if !tags.is_empty() {
                p.text(
                    &format!("频道 · {}", tags.join(" / ")),
                    &ui.small,
                    margin,
                    top - 10.0,
                    w - margin * 2.0,
                    16.0,
                    INK_SUB,
                );
            }
            let ctop = if tags.is_empty() { top } else { top + 12.0 };
            for (si, (sec_title, items)) in sections.iter().take(3).enumerate() {
                let x = margin + si as f32 * (col_w + gap);
                p.text(
                    &format!("{:02}", si + 1),
                    &ui.small,
                    x,
                    ctop + 4.0,
                    26.0,
                    16.0,
                    DEEP_VERMILION,
                );
                p.text(
                    if sec_title.is_empty() {
                        "漫画排行"
                    } else {
                        sec_title.as_str()
                    },
                    &ui.section,
                    x + 28.0,
                    ctop,
                    col_w - 78.0,
                    28.0,
                    INK,
                );
                p.text(
                    &format!("TOP {:02}", items.len().min(99)),
                    &ui.small,
                    x + col_w - 48.0,
                    ctop + 6.0,
                    48.0,
                    16.0,
                    INK_SUB,
                );
                p.rect(x, ctop + 34.0, col_w, 1.0, HAIRLINE, 1.0);
                let mut y = ctop + 48.0;
                for (i, it) in items.iter().enumerate() {
                    if y + 76.0 > bottom {
                        break;
                    }
                    y += disc_rank_row(ui, p, x, y, col_w, it, i);
                }
            }
        }
    }
}
