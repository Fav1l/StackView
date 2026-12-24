//! Direct2D / DirectWrite painting for the StackView Windows M1 prototype.
//!
//! The shell owns its visual language: warm paper, near-black ink, and the D
//! OFF-GRID brand mark. Colors come from the shared Rust semantic tokens so
//! Windows and Android cannot drift apart.

use stackview_core::design_tokens::semantic::light as l;
use windows::core::PCWSTR;
use windows::Foundation::Numerics::Matrix3x2;
use windows::Win32::Graphics::Direct2D::Common::{
    D2D1_COLOR_F, D2D_RECT_F, D2D_SIZE_F,
};
use windows::Win32::Graphics::Direct2D::{
    ID2D1Brush, ID2D1HwndRenderTarget, ID2D1SolidColorBrush, D2D1_DRAW_TEXT_OPTIONS_NONE,
    D2D1_ROUNDED_RECT,
};
use windows::Win32::Graphics::DirectWrite::{
    IDWriteFactory, IDWriteTextFormat, DWRITE_FONT_STRETCH_NORMAL, DWRITE_FONT_STYLE_NORMAL,
    DWRITE_FONT_WEIGHT, DWRITE_FONT_WEIGHT_NORMAL, DWRITE_FONT_WEIGHT_SEMI_BOLD,
    DWRITE_MEASURING_MODE_NATURAL, DWRITE_WORD_WRAPPING_NO_WRAP, DWRITE_WORD_WRAPPING_WRAP,
};

#[derive(Clone, Copy, PartialEq, Eq)]
pub enum Screen { Library, Reader }

pub struct PrototypeState {
    pub screen: Screen,
    pub selected_book: usize,
    pub reader_page: u32,
    pub reader_scroll: f32,
}

#[derive(Clone, Copy, PartialEq, Eq)]
pub enum LibraryHit { Continue, Book(usize) }

fn color(rgb: u32, alpha: f32) -> D2D1_COLOR_F {
    D2D1_COLOR_F {
        r: ((rgb >> 16) & 0xFF) as f32 / 255.0,
        g: ((rgb >> 8) & 0xFF) as f32 / 255.0,
        b: (rgb & 0xFF) as f32 / 255.0,
        a: alpha,
    }
}

pub struct Fonts {
    pub brand: IDWriteTextFormat,
    pub brand_sub: IDWriteTextFormat,
    pub nav: IDWriteTextFormat,
    pub eyebrow: IDWriteTextFormat,
    pub hero: IDWriteTextFormat,
    pub subtitle: IDWriteTextFormat,
    pub card_title: IDWriteTextFormat,
    pub body: IDWriteTextFormat,
    pub small: IDWriteTextFormat,
    pub button: IDWriteTextFormat,
    pub footer: IDWriteTextFormat,
}

impl Fonts {
    pub fn new(dwrite: &IDWriteFactory) -> windows::core::Result<Self> {
        Ok(Self {
            brand: format(dwrite, 23.0, DWRITE_FONT_WEIGHT_SEMI_BOLD, false)?,
            brand_sub: format(dwrite, 9.0, DWRITE_FONT_WEIGHT_NORMAL, false)?,
            nav: format(dwrite, 14.0, DWRITE_FONT_WEIGHT_NORMAL, false)?,
            eyebrow: format(dwrite, 10.0, DWRITE_FONT_WEIGHT_SEMI_BOLD, false)?,
            hero: format(dwrite, 30.0, DWRITE_FONT_WEIGHT_SEMI_BOLD, false)?,
            subtitle: format(dwrite, 14.0, DWRITE_FONT_WEIGHT_NORMAL, false)?,
            card_title: format(dwrite, 22.0, DWRITE_FONT_WEIGHT_SEMI_BOLD, false)?,
            body: format(dwrite, 13.0, DWRITE_FONT_WEIGHT_NORMAL, true)?,
            small: format(dwrite, 11.5, DWRITE_FONT_WEIGHT_NORMAL, true)?,
            button: format(dwrite, 13.0, DWRITE_FONT_WEIGHT_SEMI_BOLD, false)?,
            footer: format(dwrite, 11.0, DWRITE_FONT_WEIGHT_NORMAL, false)?,
        })
    }
}

