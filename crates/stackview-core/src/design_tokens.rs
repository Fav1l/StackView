// GENERATED FILE — do not edit by hand.
// Source: design/tokens.json · generator: tools/gen_design_tokens.py
//! Shared design tokens consumed by the Win32/Direct2D shell and Rust tooling.

pub mod color {
    pub const CANVAS: u32 = 0xF7F7F7;
    pub const SURFACE: u32 = 0xFFFFFF;
    pub const SURFACE_ALT: u32 = 0xFCFCFC;
    pub const PANEL: u32 = 0xF1F0EC;
    pub const PANEL_STRONG: u32 = 0xE9E7E1;
    pub const HAIRLINE: u32 = 0xE5E4E0;
    pub const LINE_STRONG: u32 = 0xD0CDC6;
    pub const INK: u32 = 0x1F211D;
    pub const INK_STRONG: u32 = 0x141614;
    pub const MUTED: u32 = 0x555A52;
    pub const FAINT: u32 = 0x6B6F66;
    pub const ACCENT: u32 = 0xD95C36;
    pub const ACCENT_TEXT: u32 = 0xB54725;
    pub const ACTION: u32 = 0xB54725;
    pub const ON_ACTION: u32 = 0xFCFAF5;
    pub const ACCENT_SOFT: u32 = 0xF7EDE9;
    pub const INK_SOFT: u32 = 0xECEBE6;
    pub const SUCCESS: u32 = 0x2F6548;
    pub const SUCCESS_BG: u32 = 0xE2EDE2;
    pub const WARNING: u32 = 0x7C5419;
    pub const WARNING_BG: u32 = 0xF2E8CF;
    pub const DANGER: u32 = 0xA33A22;
    pub const DANGER_BG: u32 = 0xF7E2DA;
    pub const NIGHT: u32 = 0x121412;
    pub const NIGHT_SURFACE: u32 = 0x1E211D;
    pub const NIGHT_INK: u32 = 0xF2EEE4;
    pub const NIGHT_MUTED: u32 = 0xA6AA9F;
    pub const NIGHT_ACCENT: u32 = 0xE8734E;
    pub const NIGHT_HAIRLINE: u32 = 0x343A33;
    pub const READER_PAPER: u32 = 0xF6F5F3;
    pub const READER_INK: u32 = 0x3A3938;
    pub const READER_MUTED: u32 = 0x76736F;
    pub const READER_RULE: u32 = 0xDDDAD4;
    pub const PAPER_WARM: u32 = 0xF2E9D8;
    pub const PAPER_SAND: u32 = 0xEBE4D8;
    pub const PAPER_GREEN: u32 = 0xE2EBE3;
    pub const PAPER_GREY: u32 = 0xE8E9EB;
    pub const COVER1: u32 = 0x8C4B36;
    pub const COVER2: u32 = 0x2F5B55;
    pub const COVER3: u32 = 0x3B4C66;
    pub const COVER4: u32 = 0x775D46;
    pub const COVER5: u32 = 0x594C69;
    pub const COVER6: u32 = 0x41584A;
    pub const FOCUS_RING: u32 = 0x3577F6;
    pub const SCRIM: u32 = 0x99131318;
}

pub mod type_scale {
    pub const MASTHEAD_SIZE: f32 = 28.0;
    pub const MASTHEAD_LINE: f32 = 34.0;
    pub const DISPLAY_SIZE: f32 = 32.0;
    pub const DISPLAY_LINE: f32 = 38.0;
    pub const PAGE_TITLE_SIZE: f32 = 24.0;
    pub const PAGE_TITLE_LINE: f32 = 30.0;
    pub const SECTION_TITLE_SIZE: f32 = 18.0;
    pub const SECTION_TITLE_LINE: f32 = 24.0;
    pub const ITEM_TITLE_SIZE: f32 = 15.0;
    pub const ITEM_TITLE_LINE: f32 = 21.0;
    pub const BODY_SIZE: f32 = 14.0;
    pub const BODY_LINE: f32 = 21.0;
    pub const BODY_STRONG_SIZE: f32 = 15.0;
    pub const BODY_STRONG_LINE: f32 = 22.0;
    pub const META_SIZE: f32 = 12.0;
    pub const META_LINE: f32 = 17.0;
    pub const LABEL_SIZE: f32 = 11.0;
    pub const LABEL_LINE: f32 = 15.0;
}

