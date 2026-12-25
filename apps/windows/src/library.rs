//! Shelf domain & UI (50/50 Text + Image equal weight) for Windows.

use stackview_core::domain::{BookRecord, ContentKind, Locator, ProgressRecord};
use std::collections::HashMap;
use windows::Win32::Graphics::DirectWrite::{
    DWRITE_FONT_WEIGHT_NORMAL, DWRITE_FONT_WEIGHT_SEMI_BOLD, IDWriteTextFormat,
};
use windows::core::PCWSTR;

use crate::bitmaps::BmpCache;
use crate::ui_draw::*;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ShelfFilter {
    All,
    Text,
    Image,
}

pub struct ShelfState {
    pub books: Vec<BookRecord>,
    pub progress: HashMap<String, ProgressRecord>,
    pub filter: ShelfFilter,
    pub query: String,
    pub scroll_y: f32,
    pub notice: Option<String>,
    pub notice_error: bool,
    pub importing: bool,
    pub selected_index: i32,
}

impl Default for ShelfState {
    fn default() -> Self {
        Self {
            books: Vec::new(),
            progress: HashMap::new(),
            filter: ShelfFilter::All,
            query: String::new(),
            scroll_y: 0.0,
            notice: None,
            notice_error: false,
            importing: false,
            selected_index: -1,
        }
    }
}

impl ShelfState {
    pub fn filtered_books(&self) -> Vec<&BookRecord> {
        let q = self.query.trim().to_lowercase();
        self.books
            .iter()
            .filter(|b| {
                let kind_ok = match self.filter {
                    ShelfFilter::All => true,
                    ShelfFilter::Text => b.kind == ContentKind::Text,
                    ShelfFilter::Image => b.kind == ContentKind::Image,
                };
                if !kind_ok {
                    return false;
                }
                if q.is_empty() {
                    return true;
                }
                b.title.to_lowercase().contains(&q)
                    || b.author
                        .as_deref()
                        .unwrap_or("")
                        .to_lowercase()
                        .contains(&q)
            })
            .collect()
    }

    pub fn counts(&self) -> (usize, usize, usize) {
        let t = self
            .books
            .iter()
            .filter(|b| b.kind == ContentKind::Text)
            .count();
        let i = self
            .books
            .iter()
            .filter(|b| b.kind == ContentKind::Image)
            .count();
        (self.books.len(), t, i)
    }

    pub fn continue_book(&self) -> Option<&BookRecord> {
        // books already sorted by last_read_at_ms desc from core.
        self.books.iter().find(|b| {
            self.filter == ShelfFilter::All
                || (self.filter == ShelfFilter::Text && b.kind == ContentKind::Text)
                || (self.filter == ShelfFilter::Image && b.kind == ContentKind::Image)
        })
    }
}

pub fn progress_caption(_kind: ContentKind, p: Option<&ProgressRecord>) -> String {
    match p {
        None => "尚未开始 · 从头读起".to_string(),
        Some(rec) => match rec.locator {
            Locator::CharOffset { .. } => format!("读至第 {} 章", rec.chapter_index + 1),
            Locator::PageOffset { page_index, .. } => format!(
                "读至第 {} 话 · 第 {} 页",
                rec.chapter_index + 1,
                page_index + 1
            ),
        },
    }
}

pub struct UiFonts {
    pub brand: IDWriteTextFormat,
    pub brand_sub: IDWriteTextFormat,
    pub section: IDWriteTextFormat,
    pub title: IDWriteTextFormat,
    pub body: IDWriteTextFormat,
    pub small: IDWriteTextFormat,
    pub button: IDWriteTextFormat,
    pub hero: IDWriteTextFormat,
    pub cover_glyph: IDWriteTextFormat,
}