fn format(
    dwrite: &IDWriteFactory,
    size: f32,
    weight: DWRITE_FONT_WEIGHT,
    wrap: bool,
) -> windows::core::Result<IDWriteTextFormat> {
    let families: [PCWSTR; 3] = [
        windows::core::w!("Microsoft YaHei UI"),
        windows::core::w!("Microsoft YaHei"),
        windows::core::w!("Segoe UI"),
    ];
    let mut last_error = None;
    for family in families {
        match unsafe {
            dwrite.CreateTextFormat(
                family,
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

struct Canvas<'a> {
    rt: &'a ID2D1HwndRenderTarget,
    fonts: &'a Fonts,
    brush: ID2D1SolidColorBrush,
    size: D2D_SIZE_F,
}

impl<'a> Canvas<'a> {
    fn new(rt: &'a ID2D1HwndRenderTarget, fonts: &'a Fonts, size: D2D_SIZE_F) -> windows::core::Result<Self> {
        let brush = unsafe {
            rt.CreateSolidColorBrush(
                &D2D1_COLOR_F { r: 0.0, g: 0.0, b: 0.0, a: 1.0 },
                None,
            )?
        };
        Ok(Self { rt, fonts, brush, size })
    }

    fn fill(&mut self, x: f32, y: f32, w: f32, h: f32, radius: f32, rgb: u32) {
        let rect = D2D1_ROUNDED_RECT {
            rect: D2D_RECT_F { left: x, top: y, right: x + w, bottom: y + h },
            radiusX: radius,
            radiusY: radius,
        };
        let color = color(rgb, 1.0);
        unsafe {
            self.brush.SetColor(&color);
            let brush: &ID2D1Brush = &self.brush;
            self.rt.FillRoundedRectangle(&rect, brush);
        }
    }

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
        let utf16: Vec<u16> = text.encode_utf16().collect();
        let rect = D2D_RECT_F { left: x, top: y, right: x + w, bottom: y + h };
        let color = color(rgb, 1.0);
        unsafe {
            self.brush.SetColor(&color);
            let brush: &ID2D1Brush = &self.brush;
            self.rt.DrawText(
                &utf16, font, &rect, brush, D2D1_DRAW_TEXT_OPTIONS_NONE,
                DWRITE_MEASURING_MODE_NATURAL,
            );
        }
    }

    fn dot(&mut self, cx: f32, cy: f32, radius: f32, rgb: u32) {
        self.fill(cx - radius, cy - radius, radius * 2.0, radius * 2.0, radius, rgb);
    }
}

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

fn draw_library(rt: &ID2D1HwndRenderTarget, fonts: &Fonts, w: f32, h: f32) -> windows::core::Result<()> {
    let mut c = Canvas::new(rt, fonts, D2D_SIZE_F { width: w, height: h })?;
    let canvas_bg = color(l::BG_CANVAS, 1.0);
    unsafe { rt.Clear(Some(&canvas_bg)) };

    let rail_w = if w < 960.0 { 212.0 } else { 232.0 };
    let margin = if w < 1100.0 { 32.0 } else { 44.0 };
    let main_x = rail_w + margin;
    let main_w = (w - main_x - margin).max(320.0);
    draw_rail(&mut c, rail_w, h);

    c.text("PERSONAL LIBRARY · 本地书架", &c.fonts.eyebrow, main_x, 38.0, main_w - 180.0, 18.0, l::ACCENT_TEXT);
    c.text("我的书架", &c.fonts.hero, main_x, 58.0, 360.0, 46.0, l::TEXT_PRIMARY);
    c.text("把想看的故事，收进自己的栈。", &c.fonts.subtitle, main_x + 2.0, 107.0, 480.0, 28.0, l::TEXT_SECONDARY);

    let pill_w = 146.0;
    let pill_x = main_x + main_w - pill_w;
    c.fill(pill_x, 56.0, pill_w, 30.0, 15.0, l::BG_SUNKEN);
    c.dot(pill_x + 17.0, 71.0, 3.0, l::STATUS_SUCCESS_SOLID);
    c.text("小说原型 · 演示", &c.fonts.footer, pill_x + 28.0, 61.0, pill_w - 34.0, 20.0, l::TEXT_PRIMARY);
    c.fill(main_x, 142.0, main_w, 1.0, 0.5, l::BORDER_SUBTLE);

    let hero_y = 164.0;
    let hero_h = if h > 760.0 { 200.0 } else { 180.0 };
    c.fill(main_x, hero_y, main_w, hero_h, 16.0, l::BG_SURFACE);
    c.fill(main_x, hero_y, 4.0, hero_h, 2.0, l::ACCENT_DEFAULT);
    c.text("继续读", &c.fonts.eyebrow, main_x + 28.0, hero_y + 22.0, 220.0, 18.0, l::ACCENT_TEXT);
    c.text("灯下客 · 第二章 旧信 · 38%", &c.fonts.card_title, main_x + 28.0, hero_y + 46.0, 360.0, 30.0, l::TEXT_STRONG);
    c.text("点击卡片或继续读，进入小说阅读器原型。", &c.fonts.body, main_x + 28.0, hero_y + 86.0, 460.0, 44.0, l::TEXT_SECONDARY);
    c.fill(main_x + 28.0, hero_y + hero_h - 56.0, 170.0, 34.0, 17.0, l::ACTION_PRIMARY_BG);
    c.text("继续读  →", &c.fonts.button, main_x + 50.0, hero_y + hero_h - 50.0, 140.0, 22.0, l::TEXT_ON_ACCENT);

    let section_y = hero_y + hero_h + 29.0;
    c.text("在读 · 想读", &c.fonts.card_title, main_x, section_y, 240.0, 26.0, l::TEXT_STRONG);
    c.text("3 本 · 原创演示", &c.fonts.small, main_x + 152.0, section_y + 5.0, 240.0, 22.0, l::TEXT_TERTIARY);

    let cards_y = section_y + 40.0;
    let gap = 14.0;
    let cols = if main_w >= 700.0 { 3.0 } else { 2.0 };
    let card_w = (main_w - gap * (cols - 1.0)) / cols;
    let card_h = 280.0;
    let books = ["灯下客", "北岸来信", "纸上星河"];
    let progress = ["第二章 旧信 · 38%", "第一章 潮声 · 0%", "第一章 夜航 · 0%"];
    let covers = [0xFFC95B36, 0xFF3F6B5C, 0xFF455D79, 0xFF9A6A3F];
    for index in 0..books.len() {
        let col = index as f32 % cols;
        let row = (index as f32 / cols).floor();
        let cx = main_x + (card_w + gap) * col;
        let cy = cards_y + (card_h + gap) * row;
        c.fill(cx, cy, card_w, card_h, 14.0, l::BG_SURFACE);
        let cover_w = card_w - 28.0;
        let cover_h = cover_w * 0.70;
        c.fill(cx + 14.0, cy + 14.0, cover_w, cover_h, 10.0, covers[index]);
        c.text(&books[index], &c.fonts.small, cx + 14.0, cy + cover_h + 26.0, card_w - 28.0, 24.0, l::TEXT_PRIMARY);
        c.text(progress[index], &c.fonts.footer, cx + 14.0, cy + cover_h + 54.0, card_w - 28.0, 20.0, l::TEXT_SECONDARY);
    }

    let footer_y = (cards_y + card_h + 18.0).min(h - 36.0);
    c.fill(main_x, footer_y, main_w, 1.0, 0.5, l::BORDER_SUBTLE);
    c.text("本地优先 · 无账号也能开始 · 原创演示样章", &c.fonts.footer, main_x, footer_y + 12.0, main_w * 0.62, 20.0, l::TEXT_SECONDARY);
    c.text("StackView  /  Novel prototype · 2026.12", &c.fonts.footer, main_x + main_w - 270.0, footer_y + 12.0, 270.0, 20.0, l::TEXT_TERTIARY);
    Ok(())
}

fn draw_rail(c: &mut Canvas<'_>, rail_w: f32, h: f32) {
    c.fill(0.0, 0.0, rail_w, h, 0.0, l::BG_RAIL);
    draw_brand_mark(c, 25.0, 26.0, 42.0, true);
    c.text("栈View", &c.fonts.brand, 74.0, 28.0, 110.0, 34.0, l::TEXT_ON_RAIL);
    c.text("STACKVIEW", &c.fonts.brand_sub, 76.0, 64.0, 130.0, 16.0, l::TEXT_ON_RAIL_MUTED);

    c.text("本地导航", &c.fonts.eyebrow, 30.0, 131.0, 100.0, 18.0, l::TEXT_ON_RAIL_MUTED);
    let items = [("书架", true), ("搜索", false), ("历史", false), ("设置", false)];
    for (index, (label, active)) in items.iter().enumerate() {
        let y = 157.0 + index as f32 * 49.0;
        if *active {
            c.fill(17.0, y, rail_w - 34.0, 42.0, 10.0, l::BG_RAIL_RAISED);
            c.fill(17.0, y + 11.0, 3.0, 20.0, 1.5, l::ACCENT_DEFAULT);
        }
        c.text(label, &c.fonts.nav, 66.0, y + 8.0, 120.0, 28.0, if *active { l::TEXT_ON_RAIL } else { l::TEXT_ON_RAIL_MUTED });
    }

    c.fill(28.0, h - 112.0, rail_w - 56.0, 1.0, 0.5, l::BORDER_ON_RAIL);
    c.text("小说原型", &c.fonts.footer, 28.0, h - 88.0, rail_w - 40.0, 20.0, 0xBAC0B4);
    c.text("原创演示样章 · 非真实书单", &c.fonts.footer, 28.0, h - 66.0, rail_w - 40.0, 20.0, 0x7E877C);
    c.dot(rail_w - 35.0, h - 79.0, 3.0, l::ACCENT_DEFAULT);
}

fn rotation_about(cx: f32, cy: f32, degrees: f32) -> Matrix3x2 {
    let (sin, cos) = degrees.to_radians().sin_cos();
    Matrix3x2 {
        m11: cos, m12: sin, m21: -sin, m22: cos,
        m31: cx - cx * cos + cy * sin,
        m32: cy - cx * sin - cy * cos,
    }
}

/// Fill an axis-aligned rounded rect in a coordinate space rotated about (cx, cy).
fn fill_rotated_square(c: &mut Canvas<'_>, x: f32, y: f32, w: f32, h: f32, radius: f32, rgb: u32, cx: f32, cy: f32, degrees: f32) {
    let matrix = rotation_about(cx, cy, degrees);
    unsafe { c.rt.SetTransform(&matrix) };
    c.fill(x, y, w, h, radius, rgb);
    unsafe { c.rt.SetTransform(&Matrix3x2::identity()) };
}

/// Draw the selected platform mark — 01 DEFLECT — on the shared 256-unit grid.
/// Dark surfaces use pf-mark-dark (paper seat, dark slot, vermilion diamond, amber echo).
fn draw_brand_mark(c: &mut Canvas<'_>, x: f32, y: f32, size: f32, dark: bool) {
    let s = size / 256.0;
    let seat = if dark { 0xFBF8F2 } else { 0x191C19 };
    let slot = if dark { 0x2B2E29 } else { 0xE7DFD0 };
    c.fill(x + 38.0 * s, y + 32.0 * s, 112.0 * s, 112.0 * s, 26.0 * s, seat);
    c.fill(x + 134.0 * s, y + 106.0 * s, 84.0 * s, 84.0 * s, 24.0 * s, slot);
    fill_rotated_square(c, x + 156.0 * s, y + 142.0 * s, 80.0 * s, 80.0 * s, 18.0 * s, 0xEBA24E, x + 196.0 * s, y + 182.0 * s, 45.0);
    fill_rotated_square(c, x + 142.0 * s, y + 128.0 * s, 84.0 * s, 84.0 * s, 20.0 * s, 0xD95C36, x + 184.0 * s, y + 170.0 * s, 45.0);
}


fn draw_reader(rt: &ID2D1HwndRenderTarget, fonts: &Fonts, state: &PrototypeState, w: f32, h: f32) -> windows::core::Result<()> {
    let mut c = Canvas::new(rt, fonts, D2D_SIZE_F { width: w, height: h })?;
    let bg = color(l::BG_CANVAS, 1.0);
    unsafe { rt.Clear(Some(&bg)) };
    c.fill(0.0, 0.0, w, 52.0, 0.0, l::BG_RAIL);
    c.fill(12.0, 14.0, 96.0, 28.0, 14.0, l::BG_RAIL_RAISED);
    c.text("‹ 返回", &c.fonts.button, 28.0, 18.0, 60.0, 22.0, l::TEXT_ON_RAIL);
    let titles = ["灯下客", "北岸来信", "纸上星河", "潮汐手记"];
    let book_title = titles.get(state.selected_book).copied().unwrap_or(titles[0]);
    c.text(&format!("{book_title} · 小说原型"), &c.fonts.small, 120.0, 21.0, w - 240.0, 20.0, l::TEXT_ON_RAIL);
    c.text("小说原型", &c.fonts.footer, w - 78.0, 21.0, 70.0, 20.0, l::TEXT_ON_RAIL_MUTED);

    let page_w = if w > 720.0 { 600.0 } else { (w - 64.0).max(240.0) };
    let page_x = (w - page_w) / 2.0;
    let mut y = 86.0 + state.reader_scroll;
    let chapters: [(&str, [&str; 3]); 3] = [
        ("第一章 灯下", [
            "雨是入夜以后才落下来的。先是几滴，敲在檐角的旧铁皮上，像有人在远处试着敲门。后来雨声密了，街口的灯便一盏接一盏地亮起来。",
            "陈砚把摊开的书合上一半，抬眼看门外。那个穿灰衣的人又站在灯下，怀里抱着一只旧木匣，像昨天、也像前天一样。",
            "灰衣人没有回答，只把木匣往前递了递。木头被雨水泡得发暗，铜扣却擦得很亮。",
        ]),
        ("第二章 旧信", [
            "匣子里只有一封信，信封上没写收信人，只压着一枚褪色的邮戳。陈砚认得那个日子：三年前的今天，也是这样的雨夜。",
            "信纸很薄，展开时发出细小的声响。第一行写着：“若你读到这封信，请替我把灯留着。”",
            "他抬头时，灯下已经空了。雨还在下，檐角的水线亮得像一根细银。",
        ]),
        ("第三章 归途", [
            "后来的许多天，陈砚都把那盏灯点到天明。街坊笑他多事，他也不辩，只说夜里总得有人守着一处亮。",
            "入秋那天，邮差送来一张没有寄信人的明信片。背面只有四个字：灯还亮着。",
            "他把它夹进那本摊开的书里，翻到夹着书签的那一页，慢慢读了下去。",
        ]),
    ];
    let per_line = (page_w / 13.0).max(12.0);
    for (chapter_title, paragraphs) in chapters.iter() {
        if y + 44.0 > 52.0 && y < h {
            c.text(chapter_title, &c.fonts.card_title, page_x, y, page_w, 40.0, l::TEXT_STRONG);
        }
        y += 48.0;
        for paragraph in paragraphs.iter() {
            let paragraph: &str = paragraph;
            let chars = paragraph.chars().count() as f32;
            let lines = (chars / per_line).ceil().max(1.0);
            let block_h = lines * 22.0 + 28.0;
            if y + block_h > 52.0 && y < h {
                c.text(paragraph, &c.fonts.body, page_x, y, page_w, block_h, l::TEXT_PRIMARY);
            }
            y += block_h;
        }
        y += 40.0;
    }
    c.text("原创演示样章 · 滚轮 / ↑↓ / 空格滚动 · Esc 返回", &c.fonts.footer, 24.0, h - 26.0, w - 48.0, 18.0, l::TEXT_TERTIARY);
    Ok(())
}


pub fn hit_library(x: f32, y: f32, w: f32, h: f32) -> Option<LibraryHit> {
    let rail_w = if w < 960.0 { 212.0 } else { 232.0 };
    let margin = if w < 1100.0 { 32.0 } else { 44.0 };
    let main_x = rail_w + margin;
    let main_w = (w - main_x - margin).max(320.0);
    let hero_y = 164.0;
    let hero_h = if h > 760.0 { 200.0 } else { 180.0 };
    if x >= main_x && x <= main_x + main_w && y >= hero_y && y <= hero_y + hero_h {
        return Some(LibraryHit::Continue);
    }
    let section_y = hero_y + hero_h + 29.0;
    let cards_y = section_y + 40.0;
    let gap = 14.0;
    let cols = if main_w >= 700.0 { 3.0 } else { 2.0 };
    let card_w = (main_w - gap * (cols - 1.0)) / cols;
    let card_h = 280.0;
    for index in 0..3usize {
        let col = index as f32 % cols;
        let row = (index as f32 / cols).floor();
        let cx = main_x + (card_w + gap) * col;
        let cy = cards_y + (card_h + gap) * row;
        if x >= cx && x <= cx + card_w && y >= cy && y <= cy + card_h {
            return Some(LibraryHit::Book(index));
        }
    }
    None
}