pub mod space {
    pub const XS: f32 = 4.0;
    pub const SM: f32 = 8.0;
    pub const MD: f32 = 12.0;
    pub const LG: f32 = 16.0;
    pub const XL: f32 = 20.0;
    pub const XXL: f32 = 24.0;
    pub const X3L: f32 = 32.0;
    pub const X4L: f32 = 40.0;
    pub const X5L: f32 = 48.0;
    pub const X6L: f32 = 64.0;
}

pub mod radius {
    pub const XS: f32 = 4.0;
    pub const SM: f32 = 10.0;
    pub const MD: f32 = 14.0;
    pub const LG: f32 = 20.0;
    pub const PILL: f32 = 999.0;
}

pub mod motion_ms {
    pub const PRESS: u32 = 100;
    pub const QUICK: u32 = 160;
    pub const CHROME: u32 = 200;
    pub const LIST: u32 = 220;
    pub const PANEL: u32 = 300;
}

pub mod size {
    pub const COVER_RATIO: f32 = 0.75;
    pub const ICON: f32 = 24.0;
    pub const ICON_SMALL: f32 = 18.0;
    pub const TOUCH: f32 = 48.0;
    pub const TOUCH_MIN: f32 = 44.0;
    pub const GUTTER: f32 = 20.0;
    pub const HAIRLINE: f32 = 1.0;
    pub const ACCENT_BAR: f32 = 2.0;
}

/// WCAG relative luminance for a 0xRRGGBB color.
pub fn relative_luminance(rgb: u32) -> f64 {
    fn channel(value: u32) -> f64 {
        let c = value as f64 / 255.0;
        if c <= 0.04045 {
            c / 12.92
        } else {
            ((c + 0.055) / 1.055).powf(2.4)
        }
    }
    let r = channel((rgb >> 16) & 0xFF);
    let g = channel((rgb >> 8) & 0xFF);
    let b = channel(rgb & 0xFF);
    0.2126 * r + 0.7152 * g + 0.0722 * b
}

/// WCAG contrast ratio between two 0xRRGGBB colors.
pub fn contrast_ratio(a: u32, b: u32) -> f64 {
    let la = relative_luminance(a);
    let lb = relative_luminance(b);
    (la.max(lb) + 0.05) / (la.min(lb) + 0.05)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn aa_on_light(fg: u32, bg: u32, min: f64) {
        let r = contrast_ratio(fg, bg);
        assert!(r >= min, "contrast {r:.2} < {min}");
    }

    #[test]
    fn v2_anchor_colors_match_contract() {
        assert_eq!(color::CANVAS, 0xF7F7F7);
        assert_eq!(color::READER_PAPER, 0xF6F5F3);
        assert_eq!(color::READER_INK, 0x3A3938);
        assert_eq!(color::ACTION, 0xB54725);
    }

    #[test]
    fn v2_text_contrast_meets_wcag_aa() {
        aa_on_light(color::INK, color::CANVAS, 4.5);
        aa_on_light(color::MUTED, color::CANVAS, 4.5);
        aa_on_light(color::FAINT, color::CANVAS, 4.5);
        aa_on_light(color::ACCENT_TEXT, color::CANVAS, 4.5);
        aa_on_light(color::ON_ACTION, color::ACTION, 4.5);
        aa_on_light(color::READER_INK, color::READER_PAPER, 4.5);
        aa_on_light(color::SUCCESS, color::CANVAS, 4.5);
        aa_on_light(color::WARNING, color::CANVAS, 4.5);
        aa_on_light(color::DANGER, color::CANVAS, 4.5);
    }

    #[test]
    fn v2_scale_is_ordered() {
        // const assertions: checked at compile time (clippy assertions_on_constants).
        const {
            assert!(space::XS < space::SM);
            assert!(space::SM < space::MD);
            assert!(space::MD < space::LG);
            assert!(type_scale::LABEL_SIZE < type_scale::BODY_SIZE);
            assert!(type_scale::BODY_SIZE < type_scale::ITEM_TITLE_SIZE);
            assert!(type_scale::SECTION_TITLE_SIZE < type_scale::PAGE_TITLE_SIZE);
        }
    }
}
