//! Direct2D / DirectWrite painting for the StackView Windows M1 prototype.
//!
//! Round 5 aligns the desktop prototype with the Android M1 reading surface:
//! a light paper canvas, white surfaces, M1 cover tiles carrying one large
//! glyph, a cover-based continue card, and a page-per-chapter immersive reader
//! with its own chrome.
//!
//! Palette: Windows now reads the M1 semantic palette from local constants so
//! this change stays inside apps/windows. The shared Rust tokens and Android
//! are being migrated separately. PAPER is intentionally a single placeholder
//! (#F7F7F7) while the final iReader-like paper value is still being decided;
//! change PAPER (and SURFACE if needed) below and the whole prototype follows.

use windows::core::PCWSTR;
use windows::Foundation::Numerics::Matrix3x2;
use windows::Win32::Graphics::Direct2D::Common::{D2D1_COLOR_F, D2D_RECT_F};
use windows::Win32::Graphics::Direct2D::{
    ID2D1Brush, ID2D1HwndRenderTarget, ID2D1SolidColorBrush, D2D1_DRAW_TEXT_OPTIONS_NONE,
    D2D1_ROUNDED_RECT,
};
use windows::Win32::Graphics::DirectWrite::{
    IDWriteFactory, IDWriteTextFormat, DWRITE_FONT_STRETCH_NORMAL, DWRITE_FONT_STYLE_NORMAL,
    DWRITE_FONT_WEIGHT, DWRITE_FONT_WEIGHT_MEDIUM, DWRITE_FONT_WEIGHT_NORMAL,
    DWRITE_FONT_WEIGHT_SEMI_BOLD, DWRITE_LINE_SPACING_METHOD_UNIFORM,
    DWRITE_MEASURING_MODE_NATURAL, DWRITE_PARAGRAPH_ALIGNMENT_CENTER,
    DWRITE_TEXT_ALIGNMENT_CENTER, DWRITE_WORD_WRAPPING_NO_WRAP, DWRITE_WORD_WRAPPING_WRAP,
};

// ---------------------------------------------------------------------------
// Local M1 semantic palette for the Windows prototype (round 5).
// Final paper texture/token is still under review; keep this the only swap point.
// ---------------------------------------------------------------------------
const PAPER: u32 = 0xF7F7F7; // placeholder pending final paper token (was #F4F0E7)
const SURFACE: u32 = 0xFFFFFF;
const TEXT_PRIMARY: u32 = 0x1F211D;
const TEXT_STRONG: u32 = 0x191C19;
const TEXT_SECONDARY: u32 = 0x555A52;
const TEXT_TERTIARY: u32 = 0x636860;
const BORDER_SUBTLE: u32 = 0xDED7C8;
const BG_SUNKEN: u32 = 0xECE6D8;
const BG_SELECTED: u32 = 0xF8E7DE;
const ACCENT_DEFAULT: u32 = 0xD95C36;
const ACCENT_TEXT: u32 = 0xAD4321;
const ACTION_PRIMARY_BG: u32 = 0xB54725;
const TEXT_ON_ACCENT: u32 = 0xFFFFFF;
const STATUS_SUCCESS_SOLID: u32 = 0x3D7A59;
const COVER_TEXT: u32 = 0xF2EEE4;

const TILE_GAP: f32 = 20.0;
const READER_CHROME_TOP: f32 = 60.0;
const READER_CHROME_BOTTOM: f32 = 198.0;

#[derive(Clone, Copy, PartialEq, Eq)]
pub enum Screen {
    Library,
    Reader,
}

#[derive(Clone, Copy, PartialEq, Eq)]
pub struct PrototypeState {
    pub screen: Screen,
    pub selected_book: usize,
    pub reader_chapter: usize,
    pub reader_chrome: bool,
    pub reader_toc: bool,
    pub reader_night: bool,
    pub reader_brightness: u8,
    pub reader_font: u8,
}

#[derive(Clone, Copy, PartialEq, Eq)]
pub enum LibraryHit {
    Continue,
    Book(usize),
}

#[derive(Clone, Copy, PartialEq, Eq)]
pub enum ReaderAction {
    Back,
    PrevPage,
    NextPage,
    ToggleChrome,
    ToggleToc,
    ToggleNight,
    CycleBrightness,
    CycleFont,
    Chapter(usize),
}

struct ChapterData {
    title: &'static str,
    paragraphs: &'static [&'static str],
}

struct BookData {
    title: &'static str,
    author: &'static str,
    glyph: &'static str,
    cover: u32,
    chapters: &'static [ChapterData],
}

