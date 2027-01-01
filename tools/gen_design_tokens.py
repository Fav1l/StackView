#!/usr/bin/env python3
"""Generate Compose and Rust design tokens from design/tokens.json.

Usage:
  python tools/gen_design_tokens.py          # write generated files
  python tools/gen_design_tokens.py --check  # fail when generated files drift
"""

import argparse
import json
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
TOKENS = ROOT / "design" / "tokens.json"
KOTLIN_OUT = ROOT / "apps/android/app/src/main/kotlin/app/stackview/reader/ui/theme/Tokens.kt"
RUST_OUT = ROOT / "crates/stackview-core/src/design_tokens.rs"


def pascal(name: str) -> str:
    parts = []
    buf = ""
    for ch in name:
        if ch in "-_ ":
            if buf:
                parts.append(buf)
                buf = ""
        elif ch.isupper() and buf:
            parts.append(buf)
            buf = ch
        else:
            buf += ch
    if buf:
        parts.append(buf)
    return "".join(p[0].upper() + p[1:] for p in parts if p)


def upper_snake(name: str) -> str:
    out = []
    for i, ch in enumerate(name):
        if ch.isupper() and i and (not name[i - 1].isupper()):
            out.append("_")
        if ch in "-_ ":
            out.append("_")
        else:
            out.append(ch.upper())
    return "".join(out)


def num(v) -> str:
    f = float(v)
    s = f"{f:.4f}".rstrip("0").rstrip(".")
    if s in ("", "-0"):
        s = "0"
    if "." not in s:
        s += ".0"
    return s


def kotlin(data: dict) -> str:
    lines = [
        "// GENERATED FILE — do not edit by hand.",
        "// Source: design/tokens.json · generator: tools/gen_design_tokens.py",
        "package app.stackview.reader.ui.theme",
        "",
        "import androidx.compose.ui.graphics.Color",
        "import androidx.compose.ui.unit.dp",
        "import androidx.compose.ui.unit.sp",
        "",
        "object SvTokens {",
        "    object Colors {",
    ]
    for k, v in data["color"].items():
        lines.append(f'        val {pascal(k)} = Color(0xFF{v.lstrip("#").upper()})')
    lines.append("    }")
    lines.append("    object Type {")
    for k, (size, height) in data["type"].items():
        n = pascal(k)
        lines.append(f"        val {n}Size = {num(size)}.sp")
        lines.append(f"        val {n}Line = {num(height)}.sp")
    lines.append("    }")
    lines.append("    object Space {")
    for k, v in data["space"].items():
        lines.append(f"        val {pascal(k)} = {num(v)}.dp")
    lines.append("    }")
    lines.append("    object Radius {")
    for k, v in data["radius"].items():
        lines.append(f"        val {pascal(k)} = {num(v)}.dp")
    lines.append("    }")
    lines.append("    object Motion {")
    for k, v in data["motion"].items():
        lines.append(f"        const val {pascal(k)} = {int(v)}")
    lines.append("    }")
    lines.append("    object Size {")
    for k, v in data["size"].items():
        if k == "coverRatio":
            lines.append(f"        const val {pascal(k)} = {num(v)}f")
        else:
            lines.append(f"        val {pascal(k)} = {num(v)}.dp")
    lines.append("    }")
    lines.append("}")
    return "\n".join(lines) + "\n"


