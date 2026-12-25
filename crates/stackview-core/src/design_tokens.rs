//! Shared design tokens.
//!
//! Windows and Android UI layers read these values instead of re-declaring
//! their own palette and scale. The exact tokens should stay consistent with
//! docs/product/design-system.md.

/// Color palette. RGB values are stored as packed u32 for easy platform-neutral
/// use and exact cross-platform checks.
pub mod color {
    pub const PAPER: u32 = 0xF4F0E7;
    pub const PAPER_DEEP: u32 = 0xECE6D8;
    pub const CARD: u32 = 0xFCFAF5;
    pub const RAIL: u32 = 0x191C19;
    pub const RAIL_SOFT: u32 = 0x2A2E29;
    pub const INK: u32 = 0x1F211D;
    pub const MUTED: u32 = 0x73776E;
    pub const FAINT: u32 = 0xA3A69C;
    pub const HAIRLINE: u32 = 0xDED7C8;
    pub const ACCENT: u32 = 0xD95C36;
    pub const ACCENT_DARK: u32 = 0xB54725;
    pub const GREEN: u32 = 0x3D7A59;
    pub const GREEN_SOFT: u32 = 0xE2EDE2;
    pub const AMBER: u32 = 0x9A6A22;
    pub const AMBER_SOFT: u32 = 0xF2E8CF;
    pub const RAIL_TEXT: u32 = 0xF2EEE4;
}

/// Spacing scale in device-independent pixels.
pub mod spacing {
    pub const XS: f32 = 4.0;
    pub const SM: f32 = 8.0;
    pub const MD: f32 = 12.0;
    pub const LG: f32 = 16.0;
    pub const XL: f32 = 24.0;
    pub const XXL: f32 = 32.0;
    pub const X2L: f32 = 40.0;
    pub const X3L: f32 = 44.0;
    pub const X4L: f32 = 48.0;
    pub const X5L: f32 = 64.0;
    pub const RAIL_GAP: f32 = 16.0;
    pub const MAIN_GAP: f32 = 24.0;
}

/// Corner radius scale in DIPs.
pub mod radius {
    pub const XS: f32 = 4.0;
    pub const SM: f32 = 8.0;
    pub const MD: f32 = 12.0;
    pub const LG: f32 = 16.0;
    pub const XL: f32 = 22.0;
    pub const PILL: f32 = 1024.0;
}

/// Typography scale. Font sizes are in DIPs.
pub mod typography {
    pub const DISPLAY: f32 = 34.0;
    pub const LABEL_XS: f32 = 10.0;
    pub const LABEL: f32 = 11.5;
    pub const BODY_SM: f32 = 12.5;
    pub const BODY: f32 = 13.0;
    pub const BODY_LG: f32 = 14.0;
    pub const TITLE_MD: f32 = 16.0;
    pub const TITLE_LG: f32 = 22.0;
    pub const HEADING: f32 = 30.0;
}

/// Motion durations and easing policy.
pub mod motion {
    pub const PRESS: f32 = 100.0;
    pub const HOVER: f32 = 120.0;
    pub const PANEL: f32 = 180.0;
    pub const PAGE_FADE: f32 = 140.0;
    pub const STARTUP_MAX: f32 = 450.0;
    pub const LOAD: f32 = 260.0;
    pub const STABILITY: f32 = 140.0;
    pub const SLIDE: f32 = 1200.0;
    pub const IDLE_WARN: f32 = 3000.0;
    pub const TOOLTIP: f32 = 200.0;
    pub const PEEK_DELAY: f32 = 320.0;
    pub const FOCUS: f32 = 500.0;
}

/// Component geometry.
pub mod component {
    pub const COVER_RATIO: f32 = 3.0 / 4.0;
    pub const TOUCH_MIN: f32 = 44.0;
    pub const KEYBOARD_HIT_MIN: f32 = 24.0;
    pub const RAIL_WIDTH: f32 = 232.0;
    pub const RAIL_WIDTH_NARROW: f32 = 212.0;
    pub const READER_MAX_WIDTH: f32 = 840.0;
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn palette_has_the_expected_anchors() {
        assert_eq!(color::PAPER, 0xF4F0E7);
        assert_eq!(color::RAIL, 0x191C19);
        assert_eq!(color::ACCENT, 0xD95C36);
        assert_eq!(color::GREEN, 0x3D7A59);
    }