// Original demo prose written for this repository (mirrors the Android demo).
static BOOKS: [BookData; 3] = [
    BookData {
        title: "灯下客",
        author: "沈砚",
        glyph: "灯",
        cover: 0xC95B36,
        chapters: &[
            ChapterData { title: "第一章 灯下", paragraphs: &[
                "雨是入夜以后才落下来的。先是几滴，敲在檐角的旧铁皮上，像有人在远处试着敲门。后来雨声密了，街口的灯便一盏接一盏地亮起来。",
                "陈砚把摊开的书合上一半，抬眼看门外。那个穿灰衣的人又站在灯下，怀里抱着一只旧木匣，像昨天、也像前天一样。",
                "“等人？”陈砚问。",
                "灰衣人没有回答，只把木匣往前递了递。木头被雨水泡得发暗，铜扣却擦得很亮。",
            ] },
            ChapterData { title: "第二章 旧信", paragraphs: &[
                "匣子里只有一封信，信封上没写收信人，只压着一枚褪色的邮戳。",
                "陈砚认得那个日子。三年前的今天，也是这样的雨夜。",
                "信纸很薄，展开时发出细小的声响。第一行写着：“若你读到这封信，请替我把灯留着。”",
                "他抬头时，灯下已经空了。雨还在下，檐角的水线亮得像一根细银。",
            ] },
            ChapterData { title: "第三章 归途", paragraphs: &[
                "后来的许多天，陈砚都把那盏灯点到天明。",
                "街坊笑他多事，他也不辩，只说夜里总得有人守着一处亮。",
                "入秋那天，邮差送来一张没有寄信人的明信片。背面只有四个字：灯还亮着。",
                "他把它夹进那本摊开的书里，翻到夹着书签的那一页，慢慢读了下去。",
            ] },
        ],
    },
    BookData {
        title: "北岸来信",
        author: "林栖",
        glyph: "北",
        cover: 0x3F6B5C,
        chapters: &[
            ChapterData { title: "第一章 潮声", paragraphs: &[
                "码头每天清晨五点二十分响起第一声汽笛。",
                "许知远在那一刻醒来，听潮水退过石阶，听缆绳一下一下碰着船帮。",
                "他在这里住了七年，从未等过一封信。直到那个系着蓝头巾的邮差把信递到他手里，说：“北岸来的。”",
                "信封有盐的味道。",
            ] },
            ChapterData { title: "第二章 来客", paragraphs: &[
                "信上只有一行地址，和一个名字。",
                "许知远按着地址找到那间临海的旧屋，门没有锁，窗台上放着一只盛满清水的玻璃瓶。",
                "屋主人正在修补一张渔网。她抬起头来，看了看他手里的信封，笑了：“你比信上写的，晚了三天。”",
                "这一天，北岸的潮水比往常退得更远。",
            ] },
        ],
    },
    BookData {
        title: "纸上星河",
        author: "苏合",
        glyph: "纸",
        cover: 0x455D79,
        chapters: &[
            ChapterData { title: "第一章 夜航", paragraphs: &[
                "天文台的灯总比别处熄得晚。",
                "苏澄值最后一个夜班，把观测记录一页页叠好，夹进装订夹。窗外没有云，星子密得像撒了一把盐。",
                "她想起老师说过，人真正看见一颗星，是在它离开之后很久。",
                "于是她在记录本的空页上写下：今日晴，宜读旧信。",
            ] },
            ChapterData { title: "第二章 微光", paragraphs: &[
                "凌晨两点，打印机吐出一张从未见过的图表。",
                "一串微弱的亮点排成弧线，像有人隔着很远的地方，用铅笔轻轻画下了一道记号。",
                "苏澄把台灯调暗，伏在桌上看了很久。",
                "窗外天将亮未亮，纸上那点微光，却像替谁把夜留住了。",
            ] },
        ],
    },
];

fn color(rgb: u32, alpha: f32) -> D2D1_COLOR_F {
    D2D1_COLOR_F {
        r: ((rgb >> 16) & 0xFF) as f32 / 255.0,
        g: ((rgb >> 8) & 0xFF) as f32 / 255.0,
        b: (rgb & 0xFF) as f32 / 255.0,
        a: alpha,
    }
}

const UI_FAMILIES: [PCWSTR; 3] = [
    windows::core::w!("Microsoft YaHei UI"),
    windows::core::w!("Microsoft YaHei"),
    windows::core::w!("Segoe UI"),
];
const READ_FAMILIES: [PCWSTR; 4] = [
    windows::core::w!("KaiTi"),
    windows::core::w!("STKaiti"),
    windows::core::w!("Microsoft YaHei UI"),
    windows::core::w!("Segoe UI"),
];

pub struct Fonts {
    brand: IDWriteTextFormat,
    brand_sub: IDWriteTextFormat,
    nav: IDWriteTextFormat,
    eyebrow: IDWriteTextFormat,
    hero: IDWriteTextFormat,
    subtitle: IDWriteTextFormat,
    card_title: IDWriteTextFormat,
    section: IDWriteTextFormat,
    tile_title: IDWriteTextFormat,
    small: IDWriteTextFormat,
    button: IDWriteTextFormat,
    footer: IDWriteTextFormat,
    reader_eyebrow: IDWriteTextFormat,
    reader_title: IDWriteTextFormat,
    reader_body: [IDWriteTextFormat; 3],
    reader_note: IDWriteTextFormat,
    reader_progress: IDWriteTextFormat,
    reader_sub: IDWriteTextFormat,
    reader_chrome_title: IDWriteTextFormat,
    reader_center: IDWriteTextFormat,
    reader_hint: IDWriteTextFormat,
    icon: IDWriteTextFormat,
    back_icon: IDWriteTextFormat,
    cover_glyph_small: IDWriteTextFormat,
    cover_glyph: IDWriteTextFormat,
    cover_glyph_big: IDWriteTextFormat,
    cover_glyph_hero: IDWriteTextFormat,
    cover_brand: IDWriteTextFormat,
}

