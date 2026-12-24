//! Direct2D / DirectWrite painting for the MangaStack Windows shell.
//!
//! The shell intentionally owns its visual language: a warm paper canvas, an
//! ink-coloured rail and one persimmon accent.  All geometry is laid out in
//! DIPs so per-monitor DPI scaling stays crisp.

use windows::core::PCWSTR;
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

// Warm paper, near-black ink, and a single persimmon accent.
const PAPER: u32 = 0xF4F0E7;
const PAPER_DEEP: u32 = 0xECE6D8;
const CARD: u32 = 0xFCFAF5;
const RAIL: u32 = 0x191C19;
const RAIL_SOFT: u32 = 0x2A2E29;
const RAIL_LINE: u32 = 0x343A33;
const RAIL_TEXT: u32 = 0xF2EEE4;
const RAIL_MUTED: u32 = 0x9DA397;
const INK: u32 = 0x1F211D;
const MUTED: u32 = 0x73776E;
const FAINT: u32 = 0xA3A69C;
const HAIRLINE: u32 = 0xDED7C8;
const ACCENT: u32 = 0xD95C36;
const ACCENT_DARK: u32 = 0xB54725;
const GREEN: u32 = 0x3D7A59;
const GREEN_SOFT: u32 = 0xE2EDE2;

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
    pub hero_small: IDWriteTextFormat,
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
            hero_small: format(dwrite, 22.0, DWRITE_FONT_WEIGHT_SEMI_BOLD, false)?,
            subtitle: format(dwrite, 14.0, DWRITE_FONT_WEIGHT_NORMAL, false)?,
            card_title: format(dwrite, 16.0, DWRITE_FONT_WEIGHT_SEMI_BOLD, false)?,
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
    fn new(
        rt: &'a ID2D1HwndRenderTarget,
        fonts: &'a Fonts,
        size: D2D_SIZE_F,
    ) -> windows::core::Result<Self> {
        let brush = unsafe {
            rt.CreateSolidColorBrush(
                &D2D1_COLOR_F {
                    r: 0.0,
                    g: 0.0,
                    b: 0.0,
                    a: 1.0,
                },
                None,
            )?
        };
        Ok(Self {
            rt,
            fonts,
            brush,
            size,
        })
    }

    fn fill(&mut self, x: f32, y: f32, w: f32, h: f32, radius: f32, rgb: u32) {
        let rect = D2D1_ROUNDED_RECT {
            rect: D2D_RECT_F {
                left: x,
                top: y,
                right: x + w,
                bottom: y + h,
            },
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
        let rect = D2D_RECT_F {
            left: x,
            top: y,
            right: x + w,
            bottom: y + h,
        };
        let color = color(rgb, 1.0);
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

    fn dot(&mut self, cx: f32, cy: f32, radius: f32, rgb: u32) {
        self.fill(cx - radius, cy - radius, radius * 2.0, radius * 2.0, radius, rgb);
    }
}

pub fn draw(
    rt: &ID2D1HwndRenderTarget,
    fonts: &Fonts,
    width_dip: f32,
    height_dip: f32,
) -> windows::core::Result<()> {
    unsafe { rt.BeginDraw() };
    let result = draw_inner(rt, fonts, width_dip, height_dip);
    let end = unsafe { rt.EndDraw(None, None) };
    result?;
    end
}

fn draw_inner(
    rt: &ID2D1HwndRenderTarget,
    fonts: &Fonts,
    width_dip: f32,
    height_dip: f32,
) -> windows::core::Result<()> {
    let mut c = Canvas::new(rt, fonts, D2D_SIZE_F { width: width_dip, height: height_dip })?;
    let w = c.size.width;
    let h = c.size.height;
    let paper = color(PAPER, 1.0);
    unsafe { rt.Clear(Some(&paper)) };

    let rail_w = if w < 960.0 { 212.0 } else { 232.0 };
    let margin = if w < 1100.0 { 32.0 } else { 44.0 };
    let main_x = rail_w + margin;
    let main_w = (w - main_x - margin).max(320.0);

    draw_rail(&mut c, rail_w, h);
    draw_main(&mut c, main_x, main_w, h);
    Ok(())
}

fn draw_rail(c: &mut Canvas<'_>, rail_w: f32, h: f32) {
    c.fill(0.0, 0.0, rail_w, h, 0.0, RAIL);

    // Brand mark: three bars stacked inside a persimmon tile.
    c.fill(28.0, 30.0, 36.0, 36.0, 10.0, ACCENT);
    c.fill(37.0, 39.0, 16.0, 3.0, 1.5, RAIL_TEXT);
    c.fill(37.0, 46.0, 12.0, 3.0, 1.5, RAIL_TEXT);
    c.fill(37.0, 53.0, 19.0, 3.0, 1.5, RAIL_TEXT);
    c.text("漫栈", &c.fonts.brand, 74.0, 28.0, 110.0, 34.0, RAIL_TEXT);
    c.text("MANGASTACK", &c.fonts.brand_sub, 76.0, 64.0, 130.0, 16.0, RAIL_MUTED);

    c.text("浏览", &c.fonts.eyebrow, 30.0, 131.0, 100.0, 18.0, RAIL_MUTED);
    let items = [("书架", "01", true), ("发现", "02", false), ("搜索", "03", false), ("缓存", "04", false)];
    for (index, (label, number, active)) in items.iter().enumerate() {
        let y = 157.0 + index as f32 * 49.0;
        if *active {
            c.fill(17.0, y, rail_w - 34.0, 42.0, 10.0, RAIL_SOFT);
            c.fill(17.0, y + 11.0, 3.0, 20.0, 1.5, ACCENT);
        }
        c.text(number, &c.fonts.footer, 33.0, y + 13.0, 30.0, 20.0, if *active { ACCENT } else { 0x697168 });
        c.text(label, &c.fonts.nav, 66.0, y + 8.0, 120.0, 28.0, if *active { RAIL_TEXT } else { 0xC8CDC2 });
    }

    c.fill(28.0, h - 112.0, rail_w - 56.0, 1.0, 0.5, RAIL_LINE);
    c.text("M0 · 原生内核预览", &c.fonts.footer, 28.0, h - 88.0, rail_w - 40.0, 20.0, 0xBAC0B4);
    c.text("Windows · Rust + Win32", &c.fonts.footer, 28.0, h - 66.0, rail_w - 40.0, 20.0, 0x7E877C);
    c.dot(rail_w - 35.0, h - 79.0, 3.0, ACCENT);
}

fn draw_main(c: &mut Canvas<'_>, x: f32, w: f32, h: f32) {
    c.text("PERSONAL LIBRARY · 本地书架", &c.fonts.eyebrow, x, 38.0, w - 180.0, 18.0, ACCENT);
    c.text("我的书架", &c.fonts.hero, x, 58.0, 360.0, 46.0, INK);
    c.text("把想看的故事，收进自己的栈。", &c.fonts.subtitle, x + 2.0, 107.0, 480.0, 28.0, MUTED);

    // A quiet status pill on the right of the heading.
    let pill_w = 146.0;
    let pill_x = x + w - pill_w;
    c.fill(pill_x, 56.0, pill_w, 30.0, 15.0, PAPER_DEEP);
    c.dot(pill_x + 17.0, 71.0, 3.0, GREEN);
    c.text("技术预览 · M0", &c.fonts.footer, pill_x + 28.0, 61.0, pill_w - 34.0, 20.0, INK);

    c.fill(x, 142.0, w, 1.0, 0.5, HAIRLINE);

    // Hero: the route decision, shown as the first screen of the shell.
    let hero_y = 164.0;
    let hero_h = if h > 760.0 { 224.0 } else { 200.0 };
    c.fill(x, hero_y, w, hero_h, 16.0, CARD);
    c.fill(x, hero_y, 4.0, hero_h, 2.0, ACCENT);
    c.text("M0 / 基础骨架", &c.fonts.eyebrow, x + 28.0, hero_y + 22.0, 220.0, 18.0, ACCENT_DARK);
    c.text("先把地基打稳。", &c.fonts.hero_small, x + 28.0, hero_y + 43.0, 360.0, 34.0, INK);
    c.text("Rust 共享内核 · Windows 原生界面 · Android 原生 UI。", &c.fonts.body, x + 28.0, hero_y + 86.0, 460.0, 44.0, MUTED);
    c.fill(x + 28.0, hero_y + hero_h - 56.0, 198.0, 34.0, 17.0, ACCENT);
    c.text("下一步：接入漫画源  →", &c.fonts.button, x + 49.0, hero_y + hero_h - 50.0, 170.0, 22.0, 0xFFF9F1);

    // The stack motif, deliberately geometric and quiet.
    let stack_x = (x + w - 242.0).max(x + 470.0);
    if w > 650.0 {
        c.fill(stack_x, hero_y + 46.0, 146.0, 98.0, 14.0, 0xE9DFCE);
        c.fill(stack_x + 28.0, hero_y + 66.0, 164.0, 102.0, 14.0, 0xD9B69B);
        c.fill(stack_x + 57.0, hero_y + 86.0, 158.0, 100.0, 14.0, ACCENT);
        c.text("M", &c.fonts.hero, stack_x + 91.0, hero_y + 106.0, 100.0, 52.0, 0xFFF9F1);
        c.fill(stack_x + 125.0, hero_y + 157.0, 48.0, 4.0, 2.0, 0xFFF9F1);
        c.dot(stack_x + 60.0, hero_y + 54.0, 4.0, GREEN);
    }

    // Milestone status cards.
    let mut status_y = hero_y + hero_h + 29.0;
    if h < 700.0 { status_y = hero_y + hero_h + 20.0; }
    c.text("M0 技术验证", &c.fonts.card_title, x, status_y, 240.0, 26.0, INK);
    c.text("以可运行的双端骨架为准，不靠口头承诺。", &c.fonts.small, x + 152.0, status_y + 5.0, 360.0, 22.0, MUTED);

    let cards_y = status_y + 40.0;
    let gap = 14.0;
    let cols = if w >= 700.0 { 3.0 } else { 1.0 };
    let card_w = (w - gap * (cols - 1.0)) / cols;
    let card_h = if cols == 3.0 { 164.0 } else { 84.0 };
    let statuses = [
        ("01", "共享内核", "Rust 1.100 · 图片 v7 transform 单测通过", "已验证", GREEN, GREEN_SOFT),
        ("02", "Windows 壳", "Win32 + Direct2D + DirectWrite · 无 WebView", "已验证", GREEN, GREEN_SOFT),
        ("03", "Android 壳", "Kotlin + Jetpack Compose · 原生界面与输入", "已验证", GREEN, GREEN_SOFT),
    ];
    for (index, (number, title, description, badge, badge_ink, badge_bg)) in statuses.iter().enumerate() {
        let cx = x + (card_w + gap) * index as f32;
        let cy = cards_y + if cols == 1.0 { (card_h + 8.0) * index as f32 } else { 0.0 };
        c.fill(cx, cy, card_w, card_h, 14.0, CARD);
        c.text(number, &c.fonts.footer, cx + 18.0, cy + 16.0, 30.0, 18.0, ACCENT_DARK);
        c.text(title, &c.fonts.card_title, cx + 46.0, cy + 11.0, card_w - 64.0, 28.0, INK);
        c.fill(cx + 18.0, cy + 55.0, 30.0, 3.0, 1.5, ACCENT);
        c.text(description, &c.fonts.small, cx + 18.0, cy + 70.0, card_w - 36.0, if cols == 3.0 { 48.0 } else { 24.0 }, MUTED);
        let badge_w = 74.0;
        let badge_x = cx + card_w - badge_w - 14.0;
        let badge_y = cy + card_h - 32.0;
        if cols == 3.0 {
            c.fill(badge_x, badge_y, badge_w, 22.0, 11.0, *badge_bg);
            c.dot(badge_x + 12.0, badge_y + 11.0, 2.5, *badge_ink);
            c.text(badge, &c.fonts.footer, badge_x + 20.0, badge_y + 3.0, badge_w - 24.0, 18.0, *badge_ink);
        }
    }

    let footer_y = (cards_y + card_h + 18.0).min(h - 36.0);
    c.fill(x, footer_y, w, 1.0, 0.5, HAIRLINE);
    c.text("本地优先 · 不登录也能开始整理自己的书架", &c.fonts.footer, x, footer_y + 12.0, w * 0.62, 20.0, MUTED);
    c.text("MangaStack  /  tech route · 2026.12", &c.fonts.footer, x + w - 270.0, footer_y + 12.0, 270.0, 20.0, FAINT);
}