impl UiFonts {
    pub fn new(
        dwrite: &windows::Win32::Graphics::DirectWrite::IDWriteFactory,
        wenkai_col: &windows::Win32::Graphics::DirectWrite::IDWriteFontCollection,
        wenkai_name: &str,
    ) -> windows::core::Result<Self> {
        let yahei = windows::core::w!("Microsoft YaHei UI");
        let wenkai_pc: Vec<u16> = wenkai_name
            .encode_utf16()
            .chain(std::iter::once(0))
            .collect();
        let wc = Some(wenkai_col);
        Ok(Self {
            brand: make_text_format(
                dwrite,
                yahei,
                None,
                25.0,
                DWRITE_FONT_WEIGHT_SEMI_BOLD,
                false,
                false,
            )?,
            brand_sub: make_text_format(
                dwrite,
                yahei,
                None,
                10.0,
                DWRITE_FONT_WEIGHT_NORMAL,
                false,
                false,
            )?,
            section: make_text_format(
                dwrite,
                yahei,
                None,
                18.0,
                DWRITE_FONT_WEIGHT_SEMI_BOLD,
                false,
                false,
            )?,
            title: make_text_format(
                dwrite,
                yahei,
                None,
                20.0,
                DWRITE_FONT_WEIGHT_SEMI_BOLD,
                false,
                false,
            )?,
            body: make_text_format(
                dwrite,
                yahei,
                None,
                13.0,
                DWRITE_FONT_WEIGHT_NORMAL,
                false,
                false,
            )?,
            small: make_text_format(
                dwrite,
                yahei,
                None,
                11.0,
                DWRITE_FONT_WEIGHT_NORMAL,
                false,
                false,
            )?,
            button: make_text_format(
                dwrite,
                yahei,
                None,
                12.0,
                DWRITE_FONT_WEIGHT_SEMI_BOLD,
                true,
                true,
            )?,
            hero: make_text_format(
                dwrite,
                yahei,
                None,
                24.0,
                DWRITE_FONT_WEIGHT_SEMI_BOLD,
                false,
                false,
            )?,
            cover_glyph: make_text_format(
                dwrite,
                PCWSTR(wenkai_pc.as_ptr()),
                wc,
                40.0,
                DWRITE_FONT_WEIGHT_NORMAL,
                true,
                true,
            )?,
        })
    }
}

#[derive(Debug, Clone, Copy)]
pub struct ShelfLayout {
    pub hero: Option<(f32, f32, f32, f32)>,
    pub origin_y: f32,
    pub cols: usize,
    pub gap: f32,
    pub card_w: f32,
    pub card_h: f32,
    pub row_step: f32,
    pub origin_x: f32,
    pub width_dip: f32,
    pub height_dip: f32,
}

pub fn shelf_layout(w: f32, h: f32, has_hero: bool, notice_present: bool) -> ShelfLayout {
    let margin = 28.0;
    let extra_notice = if notice_present { 38.0 } else { 0.0 };
    let hero = if has_hero {
        Some((
            margin,
            198.0 + extra_notice,
            (w - margin * 2.0).max(200.0),
            108.0,
        ))
    } else {
        None
    };
    let origin_y = hero
        .map(|(_, y, _, hh)| y + hh + 56.0)
        .unwrap_or(214.0 + extra_notice);
    let cols = if w >= 1000.0 { 3 } else { 2 };
    let gap = 20.0;
    let card_w = (w - margin * 2.0 - gap * (cols as f32 - 1.0)) / cols as f32;
    let card_h = card_w * 1.24 + 62.0;
    let row_step = card_h + 22.0;
    ShelfLayout {
        hero,
        origin_y,
        cols,
        gap,
        card_w,
        card_h,
        row_step,
        origin_x: margin,
        width_dip: w,
        height_dip: h,
    }
}