impl Fonts {
    pub fn new(dwrite: &IDWriteFactory) -> windows::core::Result<Self> {
        let reader_body = [
            line_spaced(format_read(dwrite, 18.0, DWRITE_FONT_WEIGHT_NORMAL, true)?, 18.0, 1.95),
            line_spaced(format_read(dwrite, 20.0, DWRITE_FONT_WEIGHT_NORMAL, true)?, 20.0, 1.95),
            line_spaced(format_read(dwrite, 22.0, DWRITE_FONT_WEIGHT_NORMAL, true)?, 22.0, 1.95),
        ];
        Ok(Self {
            brand: format(dwrite, 23.0, DWRITE_FONT_WEIGHT_SEMI_BOLD, false)?,
            brand_sub: format(dwrite, 9.0, DWRITE_FONT_WEIGHT_NORMAL, false)?,
            nav: format(dwrite, 14.0, DWRITE_FONT_WEIGHT_NORMAL, false)?,
            eyebrow: format(dwrite, 10.0, DWRITE_FONT_WEIGHT_SEMI_BOLD, false)?,
            hero: format(dwrite, 30.0, DWRITE_FONT_WEIGHT_SEMI_BOLD, false)?,
            subtitle: format(dwrite, 14.0, DWRITE_FONT_WEIGHT_NORMAL, false)?,
            card_title: format(dwrite, 22.0, DWRITE_FONT_WEIGHT_SEMI_BOLD, false)?,
            section: format(dwrite, 16.0, DWRITE_FONT_WEIGHT_SEMI_BOLD, false)?,
            tile_title: format(dwrite, 14.0, DWRITE_FONT_WEIGHT_SEMI_BOLD, false)?,
            small: format(dwrite, 11.5, DWRITE_FONT_WEIGHT_NORMAL, false)?,
            button: format(dwrite, 13.0, DWRITE_FONT_WEIGHT_SEMI_BOLD, false)?,
            footer: format(dwrite, 11.0, DWRITE_FONT_WEIGHT_NORMAL, false)?,
            reader_eyebrow: format(dwrite, 11.5, DWRITE_FONT_WEIGHT_SEMI_BOLD, false)?,
            reader_title: format(dwrite, 30.0, DWRITE_FONT_WEIGHT_SEMI_BOLD, false)?,
            reader_body,
            reader_note: format(dwrite, 12.0, DWRITE_FONT_WEIGHT_NORMAL, false)?,
            reader_progress: center_horiz(format(dwrite, 10.5, DWRITE_FONT_WEIGHT_NORMAL, false)?),
            reader_sub: format(dwrite, 10.5, DWRITE_FONT_WEIGHT_NORMAL, false)?,
            reader_chrome_title: format(dwrite, 15.0, DWRITE_FONT_WEIGHT_SEMI_BOLD, false)?,
            reader_center: center_horiz(format(dwrite, 11.0, DWRITE_FONT_WEIGHT_NORMAL, false)?),
            reader_hint: format(dwrite, 10.0, DWRITE_FONT_WEIGHT_NORMAL, false)?,
            icon: center_both(format(dwrite, 22.0, DWRITE_FONT_WEIGHT_NORMAL, false)?),
            back_icon: center_both(format(dwrite, 30.0, DWRITE_FONT_WEIGHT_NORMAL, false)?),
            cover_glyph_small: center_both(format(dwrite, 32.0, DWRITE_FONT_WEIGHT_MEDIUM, false)?),
            cover_glyph: center_both(format(dwrite, 58.0, DWRITE_FONT_WEIGHT_MEDIUM, false)?),
            cover_glyph_big: center_both(format(dwrite, 74.0, DWRITE_FONT_WEIGHT_MEDIUM, false)?),
            cover_glyph_hero: center_both(format(dwrite, 132.0, DWRITE_FONT_WEIGHT_MEDIUM, false)?),
            cover_brand: format(dwrite, 7.5, DWRITE_FONT_WEIGHT_NORMAL, false)?,
        })
    }
}

fn format(
    dwrite: &IDWriteFactory,
    size: f32,
    weight: DWRITE_FONT_WEIGHT,
    wrap: bool,
) -> windows::core::Result<IDWriteTextFormat> {
    format_families(dwrite, &UI_FAMILIES, size, weight, wrap)
}

fn format_read(
    dwrite: &IDWriteFactory,
    size: f32,
    weight: DWRITE_FONT_WEIGHT,
    wrap: bool,
) -> windows::core::Result<IDWriteTextFormat> {
    format_families(dwrite, &READ_FAMILIES, size, weight, wrap)
}

fn format_families(
    dwrite: &IDWriteFactory,
    families: &[PCWSTR],
    size: f32,
    weight: DWRITE_FONT_WEIGHT,
    wrap: bool,
) -> windows::core::Result<IDWriteTextFormat> {
    let mut last_error = None;
    for family in families {
        match unsafe {
            dwrite.CreateTextFormat(
                *family,
                None,
                weight,
                DWRITE_FONT_STYLE_NORMAL,
                DWRITE_FONT_STRETCH_NORMAL,
                size,
                windows::core::w!("zh-CN"),
            )
        } {
            Ok(format) => {
                let wrapping = if wrap {
                    DWRITE_WORD_WRAPPING_WRAP
                } else {
                    DWRITE_WORD_WRAPPING_NO_WRAP
                };
                unsafe {
                    let _ = format.SetWordWrapping(wrapping);
                }
                return Ok(format);
            }
            Err(error) => last_error = Some(error),
        }
    }
    Err(last_error.expect("at least one font family was tried"))
}

fn center_horiz(format: IDWriteTextFormat) -> IDWriteTextFormat {
    unsafe {
        let _ = format.SetTextAlignment(DWRITE_TEXT_ALIGNMENT_CENTER);
    }
    format
}

fn center_both(format: IDWriteTextFormat) -> IDWriteTextFormat {
    unsafe {
        let _ = format.SetTextAlignment(DWRITE_TEXT_ALIGNMENT_CENTER);
        let _ = format.SetParagraphAlignment(DWRITE_PARAGRAPH_ALIGNMENT_CENTER);
    }
    format
}

fn line_spaced(format: IDWriteTextFormat, size: f32, factor: f32) -> IDWriteTextFormat {
    let line = size * factor;
    unsafe {
        let _ = format.SetLineSpacing(DWRITE_LINE_SPACING_METHOD_UNIFORM, line, line * 0.8);
    }
    format
}

struct Canvas<'a> {
    rt: &'a ID2D1HwndRenderTarget,
    fonts: &'a Fonts,
    brush: ID2D1SolidColorBrush,
}

impl<'a> Canvas<'a> {
    fn new(rt: &'a ID2D1HwndRenderTarget, fonts: &'a Fonts) -> windows::core::Result<Self> {
        let brush = unsafe {
            rt.CreateSolidColorBrush(
                &D2D1_COLOR_F { r: 0.0, g: 0.0, b: 0.0, a: 1.0 },
                None,
            )?
        };
        Ok(Self { rt, fonts, brush })
    }

    fn fill_alpha(&mut self, x: f32, y: f32, w: f32, h: f32, radius: f32, rgb: u32, alpha: f32) {
        let rect = D2D1_ROUNDED_RECT {
            rect: D2D_RECT_F { left: x, top: y, right: x + w, bottom: y + h },
            radiusX: radius,
            radiusY: radius,
        };
        let color = color(rgb, alpha);
        unsafe {
            self.brush.SetColor(&color);
            let brush: &ID2D1Brush = &self.brush;
            self.rt.FillRoundedRectangle(&rect, brush);
        }
    }

