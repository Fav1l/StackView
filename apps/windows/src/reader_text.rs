//! Formal Windows novel reader (50% Text): DirectWrite IDWriteTextLayout, char_offset truth.

use stackview_core::domain::{BookRecord, ChapterMeta, Locator, ProgressRecord};
use std::collections::{HashMap, HashSet};
use std::time::Instant;
use windows::Win32::Graphics::DirectWrite::*;
use windows::core::PCWSTR;

use crate::ui_draw::*;

pub fn page_index_for_char_offset(starts: &[u32], offset: u32) -> usize {
    if starts.is_empty() {
        return 0;
    }
    let mut lo = 0usize;
    let mut hi = starts.len();
    while lo < hi {
        let mid = (lo + hi) / 2;
        if starts[mid] <= offset {
            lo = mid + 1;
        } else {
            hi = mid;
        }
    }
    lo.saturating_sub(1).min(starts.len() - 1)
}

/// Build UTF-16 layout string and per-code-unit source char-offset table.
pub fn build_u16_map(items: &[(char, u32)]) -> (Vec<u16>, Vec<u32>) {
    let mut u16s = Vec::with_capacity(items.len());
    let mut map = Vec::with_capacity(items.len());
    for &(ch, src) in items {
        let mut buf = [0u16; 2];
        let enc = ch.encode_utf16(&mut buf);
        for &u in enc.iter() {
            u16s.push(u);
            map.push(src);
        }
    }
    (u16s, map)
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct TextStyleCfg {
    pub font_size: f32, // DIP size ~ 18
    pub line_mult: f32, // 1.8 default
    pub indent: bool,
    pub family_idx: u8, // 0 = LXGW WenKai, 1 = SimSun, 2 = Microsoft YaHei
    pub night: bool,
    pub paper_idx: u8, // 0 纸白, 1 米灰, 2 护眼绿
}

impl Default for TextStyleCfg {
    fn default() -> Self {
        Self {
            font_size: 18.0,
            line_mult: 1.8,
            indent: true,
            // 2026-12-25 user decision: default = system font; WenKai is optional (index 0).
            family_idx: 2,
            night: false,
            paper_idx: 0,
        }
    }
}

impl TextStyleCfg {
    #[allow(clippy::wrong_self_convention)]
    pub fn to_json(&self) -> serde_json::Value {
        serde_json::json!({
            "fontSize": self.font_size,
            "lineMult": self.line_mult,
            "indent": self.indent,
            "family": self.family_idx,
            "night": self.night,
            "paper": self.paper_idx,
        })
    }

    pub fn from_json(v: &serde_json::Value) -> Self {
        let mut s = Self::default();
        if let Some(n) = v.get("fontSize").and_then(|x| x.as_f64()) {
            s.font_size = (n as f32).clamp(14.0, 28.0);
        }
        if let Some(n) = v.get("lineMult").and_then(|x| x.as_f64()) {
            s.line_mult = (n as f32).clamp(1.3, 2.5);
        }
        if let Some(b) = v.get("indent").and_then(|x| x.as_bool()) {
            s.indent = b;
        }
        if let Some(n) = v.get("family").and_then(|x| x.as_u64()) {
            s.family_idx = (n as u8).min(2);
        }
        if let Some(b) = v.get("night").and_then(|x| x.as_bool()) {
            s.night = b;
        }
        if let Some(n) = v.get("paper").and_then(|x| x.as_u64()) {
            s.paper_idx = (n as u8).min(2);
        }
        s
    }

    pub fn colors(&self) -> (u32, u32, u32) {
        if self.night {
            return (NIGHT_BG, NIGHT_FG, 0xE8734E);
        }
        match self.paper_idx {
            1 => (0xE6DED5, 0x524F4C, 0xB54A26),
            2 => (0xCCDBBF, 0x323B32, 0xA84422),
            _ => (PAPER_BG, 0x3A3938, 0xD95C36),
        }
    }
}

pub struct TextPageInfo {
    pub start_u16: u32,
    pub end_u16: u32,
    pub start_char: u32,
    pub body_offset_y: f32,
}

pub struct PaginatedChapter {
    pub body_layout: IDWriteTextLayout,
    pub pages: Vec<TextPageInfo>,
    pub header_h: f32,
    pub line_count: usize,
}

fn clean_heading(s: &str) -> String {
    s.trim().trim_start_matches('#').trim().to_string()
}

#[allow(clippy::needless_range_loop)]
pub fn build_paginated_chapter(
    dwrite: &IDWriteFactory,
    chapter_title: &str,
    body: &str,
    chapter_no: usize,
    total_ch: usize,
    style: &TextStyleCfg,
    wenkai_family: &str,
    wenkai_collection: Option<&IDWriteFontCollection>,
    max_w_dip: f32,
    body_h_dip: f32,
) -> Result<PaginatedChapter, String> {
    unsafe {
        let mut body_items: Vec<(char, u32)> = Vec::new();
        let raw_lines: Vec<&str> = body.split('\n').collect();
        let mut cursor_char: u32 = 0;
        let mut line_starts = Vec::new();
        for piece in &raw_lines {
            line_starts.push(cursor_char);
            cursor_char += piece.chars().count() as u32 + 1;
        }
        let first_nonblank = raw_lines.iter().position(|l| !l.trim().is_empty());
        let skip_first = match first_nonblank {
            Some(idx) => clean_heading(raw_lines[idx]) == clean_heading(chapter_title),
            None => false,
        };
        let _ = chapter_no;
        let _ = total_ch;
        for (idx, piece) in raw_lines.iter().enumerate() {
            if piece.trim().is_empty() {
                continue;
            }
            if Some(idx) == first_nonblank && skip_first {
                continue;
            }
            let base = line_starts[idx];
            if style.indent {
                body_items.push(('\u{3000}', base));
                body_items.push(('\u{3000}', base));
            }
            for (off, ch) in piece.chars().enumerate() {
                body_items.push((ch, base + off as u32));
            }
            body_items.push(('\n', base + piece.chars().count() as u32));
        }
        if body_items.is_empty() {
            body_items.push(('\n', 0));
        }
        let (u16s, u16_map) = build_u16_map(&body_items);

        let wenkai_name_w: Vec<u16> = wenkai_family
            .encode_utf16()
            .chain(std::iter::once(0))
            .collect();
        let (family_w, col_param): (Vec<u16>, Option<&IDWriteFontCollection>) =
            match style.family_idx {
                0 => (wenkai_name_w, wenkai_collection),
                1 => (
                    "SimSun".encode_utf16().chain(std::iter::once(0)).collect(),
                    None,
                ),
                _ => (
                    "Microsoft YaHei"
                        .encode_utf16()
                        .chain(std::iter::once(0))
                        .collect(),
                    None,
                ),
            };
        let fmt = dwrite
            .CreateTextFormat(
                PCWSTR(family_w.as_ptr()),
                col_param,
                DWRITE_FONT_WEIGHT_NORMAL,
                DWRITE_FONT_STYLE_NORMAL,
                DWRITE_FONT_STRETCH_NORMAL,
                style.font_size,
                windows::core::w!("zh-CN"),
            )
            .map_err(|e| e.to_string())?;
        let line_h = style.font_size * style.line_mult;
        fmt.SetLineSpacing(DWRITE_LINE_SPACING_METHOD_UNIFORM, line_h, line_h * 0.8)
            .map_err(|e| e.to_string())?;
        fmt.SetWordWrapping(DWRITE_WORD_WRAPPING_WRAP)
            .map_err(|e| e.to_string())?;
        fmt.SetParagraphAlignment(DWRITE_PARAGRAPH_ALIGNMENT_NEAR)
            .map_err(|e| e.to_string())?;

        let layout = dwrite
            .CreateTextLayout(&u16s, &fmt, max_w_dip, 200000.0)
            .map_err(|e| e.to_string())?;
        let mut tm: DWRITE_TEXT_METRICS = std::mem::zeroed();
        layout.GetMetrics(&mut tm).map_err(|e| e.to_string())?;
        let lc = tm.lineCount.max(1) as usize;
        let mut metrics = vec![std::mem::zeroed::<DWRITE_LINE_METRICS>(); lc];
        let mut actual: u32 = 0;
        layout
            .GetLineMetrics(Some(&mut metrics[..]), &mut actual)
            .map_err(|e| e.to_string())?;
        let nlines = (actual as usize).min(metrics.len()).max(1);

        let mut line_pos: Vec<u32> = Vec::with_capacity(nlines);
        let mut line_tops: Vec<f32> = Vec::with_capacity(nlines);
        let mut line_heights: Vec<f32> = Vec::with_capacity(nlines);
        let mut pos: u32 = 0;
        let mut acc_top = tm.top;
        for i in 0..nlines {
            let m = &metrics[i];
            line_pos.push(pos);
            line_tops.push(acc_top);
            let lh = if m.height > 0.0 {
                m.height
            } else {
                style.font_size * style.line_mult
            };
            line_heights.push(lh);
            acc_top += lh;
            pos += m.length.max(1);
        }

        let header_h = style.font_size * 4.3;
        let budget0 = (body_h_dip - header_h).max(60.0);
        let budget_rest = body_h_dip.max(60.0);

        let mut pages = Vec::new();
        let mut start_li = 0usize;
        let mut cur_top_base = line_tops[0];
        let mut budget = budget0;
        for i in 0..nlines {
            let bottom_rel = (line_tops[i] + line_heights[i]) - cur_top_base;
            if i > start_li && bottom_rel > budget {
                let first_u16 = line_pos[start_li];
                let end_u16 = line_pos[i].min(u16_map.len() as u32);
                let start_char = u16_map.get(first_u16 as usize).copied().unwrap_or(0);
                pages.push(TextPageInfo {
                    start_u16: first_u16,
                    end_u16,
                    start_char,
                    body_offset_y: line_tops[start_li],
                });
                start_li = i;
                cur_top_base = line_tops[i];
                budget = budget_rest;
            }
        }
        let first_u16 = line_pos[start_li];
        let last_u16 = u16s.len() as u32;
        let start_char = u16_map.get(first_u16 as usize).copied().unwrap_or(0);
        pages.push(TextPageInfo {
            start_u16: first_u16,
            end_u16: last_u16,
            start_char,
            body_offset_y: line_tops[start_li],
        });

        Ok(PaginatedChapter {
            body_layout: layout,
            pages,
            header_h,
            line_count: nlines,
        })
    }
}

pub fn body_max_width(width_dip: f32) -> f32 {
    let margin_x = (width_dip * 0.10).clamp(28.0, 96.0);
    (width_dip - margin_x * 2.0 - 24.0).max(160.0)
}

pub fn find_page_by_char(pages: &[TextPageInfo], anchor: u32) -> usize {
    if pages.is_empty() {
        return 0;
    }
    let starts: Vec<u32> = pages.iter().map(|p| p.start_char).collect();
    page_index_for_char_offset(&starts, anchor).min(pages.len() - 1)
}

/// Draw a specific paginated layout at page index idx with horizontal shift for animations.
pub fn draw_text_page(
    p: &mut Painter,
    title_font: &IDWriteTextFormat,
    eyebrow_font: &IDWriteTextFormat,
    page_layout: &PaginatedChapter,
    idx: usize,
    chapter_title: &str,
    chapter_no: usize,
    total_ch: usize,
    style: &TextStyleCfg,
    width_dip: f32,
    height_dip: f32,
    chrome_visible: bool,
    shift_x: f32,
) {
    if page_layout.pages.is_empty() {
        return;
    }
    let pi = idx.min(page_layout.pages.len() - 1);
    let page = &page_layout.pages[pi];
    let (bg, fg, accent) = style.colors();
    let margin_x = (width_dip * 0.10).clamp(28.0, 96.0);
    let max_w = (width_dip - margin_x * 2.0 - 24.0).max(160.0);
    let bx = (width_dip - max_w) * 0.5 + shift_x;
    let top_pad = 28.0 + if chrome_visible { 54.0 } else { 0.0 };
    let bottom_chrome_h = if chrome_visible { 96.0 } else { 26.0 };
    let avail_h = (height_dip - top_pad - bottom_chrome_h).max(80.0);

    if pi == 0 {
        p.text(
            &format!("第 {} / {} 章", chapter_no, total_ch),
            eyebrow_font,
            bx,
            top_pad,
            max_w,
            22.0,
            accent,
        );
        p.text(
            chapter_title,
            title_font,
            bx,
            top_pad + 22.0,
            max_w,
            style.font_size * 1.8,
            fg,
        );
    }
    let body_top = top_pad + if pi == 0 { page_layout.header_h } else { 0.0 };
    let clip_h = (top_pad + avail_h - body_top).max(20.0);
    p.clip_push(bx - 4.0, body_top, max_w + 12.0, clip_h + 4.0);
    p.draw_layout(
        &page_layout.body_layout,
        bx,
        body_top - page.body_offset_y,
        fg,
    );
    p.clip_pop();

    let pct = ((chapter_index_fraction(
        chapter_no.saturating_sub(1),
        total_ch,
        pi,
        page_layout.pages.len(),
    )) * 100.0)
        .round() as u32;
    if chrome_visible {
        let fx = (width_dip * 0.5).max(340.0);
        let fw = (width_dip - fx - 28.0).max(80.0);
        p.text(
            &format!("第 {} / {} 章 · 全书 {}%", chapter_no, total_ch, pct),
            eyebrow_font,
            fx,
            height_dip - 38.0,
            fw,
            20.0,
            accent,
        );
    } else {
        p.text(
            &format!("第 {} / {} 章 · 全书 {}%", chapter_no, total_ch, pct),
            eyebrow_font,
            bx,
            height_dip - 26.0,
            max_w,
            20.0,
            accent,
        );
    }
    let _ = bg;
}

fn chapter_index_fraction(ch_idx: usize, total_ch: usize, page: usize, page_count: usize) -> f32 {
    if total_ch == 0 {
        return 0.0;
    }
    let within = (page as f32 + 1.0) / page_count.max(1) as f32;
    ((ch_idx as f32 + within * 0.85) / total_ch as f32).clamp(0.0, 1.0)
}

pub struct TextReader {
    pub book: BookRecord,
    pub chapters: Vec<ChapterMeta>,
    pub chapter_index: usize,
    pub anchor_char: u32, // Single source of truth position
    pub style: TextStyleCfg,
    pub bodies: HashMap<u32, String>,
    pub requested_bodies: HashSet<u32>,
    pub layout_cur: Option<PaginatedChapter>,
    pub layout_prev: Option<PaginatedChapter>,
    pub layout_next: Option<PaginatedChapter>,
    pub chrome: bool,
    pub toc_open: bool,
    pub bookmarks: Vec<serde_json::Value>,
    pub last_restored: (u32, u32), // (chapter_index, char_offset) for diagnostics
    anim: Option<TextTurnAnim>,
}

struct TextTurnAnim {
    to_chapter: usize,
    to_offset: u32,
    forward: bool,
    start: Instant,
    duration_ms: u64,
}

impl TextReader {
    pub fn new(
        book: BookRecord,
        chapters: Vec<ChapterMeta>,
        progress: Option<ProgressRecord>,
        style: TextStyleCfg,
    ) -> Self {
        let mut ch_idx = 0usize;
        let mut anchor = 0u32;
        if let Some(p) = progress
            && let Locator::CharOffset { char_offset } = p.locator
        {
            ch_idx = (p.chapter_index as usize).min(chapters.len().saturating_sub(1));
            anchor = char_offset;
        }
        let last_restored = (ch_idx as u32, anchor);
        Self {
            book,
            chapters,
            chapter_index: ch_idx,
            anchor_char: anchor,
            style,
            bodies: HashMap::new(),
            requested_bodies: HashSet::new(),
            layout_cur: None,
            layout_prev: None,
            layout_next: None,
            chrome: true,
            toc_open: false,
            bookmarks: Vec::new(),
            last_restored,
            anim: None,
        }
    }

    pub fn is_animating(&self) -> bool {
        self.anim.is_some()
    }

    pub fn current_page(&self) -> usize {
        self.layout_cur
            .as_ref()
            .map(|l| find_page_by_char(&l.pages, self.anchor_char))
            .unwrap_or(0)
    }

    pub fn current_page_count(&self) -> usize {
        self.layout_cur.as_ref().map(|l| l.pages.len()).unwrap_or(1)
    }

    pub fn pages_for_anchor_at(
        &self,
        layout: Option<&PaginatedChapter>,
        _ch: usize,
        offset: u32,
    ) -> usize {
        layout
            .map(|l| find_page_by_char(&l.pages, offset))
            .unwrap_or(0)
    }

    /// Advance layout animation; returns Some((to_chapter, to_offset)) when finished.
    pub fn tick_anim(&mut self) -> Option<(usize, u32)> {
        let due = self
            .anim
            .as_ref()
            .is_some_and(|a| a.start.elapsed().as_millis() as u64 >= a.duration_ms);
        if due {
            let a = self.anim.take().unwrap();
            Some((a.to_chapter, a.to_offset))
        } else {
            None
        }
    }

    pub fn anim_info(&self) -> Option<(f32, bool)> {
        self.anim.as_ref().map(|a| {
            (
                (a.start.elapsed().as_secs_f32() * 1000.0 / a.duration_ms as f32).clamp(0.0, 1.0),
                a.forward,
            )
        })
    }

    pub fn anim_progress(&self) -> f32 {
        match &self.anim {
            Some(a) => {
                (a.start.elapsed().as_secs_f32() * 1000.0 / a.duration_ms as f32).clamp(0.0, 1.0)
            }
            None => 0.0,
        }
    }

    pub fn request_turn(&mut self, next: bool) -> bool {
        if self.anim.is_some() {
            return false;
        }
        let cur_page = self.current_page();
        if let Some(layout) = &self.layout_cur {
            if next && cur_page + 1 < layout.pages.len() {
                let target_off = layout.pages[cur_page + 1].start_char;
                self.anchor_char = target_off;
                return true; // immediate state update; draw animates via layout recompute optional
            }
            if !next && cur_page > 0 {
                let target_off = layout.pages[cur_page - 1].start_char;
                self.anchor_char = target_off;
                return true;
            }
        }
        if next && self.chapter_index + 1 < self.chapters.len() {
            if let Some(next_l) = &self.layout_next
                && !next_l.pages.is_empty()
            {
                self.anim = Some(TextTurnAnim {
                    to_chapter: self.chapter_index + 1,
                    to_offset: 0,
                    forward: true,
                    start: Instant::now(),
                    duration_ms: 180,
                });
                return true;
            }
            // Even if layout not yet built, cross chapter cleanly once bodies loaded
            self.anim = Some(TextTurnAnim {
                to_chapter: self.chapter_index + 1,
                to_offset: 0,
                forward: true,
                start: Instant::now(),
                duration_ms: 160,
            });
            return true;
        }
        if !next && self.chapter_index > 0 {
            let target_off =
                (self.chapters[self.chapter_index - 1].char_count as u32).saturating_sub(1);
            self.anim = Some(TextTurnAnim {
                to_chapter: self.chapter_index - 1,
                to_offset: target_off,
                forward: false,
                start: Instant::now(),
                duration_ms: 180,
            });
            return true;
        }
        false
    }

    pub fn commit_navigation(&mut self, chapter: usize, offset: u32) {
        if chapter >= self.chapters.len() {
            return;
        }
        let max_off = self.chapters[chapter].char_count.min(u32::MAX as u64) as u32;
        self.chapter_index = chapter;
        self.anchor_char = offset.min(max_off);
        self.layout_cur = None;
    }
}

#[allow(dead_code)]
pub fn draw_chapter_layout_page(
    p: &mut Painter,
    title_font: &IDWriteTextFormat,
    eyebrow_font: &IDWriteTextFormat,
    layout: &PaginatedChapter,
    page_idx: usize,
    title: &str,
    ch_no: usize,
    total_ch: usize,
    style: &TextStyleCfg,
    w: f32,
    h: f32,
    chrome: bool,
    shift_x: f32,
    bg: u32,
) {
    if shift_x.abs() < 0.5 {
        draw_text_page(
            p,
            title_font,
            eyebrow_font,
            layout,
            page_idx,
            title,
            ch_no,
            total_ch,
            style,
            w,
            h,
            chrome,
            shift_x,
        );
    } else {
        // Render shifted onto plain canvas background rect
        draw_text_page(
            p,
            title_font,
            eyebrow_font,
            layout,
            page_idx,
            title,
            ch_no,
            total_ch,
            style,
            w,
            h,
            chrome,
            shift_x,
        );
    }
    let _ = bg;
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn char_anchor_binary_search_boundaries() {
        let starts = [0, 420, 900, 1300];
        assert_eq!(page_index_for_char_offset(&starts, 0), 0);
        assert_eq!(page_index_for_char_offset(&starts, 419), 0);
        assert_eq!(page_index_for_char_offset(&starts, 420), 1);
        assert_eq!(page_index_for_char_offset(&starts, 899), 1);
        assert_eq!(page_index_for_char_offset(&starts, 99999), 3);
        assert_eq!(page_index_for_char_offset(&[], 10), 0);
    }

    #[test]
    fn utf16_map_handles_surrogate_pairs_and_cjk_exactly() {
        let items = [('栈', 10u32), ('🌧', 11u32), ('文', 12u32)];
        let (u16s, map) = build_u16_map(&items);
        assert_eq!(u16s.len(), 4); // 1 + 2 surrogate units + 1
        assert_eq!(map, vec![10, 11, 11, 12]);
    }

    #[test]
    fn style_json_roundtrip_persists_font_and_night() {
        let s = TextStyleCfg {
            font_size: 22.0,
            night: true,
            family_idx: 2,
            ..Default::default()
        };
        let back = TextStyleCfg::from_json(&s.to_json());
        assert_eq!(back, s);
    }
}