    #[test]
    #[allow(clippy::assertions_on_constants)]
    fn spacing_and_type_scales_are_ascending() {
        assert!(spacing::XS <= spacing::SM && spacing::SM <= spacing::MD);
        assert!(spacing::MD <= spacing::LG && spacing::LG <= spacing::XL);
        assert!(typography::LABEL_XS < typography::BODY);
        assert!(typography::BODY < typography::TITLE_MD);
        assert!(typography::TITLE_MD < typography::TITLE_LG);
        assert!(typography::TITLE_LG < typography::HEADING);
    }
}

/// Semantic M1 tokens. Values mirror docs/product/design-system.md.
pub mod semantic {
    pub mod light {
        pub const BG_CANVAS: u32 = 0xF4F0E7;
        pub const BG_SURFACE: u32 = 0xFCFAF5;
        pub const BG_SUNKEN: u32 = 0xECE6D8;
        pub const BG_SLOT: u32 = 0xECE5D7;
        pub const BG_RAIL: u32 = 0x191C19;
        pub const BG_RAIL_RAISED: u32 = 0x2A2E29;
        pub const BG_SELECTED: u32 = 0xF8E7DE;
        pub const BORDER_SUBTLE: u32 = 0xDED7C8;
        pub const BORDER_CONTROL: u32 = 0x7F8479;
        pub const BORDER_ON_RAIL: u32 = 0x343A33;
        pub const TEXT_PRIMARY: u32 = 0x1F211D;
        pub const TEXT_STRONG: u32 = 0x191C19;
        pub const TEXT_SECONDARY: u32 = 0x555A52;
        pub const TEXT_TERTIARY: u32 = 0x636860;
        pub const TEXT_DISABLED: u32 = 0x8A8E83;
        pub const TEXT_ON_RAIL: u32 = 0xF2EEE4;
        pub const TEXT_ON_RAIL_MUTED: u32 = 0x9DA397;
        pub const TEXT_ON_ACCENT: u32 = 0xFCFAF5;
        pub const ACCENT_DEFAULT: u32 = 0xD95C36;
        pub const ACCENT_TEXT: u32 = 0xAD4321;
        pub const ACTION_PRIMARY_BG: u32 = 0xB54725;
        pub const ACTION_PRIMARY_BG_HOVER: u32 = 0xA13D1F;
        pub const ACTION_PRIMARY_BG_PRESSED: u32 = 0x8F351C;
        pub const ACTION_SECONDARY_BG: u32 = 0xFCFAF5;
        pub const ACTION_SECONDARY_BORDER: u32 = 0x7F8479;
        pub const ACTION_DANGER_BG: u32 = 0xA33A22;
        pub const FOCUS_RING: u32 = 0xAD4321;
        pub const FOCUS_RING_ON_DARK: u32 = 0xF5BC6A;
        pub const STATUS_SUCCESS_FG: u32 = 0x2F6548;
        pub const STATUS_SUCCESS_BG: u32 = 0xE2EDE2;
        pub const STATUS_SUCCESS_SOLID: u32 = 0x3D7A59;
        pub const STATUS_WARNING_FG: u32 = 0x7C5419;
        pub const STATUS_WARNING_BG: u32 = 0xF2E8CF;
        pub const STATUS_WARNING_SOLID: u32 = 0x9A6A22;
        pub const STATUS_DANGER_FG: u32 = 0xA33A22;
        pub const STATUS_DANGER_BG: u32 = 0xF7E2DA;
        pub const STATUS_DANGER_SOLID: u32 = 0xA33A22;
        pub const READER_BG_PAPER: u32 = 0xF4F0E7;
        pub const READER_BG_INK: u32 = 0x121412;
        pub const READER_BG_BLACK: u32 = 0x000000;
        pub const READER_BG_WHITE: u32 = 0xFFFFFF;
        pub const READER_CHROME_FG: u32 = 0xF2EEE4;
        pub const READER_CHROME_MUTED: u32 = 0xB5B7AC;
        pub const READER_PROGRESS_FILL: u32 = 0xF5BC6A;
        pub const READER_PLACEHOLDER_LIGHT: u32 = 0xECE6D8;
        pub const READER_PLACEHOLDER_DARK: u32 = 0x242824;
    }