    fn fill(&mut self, x: f32, y: f32, w: f32, h: f32, radius: f32, rgb: u32) {
        self.fill_alpha(x, y, w, h, radius, rgb, 1.0);
    }

    fn outline(&mut self, x: f32, y: f32, w: f32, h: f32, radius: f32, rgb: u32, width: f32) {
        let rect = D2D1_ROUNDED_RECT {
            rect: D2D_RECT_F { left: x, top: y, right: x + w, bottom: y + h },
            radiusX: radius,
            radiusY: radius,
        };
        let color = color(rgb, 1.0);
        unsafe {
            self.brush.SetColor(&color);
            let brush: &ID2D1Brush = &self.brush;
            self.rt.DrawRoundedRectangle(&rect, brush, width, None);
        }
    }

    #[allow(clippy::too_many_arguments)]
    fn text_alpha(
        &mut self,
        text: &str,
        font: &IDWriteTextFormat,
        x: f32,
        y: f32,
        w: f32,
        h: f32,
        rgb: u32,
        alpha: f32,
    ) {
        let utf16: Vec<u16> = text.encode_utf16().collect();
        let rect = D2D_RECT_F { left: x, top: y, right: x + w, bottom: y + h };
        let color = color(rgb, alpha);
        unsafe {
            self.brush.SetColor(&color);
            let brush: &ID2D1Brush = &self.brush;
            self.rt.DrawText(
                &utf16,
                font,
                &rect,
                brush,
                D2D1_DRAW_TEXT_OPTIONS_NONE,
                DWRITE_MEASURING_MODE_NATURAL,
            );
        }
    }

    #[allow(clippy::too_many_arguments)]
    fn text(
        &mut self,
        text: &str,
        font: &IDWriteTextFormat,
        x: f32,
        y: f32,
        w: f32,
        h: f32,
        rgb: u32,
    ) {
        self.text_alpha(text, font, x, y, w, h, rgb, 1.0);
    }

    fn dot(&mut self, cx: f32, cy: f32, radius: f32, rgb: u32) {
        self.fill(cx - radius, cy - radius, radius * 2.0, radius * 2.0, radius, rgb);
    }
}

// ---------------------------------------------------------------------------
// Painting entry point
// ---------------------------------------------------------------------------

pub fn draw(
    rt: &ID2D1HwndRenderTarget,
    fonts: &Fonts,
    state: &PrototypeState,
    width_dip: f32,
    height_dip: f32,
) -> windows::core::Result<()> {
    unsafe { rt.BeginDraw() };
    let result = match state.screen {
        Screen::Library => draw_library(rt, fonts, width_dip, height_dip),
        Screen::Reader => draw_reader(rt, fonts, state, width_dip, height_dip),
    };
    let end = unsafe { rt.EndDraw(None, None) };
    result?;
    end
}

// ---------------------------------------------------------------------------
// Library
// ---------------------------------------------------------------------------

#[derive(Clone, Copy)]
struct LibraryMetrics {
    rail_w: f32,
    main_x: f32,
    main_w: f32,
    continue_rect: (f32, f32, f32, f32),
    section_y: f32,
    cards_y: f32,
    slot_w: f32,
    cover_w: f32,
    cover_h: f32,
    footer_y: f32,
}

fn library_metrics(w: f32, h: f32) -> LibraryMetrics {
    let rail_w = if w < 1040.0 { 212.0 } else { 232.0 };
    let margin = if w < 1120.0 { 28.0 } else { 36.0 };
    let main_x = rail_w + margin;
    let main_w = (w - main_x - margin).max(320.0);
    let continue_y = 160.0;
    let continue_h = 160.0;
    let section_y = continue_y + continue_h + 26.0;
    let cards_y = section_y + 34.0;
    let footer_y = (h - 34.0).max(cards_y + 100.0);
    let slot_w = (main_w - TILE_GAP * 2.0) / 3.0;
    let block_text = 46.0;
    let avail_h = (footer_y - cards_y - block_text - 6.0).max(90.0);
    let cover_h = avail_h.min(320.0);
    let cover_w = (cover_h * 0.76).min(slot_w).min(232.0);
    let cover_h = cover_w / 0.76;
    LibraryMetrics {
        rail_w,
        main_x,
        main_w,
        continue_rect: (main_x, continue_y, main_w, continue_h),
        section_y,
        cards_y,
        slot_w,
        cover_w,
        cover_h,
        footer_y,
    }
}

fn tile_cover_x(m: &LibraryMetrics, index: usize) -> f32 {
    let slot_x = m.main_x + index as f32 * (m.slot_w + TILE_GAP);
    slot_x + (m.slot_w - m.cover_w) / 2.0
}

