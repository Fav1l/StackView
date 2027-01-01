//! D2D drawing helpers for target Windows shell (paper/ink/vermilion tokens + Logo A mark).

use stackview_core::design_tokens::color as token;
use windows::Foundation::Numerics::Vector2;
use windows::Win32::Graphics::Direct2D::Common::{D2D_RECT_F, D2D1_COLOR_F};
use windows::Win32::Graphics::Direct2D::*;
use windows::Win32::Graphics::DirectWrite::*;
use windows::core::PCWSTR;

pub fn rgba(rgb: u32, alpha: f32) -> D2D1_COLOR_F {
    D2D1_COLOR_F {
        r: ((rgb >> 16) & 0xFF) as f32 / 255.0,
        g: ((rgb >> 8) & 0xFF) as f32 / 255.0,
        b: (rgb & 0xFF) as f32 / 255.0,
        a: alpha,
    }
}

// V2: one token source for Android + Windows (design/tokens.json -> Rust/Kotlin).
pub const PAPER_BG: u32 = token::READER_PAPER;
pub const UI_BG: u32 = token::CANVAS;
pub const SURFACE: u32 = token::SURFACE;
pub const HAIRLINE: u32 = token::HAIRLINE;
pub const INK: u32 = token::INK;
pub const INK_SUB: u32 = token::MUTED;
pub const VERMILION: u32 = token::ACCENT;
pub const ACCENT: u32 = token::ACCENT;
pub const DEEP_VERMILION: u32 = token::ACCENT_TEXT;
pub const NIGHT_BG: u32 = token::NIGHT;
pub const NIGHT_FG: u32 = token::NIGHT_INK;

pub const COVER_COLORS: [u32; 6] = [
    token::COVER1,
    token::COVER2,
    token::COVER3,
    token::COVER4,
    token::COVER5,
    token::COVER6,
];

pub fn make_text_format(
    dwrite: &IDWriteFactory,
    family: PCWSTR,
    collection: Option<&IDWriteFontCollection>,
    size_dip: f32,
    weight: DWRITE_FONT_WEIGHT,
    align_center: bool,
    align_middle: bool,
) -> windows::core::Result<IDWriteTextFormat> {
    let col_param: Option<&IDWriteFontCollection> = collection;
    let fmt = unsafe {
        dwrite.CreateTextFormat(
            family,
            col_param,
            weight,
            DWRITE_FONT_STYLE_NORMAL,
            DWRITE_FONT_STRETCH_NORMAL,
            size_dip,
            windows::core::w!("zh-CN"),
        )?
    };
    unsafe {
        if align_center {
            let _ = fmt.SetTextAlignment(DWRITE_TEXT_ALIGNMENT_CENTER);
        }
        if align_middle {
            let _ = fmt.SetParagraphAlignment(DWRITE_PARAGRAPH_ALIGNMENT_CENTER);
        }
        let _ = fmt.SetWordWrapping(DWRITE_WORD_WRAPPING_NO_WRAP);
    }
    Ok(fmt)
}

pub struct Painter<'a> {
    pub rt: &'a ID2D1HwndRenderTarget,
    brush: ID2D1SolidColorBrush,
}

impl<'a> Painter<'a> {
    pub fn new(rt: &'a ID2D1HwndRenderTarget) -> windows::core::Result<Self> {
        let brush = unsafe { rt.CreateSolidColorBrush(&rgba(0x000000, 1.0), None)? };
        Ok(Self { rt, brush })
    }

    pub fn begin(&self) {
        unsafe { self.rt.BeginDraw() };
    }

    pub fn end(&self) -> windows::core::Result<()> {
        unsafe { self.rt.EndDraw(None, None) }
    }

    pub fn clear(&mut self, rgb: u32) {
        unsafe { self.rt.Clear(Some(&rgba(rgb, 1.0))) };
    }

    pub fn rect(&mut self, x: f32, y: f32, w: f32, h: f32, rgb: u32, alpha: f32) {
        self.round_rect(x, y, w, h, 0.0, rgb, alpha);
    }

    pub fn round_rect(
        &mut self,
        x: f32,
        y: f32,
        w: f32,
        h: f32,
        radius: f32,
        rgb: u32,
        alpha: f32,
    ) {
        if w <= 0.0 || h <= 0.0 {
            return;
        }
        let r = D2D1_ROUNDED_RECT {
            rect: D2D_RECT_F {
                left: x,
                top: y,
                right: x + w,
                bottom: y + h,
            },
            radiusX: radius,
            radiusY: radius,
        };
        unsafe {
            self.brush.SetColor(&rgba(rgb, alpha));
            let b: &ID2D1Brush = &self.brush;
            self.rt.FillRoundedRectangle(&r, b);
        }
    }