    pub mod dark {
        pub const BG_CANVAS: u32 = 0x121412;
        pub const BG_SURFACE: u32 = 0x1B1D1A;
        pub const BG_RAIL_RAISED: u32 = 0x1F221E;
        pub const BG_SELECTED: u32 = 0x342720;
        pub const BORDER_SUBTLE: u32 = 0x2E332C;
        pub const BORDER_CONTROL: u32 = 0x6B7265;
        pub const TEXT_PRIMARY: u32 = 0xF2EEE4;
        pub const TEXT_STRONG: u32 = 0xFCFAF5;
        pub const TEXT_SECONDARY: u32 = 0xB5B7AC;
        pub const TEXT_TERTIARY: u32 = 0x93978B;
        pub const TEXT_ON_RAIL: u32 = 0xF2EEE4;
        pub const TEXT_ON_RAIL_MUTED: u32 = 0x9DA397;
        pub const TEXT_ON_ACCENT: u32 = 0x121412;
        pub const ACCENT_DEFAULT: u32 = 0xE8734E;
        pub const ACCENT_TEXT: u32 = 0xF08763;
        pub const ACTION_PRIMARY_BG: u32 = 0xE8734E;
        pub const FOCUS_RING: u32 = 0xF5BC6A;
        pub const STATUS_SUCCESS_FG: u32 = 0x8ED0A8;
        pub const STATUS_SUCCESS_BG: u32 = 0x1D2F24;
        pub const STATUS_WARNING_FG: u32 = 0xEFC078;
        pub const STATUS_WARNING_BG: u32 = 0x342A18;
        pub const STATUS_DANGER_FG: u32 = 0xF49B86;
        pub const STATUS_DANGER_BG: u32 = 0x3B211B;
        pub const READER_BG_INK: u32 = 0x121412;
        pub const READER_BG_BLACK: u32 = 0x000000;
        pub const READER_BG_WHITE: u32 = 0xFFFFFF;
        pub const READER_PROGRESS_FILL: u32 = 0xF5BC6A;
    }

    pub mod hc_light {
        pub const BG_CANVAS: u32 = 0xFFFFFF;
        pub const BG_SURFACE: u32 = 0xFFFFFF;
        pub const TEXT_PRIMARY: u32 = 0x000000;
        pub const TEXT_STRONG: u32 = 0x000000;
        pub const ACCENT_DEFAULT: u32 = 0x8F260A;
        pub const ACCENT_TEXT: u32 = 0x8F260A;
        pub const ACTION_PRIMARY_BG: u32 = 0x8F260A;
        pub const TEXT_ON_ACCENT: u32 = 0xFFFFFF;
        pub const FOCUS_RING: u32 = 0x000000;
        pub const BORDER_CONTROL: u32 = 0x000000;
    }

    pub mod hc_dark {
        pub const BG_CANVAS: u32 = 0x000000;
        pub const BG_SURFACE: u32 = 0x000000;
        pub const TEXT_PRIMARY: u32 = 0xFFFFFF;
        pub const TEXT_STRONG: u32 = 0xFFFFFF;
        pub const ACCENT_DEFAULT: u32 = 0xFFD24A;
        pub const ACCENT_TEXT: u32 = 0xFFD24A;
        pub const ACTION_PRIMARY_BG: u32 = 0xFFD24A;
        pub const TEXT_ON_ACCENT: u32 = 0x000000;
        pub const FOCUS_RING: u32 = 0xFFD24A;
        pub const BORDER_CONTROL: u32 = 0xFFFFFF;
    }
}

/// WCAG 2.x relative luminance for an sRGB hex color.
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