fn draw_library(rt: &ID2D1HwndRenderTarget, fonts: &Fonts, w: f32, h: f32) -> windows::core::Result<()> {
    let mut c = Canvas::new(rt, fonts)?;
    let canvas_bg = color(PAPER, 1.0);
    unsafe { rt.Clear(Some(&canvas_bg)) };
    let m = library_metrics(w, h);
    draw_rail(&mut c, &m, h);

    c.text("PERSONAL LIBRARY · 本地书架", &fonts.eyebrow, m.main_x, 38.0, m.main_w - 180.0, 18.0, ACCENT_TEXT);
    c.text("我的书架", &fonts.hero, m.main_x, 56.0, 400.0, 44.0, TEXT_STRONG);
    c.text("把想看的故事，收进自己的栈。", &fonts.subtitle, m.main_x + 1.0, 103.0, 520.0, 24.0, TEXT_SECONDARY);

    let pill_w = 146.0;
    let pill_x = m.main_x + m.main_w - pill_w;
    c.fill(pill_x, 56.0, pill_w, 30.0, 15.0, BG_SUNKEN);
    c.dot(pill_x + 15.0, 71.0, 3.0, STATUS_SUCCESS_SOLID);
    c.text("小说原型 · 演示", &fonts.footer, pill_x + 25.0, 61.0, pill_w - 30.0, 20.0, TEXT_PRIMARY);
    c.fill(m.main_x, 138.0, m.main_w, 1.0, 0.5, BORDER_SUBTLE);

    // Continue card: cover tile + chapter line + progress + primary action.
    let (cx, cy, cw, ch) = m.continue_rect;
    c.fill(cx, cy, cw, ch, 20.0, SURFACE);
    c.outline(cx, cy, cw, ch, 20.0, BORDER_SUBTLE, 1.0);
    c.text_alpha("灯", &fonts.cover_glyph_hero, cx + cw - 236.0, cy, 200.0, ch, ACCENT_DEFAULT, 0.09);
    c.text("继续读", &fonts.eyebrow, cx + 20.0, cy + 15.0, 220.0, 16.0, ACCENT_TEXT);
    let cvw = 84.0;
    let cvh = 112.0;
    let cvx = cx + 20.0;
    let cvy = cy + 36.0;
    draw_cover(&mut c, cvx, cvy, cvw, cvh, 12.0, BOOKS[0].cover, BOOKS[0].glyph);
    let tx = cvx + cvw + 18.0;
    c.text(BOOKS[0].title, &fonts.card_title, tx, cy + 31.0, 320.0, 30.0, TEXT_STRONG);
    c.text("沈砚 · 第二章 旧信", &fonts.small, tx, cy + 64.0, 380.0, 20.0, TEXT_SECONDARY);
    c.text("第 2 / 3 章 · 全书 46%", &fonts.small, tx, cy + 84.0, 380.0, 20.0, TEXT_SECONDARY);
    let bar_y = cy + 109.0;
    let bar_w = (cw - (tx - cx) - 300.0).clamp(180.0, 420.0);
    c.fill(tx, bar_y, bar_w, 4.0, 2.0, BG_SUNKEN);
    c.fill(tx, bar_y, (bar_w * 0.46).max(8.0), 4.0, 2.0, ACCENT_DEFAULT);
    let btn_y = cy + 122.0;
    c.fill(tx, btn_y, 124.0, 30.0, 15.0, ACTION_PRIMARY_BG);
    c.text("继续读  →", &fonts.button, tx + 15.0, btn_y + 4.0, 110.0, 22.0, TEXT_ON_ACCENT);

    // Section heading.
    c.text("在栈里", &fonts.section, m.main_x, m.section_y, 110.0, 24.0, TEXT_STRONG);
    c.text("3 本", &fonts.small, m.main_x + 52.0, m.section_y + 4.0, 70.0, 18.0, TEXT_TERTIARY);
    c.text("原创演示样章 · 本地", &fonts.footer, m.main_x + m.main_w - 128.0, m.section_y + 5.0, 140.0, 18.0, TEXT_TERTIARY);

    // Three cover tiles, single large glyph, title and progress beneath.
    let metas = ["第二章 旧信 · 46%", "第一章 潮声 · 0%", "第一章 夜航 · 0%"];
    for index in 0..BOOKS.len() {
        let cover_x = tile_cover_x(&m, index);
        let y = m.cards_y;
        draw_cover(&mut c, cover_x, y, m.cover_w, m.cover_h, 14.0, BOOKS[index].cover, BOOKS[index].glyph);
        c.text(BOOKS[index].title, &fonts.tile_title, cover_x, y + m.cover_h + 8.0, m.cover_w + 24.0, 20.0, TEXT_PRIMARY);
        c.text(metas[index], &fonts.footer, cover_x, y + m.cover_h + 27.0, m.cover_w + 24.0, 18.0, TEXT_SECONDARY);
    }

    c.fill(m.main_x, m.footer_y, m.main_w, 1.0, 0.5, BORDER_SUBTLE);
    c.text(
        "演示样章为原创文字 · 本地优先 · 无账号也能开始",
        &fonts.footer,
        m.main_x,
        m.footer_y + 8.0,
        m.main_w * 0.62,
        18.0,
        TEXT_SECONDARY,
    );
    c.text(
        "StackView / Windows prototype · 2026.12",
        &fonts.footer,
        m.main_x + m.main_w - 250.0,
        m.footer_y + 8.0,
        250.0,
        18.0,
        TEXT_TERTIARY,
    );
    Ok(())
}

fn draw_cover(c: &mut Canvas<'_>, x: f32, y: f32, w: f32, h: f32, radius: f32, rgb: u32, glyph: &str) {
    c.fill(x, y, w, h, radius, rgb);
    let pad = (w * 0.07).clamp(8.0, 12.0);
    let dot_r = (w * 0.045).clamp(5.0, 11.0);
    c.fill_alpha(x + w - pad - dot_r * 2.0, y + pad, dot_r * 2.0, dot_r * 2.0, dot_r, 0xFFFFFF, 0.22);
    let glyph_font = if w >= 190.0 {
        &c.fonts.cover_glyph_big
    } else if w >= 120.0 {
        &c.fonts.cover_glyph
    } else {
        &c.fonts.cover_glyph_small
    };
    c.text(glyph, glyph_font, x, y, w, h, COVER_TEXT);
    c.text_alpha("STACKVIEW", &c.fonts.cover_brand, x + pad, y + h - pad - 13.0, w - pad * 2.0, 16.0, COVER_TEXT, 0.62);
}