pub fn card_rect(l: &ShelfLayout, idx: usize) -> (f32, f32, f32, f32) {
    let col = idx % l.cols;
    let row = idx / l.cols;
    let x = l.origin_x + col as f32 * (l.card_w + l.gap);
    let y = l.origin_y + row as f32 * l.row_step;
    (x, y, l.card_w, l.card_h)
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ShelfHit {
    Continue,
    Card(usize),
}

pub fn hit_shelf_scrolled(
    x: f32,
    y: f32,
    l: &ShelfLayout,
    card_count: usize,
    scroll_y: f32,
) -> Option<ShelfHit> {
    if let Some((hx, hy, hw, hh)) = l.hero
        && x >= hx
        && x <= hx + hw
        && y >= hy
        && y <= hy + hh
    {
        return Some(ShelfHit::Continue);
    }
    for i in 0..card_count {
        let (cx, cy, cw, ch) = card_rect(l, i);
        let cy_s = cy - scroll_y;
        if y < l.origin_y - 44.0 {
            continue;
        }
        if x >= cx && x <= cx + cw && y >= cy_s && y <= cy_s + ch {
            return Some(ShelfHit::Card(i));
        }
    }
    None
}

#[allow(dead_code)]
pub fn hit_shelf(x: f32, y: f32, l: &ShelfLayout, card_count: usize) -> Option<ShelfHit> {
    hit_shelf_scrolled(x, y, l, card_count, 0.0)
}

pub fn draw_cover_placeholder(
    p: &mut Painter,
    ui: &UiFonts,
    book: &BookRecord,
    x: f32,
    y: f32,
    w: f32,
    h: f32,
) {
    let idx = book
        .title
        .chars()
        .next()
        .map(|c| (c as usize) % COVER_COLORS.len())
        .unwrap_or(0);
    p.round_rect(x, y, w, h, 12.0, COVER_COLORS[idx], 1.0);
    let glyph: String = book
        .title
        .trim_matches(|c| c == '《' || c == '》')
        .chars()
        .next()
        .map(|c| c.to_string())
        .unwrap_or_else(|| "栈".into());
    p.text(
        &glyph,
        &ui.cover_glyph,
        x,
        y + h * 0.24,
        w,
        h * 0.4,
        0xF7F3EA,
    );
    p.text(
        "STACKVIEW",
        &ui.small,
        x + 10.0,
        y + h - 30.0,
        (w - 20.0).max(20.0),
        20.0,
        0xEDE7DD,
    );
}

pub fn draw_shelf(
    p: &mut Painter,
    ui: &UiFonts,
    shelf: &ShelfState,
    l: &ShelfLayout,
    cache: &mut BmpCache,
    cover_keys: &HashMap<String, String>,
) {
    p.clear(UI_BG);
    p.brand_mark(28.0, 22.0, 46.0);
    p.text("栈View", &ui.brand, 86.0, 20.0, 200.0, 34.0, INK);
    p.text(
        "STACKVIEW · 漫画与小说 各 50%",
        &ui.brand_sub,
        87.0,
        56.0,
        320.0,
        20.0,
        INK_SUB,
    );
    let (_all_n, text_n, img_n) = shelf.counts();
    let badge = format!("小说 {} · 漫画 {}", text_n, img_n);
    p.text(
        &badge,
        &ui.small,
        l.width_dip - 170.0,
        40.0,
        150.0,
        24.0,
        DEEP_VERMILION,
    );

    if shelf.importing {
        p.round_rect(28.0, 154.0, l.width_dip - 56.0, 28.0, 10.0, 0xFFF1EA, 1.0);
        p.text(
            "正在后台导入（解析与写库在 Rust 工作线程，界面可继续操作）…",
            &ui.small,
            40.0,
            160.0,
            l.width_dip - 80.0,
            20.0,
            DEEP_VERMILION,
        );
    } else if let Some(notice) = &shelf.notice {
        p.round_rect(
            28.0,
            154.0,
            l.width_dip - 56.0,
            28.0,
            10.0,
            if shelf.notice_error {
                0xFBEDEA
            } else {
                0xECF3EE
            },
            1.0,
        );
        p.text(
            notice,
            &ui.small,
            40.0,
            160.0,
            l.width_dip - 80.0,
            20.0,
            if shelf.notice_error {
                0x9E341E
            } else {
                0x2F5A40
            },
        );
    }

    if shelf.books.is_empty() && !shelf.importing {
        p.brand_mark(l.width_dip * 0.5 - 32.0, l.height_dip * 0.36 - 90.0, 64.0);
        p.text(
            "你的栈还空着",
            &ui.section,
            l.width_dip * 0.5 - 120.0,
            l.height_dip * 0.36 + 2.0,
            240.0,
            30.0,
            INK,
        );
        p.text(
            "导入自己的 TXT 小说、CBZ 漫画包或图片文件夹，全部离线可读。",
            &ui.body,
            l.width_dip * 0.5 - 220.0,
            l.height_dip * 0.36 + 40.0,
            440.0,
            24.0,
            INK_SUB,
        );
        return;
    }

    let filtered = shelf.filtered_books();
    if let Some((hx, hy, hw, hh)) = l.hero
        && let Some(cb) = shelf.continue_book()
    {
        p.round_rect(hx, hy, hw, hh, 16.0, SURFACE, 1.0);
        p.outline(hx, hy, hw, hh, 16.0, HAIRLINE, 1.0);
        let cover_w = hh * 0.72;
        draw_cover_cached(
            p,
            ui,
            cb,
            cache,
            cover_keys,
            hx + 14.0,
            hy + 10.0,
            cover_w,
            hh - 20.0,
        );
        p.text(
            if cb.kind == ContentKind::Image {
                "继续读 · 漫画"
            } else {
                "继续读 · 小说"
            },
            &ui.small,
            hx + cover_w + 28.0,
            hy + 12.0,
            240.0,
            20.0,
            VERMILION,
        );
        p.text(
            &cb.title,
            &ui.hero,
            hx + cover_w + 28.0,
            hy + 34.0,
            (hw - cover_w - 180.0).max(100.0),
            32.0,
            INK,
        );
        p.text(
            &progress_caption(cb.kind, shelf.progress.get(&cb.id)),
            &ui.small,
            hx + cover_w + 28.0,
            hy + 72.0,
            320.0,
            20.0,
            INK_SUB,
        );
        // Native BS_OWNERDRAW "继续读" button is positioned over this slot by layout_controls.
    }

    let section_label = match shelf.filter {
        ShelfFilter::All => format!("在栈里 {}", filtered.len()),
        ShelfFilter::Text => format!("小说栈 {}", filtered.len()),
        ShelfFilter::Image => format!("漫画栈 {}", filtered.len()),
    };
    p.text(
        &section_label,
        &ui.section,
        l.origin_x,
        l.origin_y - 38.0,
        220.0,
        28.0,
        INK,
    );

    if filtered.is_empty() {
        p.text(
            "这一类栈里还没有书，点上方导入按钮添加。",
            &ui.body,
            l.origin_x,
            l.origin_y + 20.0,
            480.0,
            26.0,
            INK_SUB,
        );
        return;
    }

    p.clip_push(
        0.0,
        l.origin_y - 44.0,
        l.width_dip,
        (l.height_dip - (l.origin_y - 44.0)).max(40.0),
    );
    for (i, book) in filtered.iter().enumerate() {
        let (cx, cy0, cw, ch) = card_rect(l, i);
        let cy = cy0 - shelf.scroll_y;
        if cy + ch < l.origin_y - 44.0 || cy > l.height_dip {
            continue;
        }
        let cover_h = cw * 1.24;
        draw_cover_cached(p, ui, book, cache, cover_keys, cx, cy, cw, cover_h);
        let kind_label = if book.kind == ContentKind::Image {
            "漫画"
        } else {
            "小说"
        };
        p.round_rect(cx + 8.0, cy + 8.0, 40.0, 20.0, 6.0, 0x242624, 0.85);
        p.text(
            kind_label,
            &ui.small,
            cx + 13.0,
            cy + 10.0,
            36.0,
            17.0,
            0xFFFFFF,
        );
        p.text(&book.title, &ui.body, cx, cy + cover_h + 8.0, cw, 24.0, INK);
        p.text(
            &progress_caption(book.kind, shelf.progress.get(&book.id)),
            &ui.small,
            cx,
            cy + cover_h + 32.0,
            cw,
            20.0,
            INK_SUB,
        );
    }
    p.clip_pop();
}

fn draw_cover_cached(
    p: &mut Painter,
    ui: &UiFonts,
    book: &BookRecord,
    cache: &mut BmpCache,
    cover_keys: &HashMap<String, String>,
    x: f32,
    y: f32,
    w: f32,
    h: f32,
) {
    if let Some(key) = cover_keys.get(&book.id)
        && let Some(entry) = cache.get(key)
    {
        // Top-aligned cover crop
        let sz_w = entry.w as f32;
        let sz_h = entry.h as f32;
        let scale = (w / sz_w).max(h / sz_h);
        let dst_w = sz_w * scale;
        let dst = windows::Win32::Graphics::Direct2D::Common::D2D_RECT_F {
            left: x,
            top: y,
            right: x + dst_w,
            bottom: y + h,
        };
        // Use DrawBitmap with destination rect (D2D clips to render target; clip to cover card box)
        p.clip_push(x, y, w, h);
        p.round_rect(x, y, w, h, 10.0, SURFACE, 1.0);
        unsafe {
            p.rt.DrawBitmap(
                &entry.bmp,
                Some(&dst as *const windows::Win32::Graphics::Direct2D::Common::D2D_RECT_F),
                1.0,
                windows::Win32::Graphics::Direct2D::D2D1_BITMAP_INTERPOLATION_MODE_LINEAR,
                None,
            );
        }
        p.clip_pop();
        p.outline(x, y, w, h, 10.0, HAIRLINE, 1.0);
        return;
    }
    draw_cover_placeholder(p, ui, book, x, y, w, h);
}