/// WCAG contrast ratio (larger / smaller + 1).
pub fn contrast_ratio(a: u32, b: u32) -> f64 {
    let la = relative_luminance(a);
    let lb = relative_luminance(b);
    (la.max(lb) + 0.05) / (la.min(lb) + 0.05)
}

#[cfg(test)]
mod contrast_tests {
    use super::*;
    use semantic::dark as d;
    use semantic::hc_dark as hd;
    use semantic::hc_light as hl;
    use semantic::light as l;

    fn at_least(a: u32, b: u32, minimum: f64, label: &str) {
        let ratio = contrast_ratio(a, b);
        assert!(ratio >= minimum, "{label}: {ratio:.2}:1 < {minimum}:1");
    }

    #[test]
    fn light_semantic_tokens_meet_contrast_targets() {
        at_least(l::TEXT_PRIMARY, l::BG_CANVAS, 4.5, "light primary/canvas");
        at_least(l::TEXT_PRIMARY, l::BG_SURFACE, 4.5, "light primary/surface");
        at_least(
            l::TEXT_SECONDARY,
            l::BG_CANVAS,
            4.5,
            "light secondary/canvas",
        );
        at_least(
            l::TEXT_SECONDARY,
            l::BG_SURFACE,
            4.5,
            "light secondary/surface",
        );
        at_least(l::TEXT_TERTIARY, l::BG_CANVAS, 4.5, "light tertiary/canvas");
        at_least(
            l::ACCENT_TEXT,
            l::BG_CANVAS,
            4.5,
            "light accent text/canvas",
        );
        at_least(
            l::TEXT_ON_ACCENT,
            l::ACTION_PRIMARY_BG,
            4.5,
            "light on-accent/primary",
        );
        at_least(l::TEXT_ON_RAIL, l::BG_RAIL, 4.5, "light on-rail/rail");
        at_least(
            l::TEXT_ON_RAIL_MUTED,
            l::BG_RAIL,
            4.5,
            "light on-rail muted/rail",
        );
        at_least(
            l::STATUS_SUCCESS_FG,
            l::STATUS_SUCCESS_BG,
            4.5,
            "success fg/bg",
        );
        at_least(
            l::STATUS_WARNING_FG,
            l::STATUS_WARNING_BG,
            4.5,
            "warning fg/bg",
        );
        at_least(
            l::STATUS_DANGER_FG,
            l::STATUS_DANGER_BG,
            4.5,
            "danger fg/bg",
        );
        at_least(
            l::ACCENT_DEFAULT,
            l::BG_CANVAS,
            3.0,
            "accent graphics/canvas",
        );
        at_least(
            l::BORDER_CONTROL,
            l::BG_CANVAS,
            3.0,
            "control border/canvas",
        );
        at_least(l::FOCUS_RING, l::BG_CANVAS, 3.0, "focus ring/canvas");
    }

    #[test]
    fn dark_and_high_contrast_tokens_meet_targets() {
        at_least(d::TEXT_PRIMARY, d::BG_CANVAS, 4.5, "dark primary/canvas");
        at_least(
            d::TEXT_SECONDARY,
            d::BG_CANVAS,
            4.5,
            "dark secondary/canvas",
        );
        at_least(
            d::TEXT_ON_ACCENT,
            d::ACTION_PRIMARY_BG,
            4.5,
            "dark on-accent/primary",
        );
        at_least(d::ACCENT_TEXT, d::BG_CANVAS, 4.5, "dark accent text/canvas");
        at_least(
            hl::TEXT_PRIMARY,
            hl::BG_CANVAS,
            7.0,
            "HC light primary/canvas",
        );
        at_least(
            hl::TEXT_ON_ACCENT,
            hl::ACTION_PRIMARY_BG,
            4.5,
            "HC light primary button",
        );
        at_least(
            hd::TEXT_PRIMARY,
            hd::BG_CANVAS,
            7.0,
            "HC dark primary/canvas",
        );
        at_least(
            hd::TEXT_ON_ACCENT,
            hd::ACTION_PRIMARY_BG,
            4.5,
            "HC dark primary button",
        );
    }
}