fn draw_rail(c: &mut Canvas<'_>, m: &LibraryMetrics, h: f32) {
    let rail_w = m.rail_w;
    c.fill(0.0, 0.0, rail_w, h, 0.0, PAPER);
    c.fill(rail_w - 1.0, 0.0, 1.0, h, 0.0, BORDER_SUBTLE);
    draw_brand_mark(c, 24.0, 26.0, 40.0, false);
    c.text("栈View", &c.fonts.brand, 72.0, 27.0, 150.0, 32.0, TEXT_STRONG);
    c.text("STACKVIEW · 长篇小说阅读器", &c.fonts.brand_sub, 73.0, 61.0, 160.0, 14.0, TEXT_TERTIARY);

    c.text("本地导航", &c.fonts.eyebrow, 28.0, 130.0, 120.0, 16.0, TEXT_TERTIARY);
    let items = ["书架", "书源", "设置"];
    for (index, label) in items.iter().enumerate() {
        let y = 154.0 + index as f32 * 46.0;
        if index == 0 {
            c.fill(16.0, y, rail_w - 32.0, 38.0, 12.0, BG_SELECTED);
            c.fill(26.0, y + 10.0, 3.0, 18.0, 1.5, ACCENT_DEFAULT);
            c.text(label, &c.fonts.nav, 40.0, y + 6.0, 140.0, 26.0, TEXT_STRONG);
        } else {
            c.text(label, &c.fonts.nav, 40.0, y + 6.0, 140.0, 26.0, TEXT_SECONDARY);
        }
    }

    c.fill(28.0, h - 112.0, rail_w - 56.0, 1.0, 0.5, BORDER_SUBTLE);
    c.dot(33.0, h - 84.0, 3.0, STATUS_SUCCESS_SOLID);
    c.text("本地书架 · 离线可读", &c.fonts.footer, 44.0, h - 93.0, rail_w - 56.0, 18.0, TEXT_PRIMARY);
    c.text("无账号也能开始 · 原创演示样章", &c.fonts.footer, 28.0, h - 68.0, rail_w - 40.0, 18.0, TEXT_SECONDARY);
    c.text("小说原型 · Windows", &c.fonts.footer, 28.0, h - 48.0, rail_w - 40.0, 18.0, TEXT_TERTIARY);
}

fn rotation_about(cx: f32, cy: f32, degrees: f32) -> Matrix3x2 {
    let (sin, cos) = degrees.to_radians().sin_cos();
    Matrix3x2 {
        m11: cos, m12: sin, m21: -sin, m22: cos,
        m31: cx - cx * cos + cy * sin,
        m32: cy - cx * sin - cy * cos,
    }
}

fn fill_rotated_square(c: &mut Canvas<'_>, x: f32, y: f32, w: f32, h: f32, radius: f32, rgb: u32, cx: f32, cy: f32, degrees: f32) {
    let matrix = rotation_about(cx, cy, degrees);
    unsafe { c.rt.SetTransform(&matrix) };
    c.fill(x, y, w, h, radius, rgb);
    unsafe { c.rt.SetTransform(&Matrix3x2::identity()) };
}

/// Selected platform mark — 01 DEFLECT — on the shared 256-unit grid.
/// `on_dark` switches to the paper seat used on dark surfaces; on the light
/// rail we pass false so the mark keeps its ink seat, cream slot, vermilion
/// diamond and amber echo.
fn draw_brand_mark(c: &mut Canvas<'_>, x: f32, y: f32, size: f32, on_dark: bool) {
    let s = size / 256.0;
    let seat = if on_dark { 0xFBF8F2 } else { 0x191C19 };
    let slot = if on_dark { 0x2B2E29 } else { 0xE7DFD0 };
    c.fill(x + 38.0 * s, y + 32.0 * s, 112.0 * s, 112.0 * s, 26.0 * s, seat);
    c.fill(x + 134.0 * s, y + 106.0 * s, 84.0 * s, 84.0 * s, 24.0 * s, slot);
    fill_rotated_square(c, x + 156.0 * s, y + 142.0 * s, 80.0 * s, 80.0 * s, 18.0 * s, 0xEBA24E, x + 196.0 * s, y + 182.0 * s, 45.0);
    fill_rotated_square(c, x + 142.0 * s, y + 128.0 * s, 84.0 * s, 84.0 * s, 20.0 * s, 0xD95C36, x + 184.0 * s, y + 170.0 * s, 45.0);
}

pub fn hit_library(x: f32, y: f32, w: f32, h: f32) -> Option<LibraryHit> {
    let m = library_metrics(w, h);
    let (cx, cy, cw, ch) = m.continue_rect;
    if x >= cx && x <= cx + cw && y >= cy && y <= cy + ch {
        return Some(LibraryHit::Continue);
    }
    for index in 0..BOOKS.len() {
        let cover_x = tile_cover_x(&m, index);
        if x >= cover_x
            && x <= cover_x + m.cover_w
            && y >= m.cards_y
            && y <= m.cards_y + m.cover_h + 46.0
        {
            return Some(LibraryHit::Book(index));
        }
    }
    None
}

// ---------------------------------------------------------------------------
// Reader
// ---------------------------------------------------------------------------

#[derive(Clone, Copy)]
struct Tone {
    bg: u32,
    fg: u32,
    secondary: u32,
    tertiary: u32,
    line: u32,
    accent: u32,
    accent_text: u32,
    selected: u32,
}

const TONE_LIGHT: Tone = Tone {
    bg: PAPER,
    fg: TEXT_PRIMARY,
    secondary: TEXT_SECONDARY,
    tertiary: TEXT_TERTIARY,
    line: BORDER_SUBTLE,
    accent: ACCENT_DEFAULT,
    accent_text: ACCENT_TEXT,
    selected: BG_SELECTED,
};

// Android "纯黑" tone (night mode).
const TONE_NIGHT: Tone = Tone {
    bg: 0x000000,
    fg: 0xDAD7CE,
    secondary: 0xA9A79E,
    tertiary: 0x8E8C84,
    line: 0x2A2A27,
    accent: 0xE8734E,
    accent_text: 0xF08763,
    selected: 0x2A1C16,
};

fn book_for(state: &PrototypeState) -> &'static BookData {
    &BOOKS[state.selected_book.min(BOOKS.len() - 1)]
}

fn reader_font_px(state: &PrototypeState) -> f32 {
    [18.0f32, 20.0, 22.0][state.reader_font as usize % 3]
}

fn reader_page_count(state: &PrototypeState) -> usize {
    book_for(state).chapters.len()
}

fn reader_chapter_index(state: &PrototypeState) -> usize {
    state.reader_chapter.min(reader_page_count(state).saturating_sub(1))
}