def rust(data: dict) -> str:
    lines = [
        "// GENERATED FILE — do not edit by hand.",
        "// Source: design/tokens.json · generator: tools/gen_design_tokens.py",
        "//! Shared design tokens consumed by the Win32/Direct2D shell and Rust tooling.",
        "",
        "pub mod color {",
    ]
    for k, v in data["color"].items():
        lines.append(f"    pub const {upper_snake(k)}: u32 = 0x{v.lstrip('#').upper()};")
    lines.append("}")
    lines.append("")
    lines.append("pub mod type_scale {")
    for k, (size, height) in data["type"].items():
        lines.append(f"    pub const {upper_snake(k)}_SIZE: f32 = {num(size)};")
        lines.append(f"    pub const {upper_snake(k)}_LINE: f32 = {num(height)};")
    lines.append("}")
    lines.append("")
    lines.append("pub mod space {")
    for k, v in data["space"].items():
        lines.append(f"    pub const {upper_snake(k)}: f32 = {num(v)};")
    lines.append("}")
    lines.append("")
    lines.append("pub mod radius {")
    for k, v in data["radius"].items():
        lines.append(f"    pub const {upper_snake(k)}: f32 = {num(v)};")
    lines.append("}")
    lines.append("")
    lines.append("pub mod motion_ms {")
    for k, v in data["motion"].items():
        lines.append(f"    pub const {upper_snake(k)}: u32 = {int(v)};")
    lines.append("}")
    lines.append("")
    lines.append("pub mod size {")
    for k, v in data["size"].items():
        lines.append(f"    pub const {upper_snake(k)}: f32 = {num(v)};")
    lines.append("}")
    lines.append("")
    lines.extend(
        [
            "/// WCAG relative luminance for a 0xRRGGBB color.",
            "pub fn relative_luminance(rgb: u32) -> f64 {",
            "    fn channel(value: u32) -> f64 {",
            "        let c = value as f64 / 255.0;",
            "        if c <= 0.04045 {",
            "            c / 12.92",
            "        } else {",
            "            ((c + 0.055) / 1.055).powf(2.4)",
            "        }",
            "    }",
            "    let r = channel((rgb >> 16) & 0xFF);",
            "    let g = channel((rgb >> 8) & 0xFF);",
            "    let b = channel(rgb & 0xFF);",
            "    0.2126 * r + 0.7152 * g + 0.0722 * b",
            "}",
            "",
            "/// WCAG contrast ratio between two 0xRRGGBB colors.",
            "pub fn contrast_ratio(a: u32, b: u32) -> f64 {",
            "    let la = relative_luminance(a);",
            "    let lb = relative_luminance(b);",
            "    (la.max(lb) + 0.05) / (la.min(lb) + 0.05)",
            "}",
            "",
            "#[cfg(test)]",
            "mod tests {",
            "    use super::*;",
            "",
            "    fn aa_on_light(fg: u32, bg: u32, min: f64) {",
            '        let r = contrast_ratio(fg, bg);',
            '        assert!(r >= min, "contrast {r:.2} < {min}");',
            "    }",
            "",
            "    #[test]",
            "    fn v2_anchor_colors_match_contract() {",
            "        assert_eq!(color::CANVAS, 0xF7F7F7);",
            "        assert_eq!(color::READER_PAPER, 0xF6F5F3);",
            "        assert_eq!(color::READER_INK, 0x3A3938);",
            "        assert_eq!(color::ACTION, 0xB54725);",
            "    }",
            "",
            "    #[test]",
            "    fn v2_text_contrast_meets_wcag_aa() {",
            "        aa_on_light(color::INK, color::CANVAS, 4.5);",
            "        aa_on_light(color::MUTED, color::CANVAS, 4.5);",
            "        aa_on_light(color::FAINT, color::CANVAS, 4.5);",
            "        aa_on_light(color::ACCENT_TEXT, color::CANVAS, 4.5);",
            "        aa_on_light(color::ON_ACTION, color::ACTION, 4.5);",
            "        aa_on_light(color::READER_INK, color::READER_PAPER, 4.5);",
            "        aa_on_light(color::SUCCESS, color::CANVAS, 4.5);",
            "        aa_on_light(color::WARNING, color::CANVAS, 4.5);",
            "        aa_on_light(color::DANGER, color::CANVAS, 4.5);",
            "    }",
            "",
            "    #[test]",
            "    fn v2_scale_is_ordered() {",
            "        // const assertions: checked at compile time (clippy assertions_on_constants).",
            "        const {",
            "            assert!(space::XS < space::SM);",
            "            assert!(space::SM < space::MD);",
            "            assert!(space::MD < space::LG);",
            "            assert!(type_scale::LABEL_SIZE < type_scale::BODY_SIZE);",
            "            assert!(type_scale::BODY_SIZE < type_scale::ITEM_TITLE_SIZE);",
            "            assert!(type_scale::SECTION_TITLE_SIZE < type_scale::PAGE_TITLE_SIZE);",
            "        }",
            "    }",
            "}",
        ]
    )
    return "\n".join(lines) + "\n"


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--check", action="store_true")
    args = ap.parse_args()
    data = json.loads(TOKENS.read_text(encoding="utf-8"))
    outputs = {
        KOTLIN_OUT: kotlin(data),
        RUST_OUT: rust(data),
    }
    drift = []
    for path, text in outputs.items():
        if args.check:
            current = path.read_text(encoding="utf-8") if path.exists() else ""
            if current != text:
                drift.append(str(path.relative_to(ROOT)))
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(text, encoding="utf-8", newline="\n")
    if args.check and drift:
        print("design token drift: " + ", ".join(drift))
        return 1
    print("design tokens " + ("up to date" if args.check else "written"))
    return 0


if __name__ == "__main__":
    sys.exit(main())