    pub fn outline(&mut self, x: f32, y: f32, w: f32, h: f32, radius: f32, rgb: u32, width: f32) {
        let r = D2D1_ROUNDED_RECT {
            rect: D2D_RECT_F {
                left: x,
                top: y,
                right: x + w,
                bottom: y + h,
            },
            radiusX: radius,
            radiusY: radius,
        };
        unsafe {
            self.brush.SetColor(&rgba(rgb, 1.0));
            let b: &ID2D1Brush = &self.brush;
            self.rt.DrawRoundedRectangle(&r, b, width, None);
        }
    }

    pub fn text(
        &mut self,
        s: &str,
        font: &IDWriteTextFormat,
        x: f32,
        y: f32,
        w: f32,
        h: f32,
        rgb: u32,
    ) {
        self.text_alpha(s, font, x, y, w, h, rgb, 1.0);
    }

    pub fn text_alpha(
        &mut self,
        s: &str,
        font: &IDWriteTextFormat,
        x: f32,
        y: f32,
        w: f32,
        h: f32,
        rgb: u32,
        alpha: f32,
    ) {
        let u16s: Vec<u16> = s.encode_utf16().collect();
        let r = D2D_RECT_F {
            left: x,
            top: y,
            right: x + w,
            bottom: y + h,
        };
        unsafe {
            self.brush.SetColor(&rgba(rgb, alpha));
            let b: &ID2D1Brush = &self.brush;
            self.rt.DrawText(
                &u16s,
                font,
                &r,
                b,
                D2D1_DRAW_TEXT_OPTIONS_NONE,
                DWRITE_MEASURING_MODE_NATURAL,
            );
        }
    }

    pub fn brand_mark(&mut self, x: f32, y: f32, size: f32) {
        let s = size / 256.0;
        let ink = 0x191C19u32;
        let slot = 0xECE5D7u32;
        self.round_rect(
            x + 26.0 * s,
            y + 34.0 * s,
            96.0 * s,
            188.0 * s,
            6.0 * s,
            ink,
            1.0,
        );
        self.round_rect(
            x + 138.0 * s,
            y + 34.0 * s,
            92.0 * s,
            78.0 * s,
            6.0 * s,
            ink,
            1.0,
        );
        self.round_rect(
            x + 138.0 * s,
            y + 126.0 * s,
            92.0 * s,
            96.0 * s,
            6.0 * s,
            slot,
            1.0,
        );
        self.round_rect(
            x + 166.0 * s,
            y + 152.0 * s,
            84.0 * s,
            90.0 * s,
            6.0 * s,
            0xEBA24E,
            1.0,
        );
        self.round_rect(
            x + 154.0 * s,
            y + 142.0 * s,
            86.0 * s,
            92.0 * s,
            6.0 * s,
            0xD95C36,
            1.0,
        );
    }

    pub fn draw_bitmap_fit(
        &mut self,
        bmp: &ID2D1Bitmap,
        box_x: f32,
        box_y: f32,
        box_w: f32,
        box_h: f32,
        cover: bool,
        align_top: bool,
    ) {
        let sz = unsafe { bmp.GetSize() };
        let (bw, bh) = (sz.width.max(1.0), sz.height.max(1.0));
        if box_w <= 0.0 || box_h <= 0.0 {
            return;
        }
        let scale = if cover {
            (box_w / bw).max(box_h / bh)
        } else {
            (box_w / bw).min(box_h / bh)
        };
        let dw = bw * scale;
        let dh = bh * scale;
        let dx = box_x + (box_w - dw) * 0.5;
        let dy = if align_top {
            box_y
        } else {
            box_y + (box_h - dh) * 0.5
        };
        let _src = D2D_RECT_F {
            left: 0.0,
            top: 0.0,
            right: bw,
            bottom: bh,
        };
        let dst = D2D_RECT_F {
            left: dx,
            top: dy,
            right: dx + dw,
            bottom: dy + dh,
        };
        unsafe {
            self.rt.DrawBitmap(
                bmp,
                Some(&dst as *const windows::Win32::Graphics::Direct2D::Common::D2D_RECT_F),
                1.0,
                D2D1_BITMAP_INTERPOLATION_MODE_LINEAR,
                None,
            );
        }
    }

    pub fn draw_layout(&mut self, layout: &IDWriteTextLayout, x: f32, y: f32, rgb: u32) {
        unsafe {
            self.brush.SetColor(&rgba(rgb, 1.0));
            let b: &ID2D1Brush = &self.brush;
            self.rt
                .DrawTextLayout(Vector2 { x, y }, layout, b, D2D1_DRAW_TEXT_OPTIONS_NONE);
        }
    }

    pub fn clip_push(&self, x: f32, y: f32, w: f32, h: f32) {
        let r = D2D_RECT_F {
            left: x,
            top: y,
            right: x + w,
            bottom: y + h,
        };
        unsafe {
            self.rt
                .PushAxisAlignedClip(&r as *const D2D_RECT_F, D2D1_ANTIALIAS_MODE_ALIASED);
        }
    }

    pub fn clip_pop(&self) {
        unsafe {
            self.rt.PopAxisAlignedClip();
        }
    }
}