fn draw_reader(rt: &ID2D1HwndRenderTarget, fonts: &Fonts, state: &PrototypeState, w: f32, h: f32) -> windows::core::Result<()> {
    let mut c = Canvas::new(rt, fonts)?;
    let book = book_for(state);
    let total = book.chapters.len();
    let chapter_index = reader_chapter_index(state);
    let chapter = &book.chapters[chapter_index];
    let tone = if state.reader_night { TONE_NIGHT } else { TONE_LIGHT };
    let bg = color(tone.bg, 1.0);
    unsafe { rt.Clear(Some(&bg)) };

    // Page content: one chapter per page, centered reading column.
    let content_w = (w - if w > 900.0 { 300.0 } else { 120.0 }).clamp(260.0, 680.0);
    let x = (w - content_w) / 2.0;
    let mut y = 82.0;
    c.text(&format!("第 {} / {} 章", chapter_index + 1, total), &fonts.reader_eyebrow, x, y, 240.0, 18.0, tone.accent_text);
    y += 18.0;
    c.text(chapter.title, &fonts.reader_title, x, y, content_w, 46.0, tone.fg);
    y += 56.0;
    let size = reader_font_px(state);
    let line = size * 1.95;
    let body_font = &fonts.reader_body[state.reader_font as usize % 3];
    let chars_per_line = ((content_w / size).floor() as usize).saturating_sub(2).max(8);
    for paragraph in chapter.paragraphs.iter() {
        let text = format!("　　{paragraph}");
        let chars = text.chars().count();
        let lines = chars.div_ceil(chars_per_line).max(1);
        let block_h = lines as f32 * line;
        c.text(&text, body_font, x, y, content_w, block_h + line, tone.fg);
        y += block_h + size * 0.55;
    }
    y += 6.0;
    let end_note = if chapter_index + 1 < total {
        "本章完 · 再翻一页读下一章"
    } else {
        "全书完 · 感谢阅读"
    };
    c.text(end_note, &fonts.reader_note, x, y + 6.0, content_w, 20.0, tone.tertiary);

    // Brightness dim applies to the page, like Android's overlay below chrome.
    let dim = match state.reader_brightness { 1 => 0.15, 2 => 0.30, _ => 0.0 };
    if dim > 0.0 {
        c.fill_alpha(0.0, 0.0, w, h, 0.0, 0x000000, dim);
    }

    if !state.reader_chrome {
        let pct = ((chapter_index + 1) as f32 / total as f32 * 100.0).round() as i32;
        c.text(&format!("全书 {pct}%"), &fonts.reader_progress, 0.0, h - 30.0, w, 16.0, tone.tertiary);
        c.text_alpha("← → 翻页 · 点按中间呼出菜单 · Esc 返回", &fonts.reader_hint, w - 306.0, h - 30.0, 290.0, 16.0, tone.tertiary, 0.85);
    } else {
        draw_reader_chrome(&mut c, state, book, chapter_index, tone, w, h);
    }
    Ok(())
}

fn draw_reader_chrome(
    c: &mut Canvas<'_>,
    state: &PrototypeState,
    book: &BookData,
    chapter_index: usize,
    tone: Tone,
    w: f32,
    h: f32,
) {
    let total = book.chapters.len();
    let top = h - READER_CHROME_BOTTOM;

    // Top bar.
    c.fill(0.0, 0.0, w, READER_CHROME_TOP, 0.0, tone.bg);
    c.fill(0.0, READER_CHROME_TOP, w, 1.0, 0.5, tone.line);
    c.text("‹", &c.fonts.back_icon, 16.0, 8.0, 44.0, 44.0, tone.fg);
    c.text(book.title, &c.fonts.reader_chrome_title, 72.0, 11.0, w - 150.0, 22.0, tone.fg);
    let tone_name = if state.reader_night { "纯黑" } else { "纸白" };
    c.text(
        &format!("{} · {} · {} 号", book.author, tone_name, reader_font_px(state) as i32),
        &c.fonts.reader_sub,
        72.0,
        33.0,
        w - 150.0,
        16.0,
        tone.secondary,
    );

    // Bottom bar background.
    c.fill(0.0, top, w, READER_CHROME_BOTTOM, 0.0, tone.bg);
    c.fill(0.0, top, w, 1.0, 0.5, tone.line);
    let panel_y = top + 12.0;

    if state.reader_toc {
        let toc_w = 520.0f32.min(w - 60.0);
        let tx = w / 2.0 - toc_w / 2.0;
        c.text(&format!("目录 · 共 {total} 章"), &c.fonts.reader_center, w / 2.0 - 220.0, panel_y, 440.0, 16.0, tone.secondary);
        let y0 = top + 36.0;
        for index in 0..total {
            let ry = y0 + index as f32 * 28.0;
            if index == chapter_index {
                c.fill(tx, ry, toc_w, 26.0, 8.0, tone.selected);
                c.fill(tx, ry + 5.0, 3.0, 16.0, 1.5, tone.accent);
            }
            c.text(book.chapters[index].title, &c.fonts.reader_note, tx + 14.0, ry + 3.0, toc_w - 70.0, 22.0, tone.fg);
            c.text(&format!("{:02}", index + 1), &c.fonts.reader_sub, tx + toc_w - 38.0, ry + 5.0, 30.0, 18.0, tone.tertiary);
        }
    } else {
        let pct = ((chapter_index + 1) as f32 / total as f32 * 100.0).round() as i32;
        c.text(
            &format!("第 {} / {} 章 · 全书 {pct}%", chapter_index + 1, total),
            &c.fonts.reader_center,
            w / 2.0 - 220.0,
            panel_y,
            440.0,
            16.0,
            tone.secondary,
        );
        let prev_color = if chapter_index > 0 { tone.fg } else { tone.tertiary };
        let next_color = if chapter_index + 1 < total { tone.fg } else { tone.tertiary };
        c.text("上一章", &c.fonts.reader_note, w / 2.0 - 250.0, panel_y + 32.0, 82.0, 22.0, prev_color);
        c.text("下一章", &c.fonts.reader_note, w / 2.0 + 170.0, panel_y + 32.0, 82.0, 22.0, next_color);
        let track_w = 300.0;
        let track_x = w / 2.0 - track_w / 2.0;
        let track_y = panel_y + 41.0;
        c.fill(track_x, track_y, track_w, 4.0, 2.0, tone.line);
        let fraction = (chapter_index + 1) as f32 / total as f32;
        c.fill(track_x, track_y, (track_w * fraction).max(8.0), 4.0, 2.0, tone.accent);
        c.dot(track_x + track_w * fraction, track_y + 2.0, 6.0, tone.accent);
    }

    // Four menu actions, mirroring the Android reader: 目录 / 亮度 / 夜间 / 设置.
    let action_y = top + 126.0;
    let row_w = (w - 80.0).min(600.0);
    let x0 = w / 2.0 - row_w / 2.0;
    let col_w = row_w / 4.0;
    let labels = ["目录", "亮度", "夜间", "设置"];
    let icons = ["☰", "☀", "☾", "⚙"];
    let actives = [state.reader_toc, state.reader_brightness > 0, state.reader_night, state.reader_font > 0];
    for index in 0..4 {
        let col_x = x0 + col_w * index as f32;
        if actives[index] {
            c.fill(col_x + col_w / 2.0 - 18.0, action_y, 36.0, 30.0, 10.0, tone.selected);
        }
        c.text(
            icons[index],
            &c.fonts.icon,
            col_x + col_w / 2.0 - 18.0,
            action_y,
            36.0,
            30.0,
            if actives[index] { tone.accent_text } else { tone.fg },
        );
        c.text(
            labels[index],
            &c.fonts.reader_center,
            col_x,
            action_y + 31.0,
            col_w,
            18.0,
            if actives[index] { tone.accent_text } else { tone.secondary },
        );
    }
}

pub fn hit_reader(x: f32, y: f32, w: f32, h: f32, state: &PrototypeState) -> Option<ReaderAction> {
    if state.screen != Screen::Reader {
        return None;
    }
    let total = reader_page_count(state);
    let chapter_index = reader_chapter_index(state);
    if state.reader_chrome {
        let top = h - READER_CHROME_BOTTOM;
        if y < READER_CHROME_TOP {
            if x <= 70.0 {
                return Some(ReaderAction::Back);
            }
            return None;
        }
        if y >= top {
            let action_y = top + 120.0;
            if y >= action_y && y <= action_y + 58.0 {
                let row_w = (w - 80.0).min(600.0);
                let x0 = w / 2.0 - row_w / 2.0;
                if x >= x0 && x <= x0 + row_w {
                    let column = (((x - x0) / (row_w / 4.0)) as usize).min(3);
                    return Some(match column {
                        0 => ReaderAction::ToggleToc,
                        1 => ReaderAction::CycleBrightness,
                        2 => ReaderAction::ToggleNight,
                        _ => ReaderAction::CycleFont,
                    });
                }
                return None;
            }
            if state.reader_toc {
                let toc_w = 520.0f32.min(w - 60.0);
                let tx = w / 2.0 - toc_w / 2.0;
                let y0 = top + 36.0;
                if x >= tx && x <= tx + toc_w && y >= y0 {
                    let row = ((y - y0) / 28.0).floor();
                    if row >= 0.0 && (row as usize) < total {
                        return Some(ReaderAction::Chapter(row as usize));
                    }
                }
                return None;
            }
            let panel_y = top + 12.0;
            if y >= panel_y + 24.0 && y <= panel_y + 68.0 {
                if x >= w / 2.0 - 250.0 && x <= w / 2.0 - 160.0 {
                    return if chapter_index > 0 { Some(ReaderAction::PrevPage) } else { None };
                }
                if x >= w / 2.0 + 160.0 && x <= w / 2.0 + 250.0 {
                    return if chapter_index + 1 < total { Some(ReaderAction::NextPage) } else { None };
                }
                if x >= w / 2.0 - 156.0 && x <= w / 2.0 + 156.0 {
                    let fraction = ((x - (w / 2.0 - 150.0)) / 300.0).clamp(0.0, 0.999);
                    let target = ((fraction * total as f32).floor() as usize).min(total - 1);
                    return Some(ReaderAction::Chapter(target));
                }
            }
            return Some(ReaderAction::ToggleChrome);
        }
        return Some(ReaderAction::ToggleChrome);
    }
    if x < w * 0.34 {
        Some(ReaderAction::PrevPage)
    } else if x > w * 0.66 {
        Some(ReaderAction::NextPage)
    } else {
        Some(ReaderAction::ToggleChrome)
    }
}

pub fn apply_reader_action(state: &mut PrototypeState, action: ReaderAction) {
    let total = reader_page_count(state);
    match action {
        ReaderAction::Back => {
            state.screen = Screen::Library;
            state.reader_chrome = false;
            state.reader_toc = false;
        }
        ReaderAction::PrevPage => {
            if state.reader_chapter > 0 {
                state.reader_chapter -= 1;
                state.reader_toc = false;
            }
        }
        ReaderAction::NextPage => {
            if state.reader_chapter + 1 < total {
                state.reader_chapter += 1;
                state.reader_toc = false;
            }
        }
        ReaderAction::ToggleChrome => {
            state.reader_chrome = !state.reader_chrome;
            if !state.reader_chrome {
                state.reader_toc = false;
            }
        }
        ReaderAction::ToggleToc => {
            state.reader_toc = !state.reader_toc;
            state.reader_chrome = true;
        }
        ReaderAction::ToggleNight => {
            state.reader_night = !state.reader_night;
        }
        ReaderAction::CycleBrightness => {
            state.reader_brightness = (state.reader_brightness + 1) % 3;
        }
        ReaderAction::CycleFont => {
            state.reader_font = (state.reader_font + 1) % 3;
        }
        ReaderAction::Chapter(index) => {
            if index < total {
                state.reader_chapter = index;
                state.reader_toc = false;
            }
        }
    }
}
