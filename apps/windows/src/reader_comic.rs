//! Windows native comic reader (50% Image): paged HorizontalPager-equivalent + continuous strip,
//! long-image window slicing, and exact PageOffset persistence via PageRatio anchors.

use stackview_core::domain::{BookRecord, ChapterMeta, Locator, ProgressRecord};
use std::collections::{HashMap, HashSet};
use std::time::Instant;
use windows::Win32::Graphics::Direct2D::Common::D2D_RECT_F;
use windows::Win32::Graphics::Direct2D::{D2D1_BITMAP_INTERPOLATION_MODE_LINEAR, ID2D1Bitmap};

use crate::bitmaps::{BmpCache, BmpEntry};
use crate::ui_draw::*;

#[derive(Debug, Clone)]
pub struct FlatPageMap {
    pub prefix: Vec<usize>,
}

impl FlatPageMap {
    pub fn new(counts: &[usize]) -> Self {
        let mut prefix = Vec::with_capacity(counts.len() + 1);
        prefix.push(0usize);
        for &c in counts {
            let next = prefix.last().copied().unwrap_or(0) + c;
            prefix.push(next);
        }
        Self { prefix }
    }
    pub fn total(&self) -> usize {
        self.prefix.last().copied().unwrap_or(0)
    }
    pub fn to_flat(&self, ch: usize, p: usize) -> usize {
        if ch >= self.prefix.len().saturating_sub(1) {
            return 0;
        }
        self.prefix[ch] + p
    }
    #[allow(clippy::wrong_self_convention)]
    pub fn from_flat(&self, f: usize) -> (usize, usize) {
        if self.total() == 0 {
            return (0, 0);
        }
        let f = f.min(self.total() - 1);
        let mut lo = 0usize;
        let mut hi = self.prefix.len() - 1;
        while lo + 1 < hi {
            let mid = (lo + hi) / 2;
            if self.prefix[mid] <= f {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        // Skip zero-page chapters
        let mut ch = lo;
        while ch + 1 < self.prefix.len() - 1 && self.prefix[ch + 1] <= f {
            ch += 1;
        }
        (ch, f - self.prefix[ch])
    }
    pub fn first_of_chapter(&self, ch: usize) -> usize {
        self.prefix.get(ch).copied().unwrap_or(0)
    }
}

#[derive(Debug, Clone, PartialEq)]
pub enum StripItem {
    Page(u32, u32),
    Seam(u32, String, Option<String>),
}

pub fn build_strip_items(chapters: &[(u32, usize, String)]) -> Vec<StripItem> {
    let mut out = Vec::new();
    for (i, (ch_idx, count, title)) in chapters.iter().enumerate() {
        for p in 0..*count {
            out.push(StripItem::Page(*ch_idx, p as u32));
        }
        let next_title = chapters.get(i + 1).map(|x| x.2.clone());
        out.push(StripItem::Seam(*ch_idx, title.clone(), next_title));
    }
    out
}

pub fn strip_item_index_for(items: &[StripItem], ch: u32, page: u32) -> usize {
    for (i, it) in items.iter().enumerate() {
        if let StripItem::Page(c, p) = it
            && *c == ch
            && *p == page
        {
            return i;
        }
    }
    for (i, it) in items.iter().enumerate() {
        if let StripItem::Page(c, _) = it
            && *c == ch
        {
            return i;
        }
    }
    0
}

pub fn strip_item_heights(
    items: &[StripItem],
    view_w_dip: f32,
    aspect_for: &dyn Fn(u32, u32) -> f32,
    seam_h: f32,
) -> Vec<f32> {
    items
        .iter()
        .map(|it| match it {
            StripItem::Page(ch, p) => (view_w_dip * aspect_for(*ch, *p)).max(20.0),
            StripItem::Seam(..) => seam_h,
        })
        .collect()
}

pub fn strip_offset_for_anchor(item_idx: usize, ratio: f32, heights: &[f32]) -> f32 {
    if heights.is_empty() {
        return 0.0;
    }
    let idx = item_idx.min(heights.len() - 1);
    let before: f32 = heights[..idx].iter().sum();
    (before + heights[idx] * ratio.clamp(0.0, 1.0)).max(0.0)
}

pub fn strip_anchor_for_scroll(
    items: &[StripItem],
    heights: &[f32],
    scroll_y: f32,
) -> Option<(u32, u32, f32)> {
    if items.is_empty() || heights.is_empty() {
        return None;
    }
    let mut top = 0.0f32;
    for (i, h) in heights.iter().enumerate() {
        let bottom = top + h;
        if bottom > scroll_y + 8.0 {
            match &items[i] {
                StripItem::Page(ch, p) => {
                    let ratio = if *h > 0.0 {
                        ((scroll_y - top) / *h).clamp(0.0, 1.0)
                    } else {
                        0.0
                    };
                    return Some((*ch, *p, ratio));
                }
                StripItem::Seam(..) => {
                    // Anchor to nearest preceding page at end-of-page ratio 1.0
                    let mut j = i;
                    while j > 0 {
                        j -= 1;
                        if let StripItem::Page(pc, pp) = items[j] {
                            return Some((pc, pp, 1.0));
                        }
                    }
                    return None;
                }
            }
        }
        top = bottom;
    }
    None
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ComicMode {
    Paged,
    Strip,
}

#[derive(Debug, Clone, Copy)]
pub struct PageAnchor {
    pub chapter: u32,
    pub page: u32,
    pub ratio: f32,
}

#[derive(Debug, Clone, Copy)]
pub struct ComicTurnAnim {
    pub from_flat: usize,
    pub to_flat: usize,
    pub forward: bool,
    pub start: Instant,
    pub duration_ms: u64,
}

pub struct ComicReader {
    pub book: BookRecord,
    pub chapters: Vec<ChapterMeta>,
    pub mode: ComicMode,
    pub anchor: PageAnchor, // truth for progress (chapter, page, ratio)
    pub scroll_y: f32,      // strip position (DIP)
    pub scroll_dirty_from_anchor: bool,
    pub pages_by_ch: HashMap<u32, Vec<String>>,
    pub requested_chs: HashSet<u32>,
    pub bounds: HashMap<String, (u32, u32)>,
    pub requested_bounds: HashSet<String>,
    pub chrome: bool,
    pub night: bool,
    pub zoom: f32,
    pub anim: Option<ComicTurnAnim>,
    pub last_restored: PageAnchor,
}

impl ComicReader {
    pub fn new(
        book: BookRecord,
        chapters: Vec<ChapterMeta>,
        progress: Option<ProgressRecord>,
        mode: ComicMode,
    ) -> Self {
        let mut anchor = PageAnchor {
            chapter: 0,
            page: 0,
            ratio: 0.0,
        };
        if let Some(p) = progress
            && let Locator::PageOffset {
                page_index,
                page_ratio,
            } = p.locator
        {
            anchor = PageAnchor {
                chapter: p.chapter_index.min(chapters.len().saturating_sub(1) as u32),
                page: page_index,
                ratio: page_ratio,
            };
        }
        Self {
            book,
            chapters,
            mode,
            anchor,
            scroll_y: 0.0,
            scroll_dirty_from_anchor: true,
            pages_by_ch: HashMap::new(),
            requested_chs: HashSet::new(),
            bounds: HashMap::new(),
            requested_bounds: HashSet::new(),
            chrome: true,
            night: false,
            zoom: 1.0,
            anim: None,
            last_restored: anchor,
        }
    }

    pub fn flat_map(&self) -> FlatPageMap {
        FlatPageMap::new(
            &self
                .chapters
                .iter()
                .map(|c| c.page_count as usize)
                .collect::<Vec<_>>(),
        )
    }

    pub fn cur_flat(&self) -> usize {
        let fm = self.flat_map();
        let pc = self
            .chapters
            .get(self.anchor.chapter as usize)
            .map(|c| c.page_count as usize)
            .unwrap_or(1)
            .max(1);
        fm.to_flat(
            self.anchor.chapter as usize,
            (self.anchor.page as usize).min(pc - 1),
        )
    }

    pub fn strip_items(&self) -> Vec<StripItem> {
        let input: Vec<(u32, usize, String)> = self
            .chapters
            .iter()
            .map(|c| (c.chapter_index, c.page_count as usize, c.title.clone()))
            .collect();
        build_strip_items(&input)
    }

    pub fn strip_heights(&self, view_w_dip: f32) -> Vec<f32> {
        let items = self.strip_items();
        strip_item_heights(
            &items,
            view_w_dip,
            &|ch, page| {
                if let Some(path) = self.page_path(ch, page)
                    && let Some(&(w, h)) = self.bounds.get(path)
                    && w > 0
                {
                    return h as f32 / w as f32;
                }
                1.42
            },
            112.0,
        )
    }

    pub fn page_path(&self, ch: u32, p: u32) -> Option<&str> {
        self.pages_by_ch
            .get(&ch)
            .and_then(|v| v.get(p as usize))
            .map(|s| s.as_str())
    }

    pub fn set_mode(&mut self, mode: ComicMode) {
        if self.mode != mode {
            self.mode = mode;
            self.scroll_dirty_from_anchor = true;
            self.zoom = 1.0;
            self.anim = None;
        }
    }

    pub fn sync_anchor_to_scroll(&mut self, view_w_dip: f32) {
        if self.mode != ComicMode::Strip {
            return;
        }
        if let Some(path) = self.page_path(self.anchor.chapter, self.anchor.page)
            && !self.bounds.contains_key(path)
        {
            return;
        }
        let items = self.strip_items();
        let heights = self.strip_heights(view_w_dip);
        if heights.is_empty() {
            return;
        }
        let idx = strip_item_index_for(&items, self.anchor.chapter, self.anchor.page);
        self.scroll_y = strip_offset_for_anchor(idx, self.anchor.ratio, &heights).max(0.0);
        self.scroll_dirty_from_anchor = false;
    }

    pub fn on_strip_scrolled(&mut self, new_scroll_y: f32, view_w_dip: f32) {
        self.scroll_dirty_from_anchor = false;
        self.scroll_y = new_scroll_y.max(0.0);
        let items = self.strip_items();
        let heights = self.strip_heights(view_w_dip);
        if let Some((ch, page, ratio)) = strip_anchor_for_scroll(&items, &heights, self.scroll_y) {
            self.anchor = PageAnchor {
                chapter: ch,
                page,
                ratio,
            };
        }
    }

    pub fn set_paged_flat(&mut self, flat: usize, fm: &FlatPageMap) {
        if fm.total() == 0 {
            return;
        }
        let (ch, page) = fm.from_flat(flat.min(fm.total() - 1));
        self.anchor = PageAnchor {
            chapter: ch as u32,
            page: page as u32,
            ratio: 0.0,
        };
    }

    pub fn locator(&self) -> Locator {
        Locator::PageOffset {
            page_index: self.anchor.page,
            page_ratio: self.anchor.ratio.clamp(0.0, 1.0),
        }
    }

    pub fn progress_tuple(&self) -> (u32, u32, f32) {
        (self.anchor.chapter, self.anchor.page, self.anchor.ratio)
    }
}

/// Draw a decoded page image centered/contained or cover into a box (clipped to dest).
#[allow(dead_code)]
pub fn draw_bmp_contain(
    p: &Painter,
    bmp: &ID2D1Bitmap,
    bx: f32,
    by: f32,
    bw: f32,
    bh: f32,
    clip: bool,
) {
    let sz = unsafe { bmp.GetSize() };
    if sz.width <= 0.0 || sz.height <= 0.0 || bw <= 0.0 || bh <= 0.0 {
        return;
    }
    let scale = (bw / sz.width).min(bh / sz.height);
    let dw = sz.width * scale;
    let dh = sz.height * scale;
    let dx = bx + (bw - dw) * 0.5;
    let dy = by + (bh - dh) * 0.5;
    if clip {
        p.clip_push(bx, by, bw, bh);
    }
    let dst = D2D_RECT_F {
        left: dx,
        top: dy,
        right: dx + dw,
        bottom: dy + dh,
    };
    unsafe {
        p.rt.DrawBitmap(
            bmp,
            Some(&dst as *const D2D_RECT_F),
            1.0,
            D2D1_BITMAP_INTERPOLATION_MODE_LINEAR,
            None,
        );
    }
    if clip {
        p.clip_pop();
    }
}

/// Draw a specific visible window of a tall page at exact scaled position inside its page box.
#[allow(dead_code)]
pub fn draw_window_at_offset(
    p: &Painter,
    entry: &BmpEntry,
    page_box: (f32, f32, f32, f32),
    src_h_total: u32,
) {
    let (bx, by, bw, bh) = page_box;
    let scale = bh / src_h_total.max(1) as f32;
    let dst_top = by + entry.src_top as f32 * scale;
    let dst_h = entry.src_height as f32 * scale;
    let dst = D2D_RECT_F {
        left: bx,
        top: dst_top,
        right: bx + bw,
        bottom: dst_top + dst_h + 0.6,
    };
    let src = D2D_RECT_F {
        left: 0.0,
        top: 0.0,
        right: entry.w as f32,
        bottom: entry.h as f32,
    };
    p.clip_push(bx, by, bw, bh);
    unsafe {
        p.rt.DrawBitmap(
            &entry.bmp,
            Some(&dst as *const D2D_RECT_F),
            1.0,
            D2D1_BITMAP_INTERPOLATION_MODE_LINEAR,
            Some(&src as *const D2D_RECT_F),
        );
    }
    p.clip_pop();
}

#[allow(dead_code)]
pub fn draw_page_image(
    p: &mut Painter,
    cache: &mut BmpCache,
    key: &str,
    box_rect: (f32, f32, f32, f32),
    placeholder_text: &str,
    font: &windows::Win32::Graphics::DirectWrite::IDWriteTextFormat,
) {
    if let Some(entry) = cache.get(key) {
        draw_bmp_contain(
            p, &entry.bmp, box_rect.0, box_rect.1, box_rect.2, box_rect.3, true,
        );
    } else {
        let (x, y, w, h) = box_rect;
        p.round_rect(x, y, w, h, 0.0, 0xF2EFE9, 1.0);
        p.text(
            placeholder_text,
            font,
            x + 16.0,
            y + 20.0,
            (w - 32.0).max(20.0),
            40.0,
            INK_SUB,
        );
    }
}

pub fn window_key(path: &str, win_idx: u32, target_w: u32) -> String {
    format!("win:{}:{}:{}", path, win_idx, target_w)
}

pub fn page_key(path: &str, target_w: u32) -> String {
    format!("page:{}:{}", path, target_w)
}

#[allow(dead_code)]
pub fn cover_key(path: &str) -> String {
    format!("cover:{}", path)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn flat_map_crosses_chapters_both_directions() {
        let fm = FlatPageMap::new(&[3, 2, 4]);
        assert_eq!(fm.total(), 9);
        assert_eq!(fm.from_flat(2), (0, 2));
        assert_eq!(fm.from_flat(3), (1, 0));
        assert_eq!(fm.to_flat(1, 0), 3);
        assert_eq!(fm.from_flat(5), (2, 0));
        let skip0 = FlatPageMap::new(&[0, 2, 0, 1]);
        assert_eq!(skip0.from_flat(0), (1, 0));
        assert_eq!(skip0.from_flat(2), (3, 0));
    }

    #[test]
    fn strip_ratio_roundtrip_is_exact() {
        let chapters = vec![
            (0u32, 2usize, "一".to_string()),
            (1u32, 2usize, "二".to_string()),
        ];
        let items = build_strip_items(&chapters);
        // two pages + seam + two pages + seam = 6 items
        assert_eq!(items.len(), 6);
        let heights = vec![2000.0, 2000.0, 112.0, 3000.0, 3000.0, 112.0];
        for (idx, ratio) in [(0usize, 0.0f32), (1, 0.348), (3, 0.5), (4, 0.99)] {
            let y = strip_offset_for_anchor(idx, ratio, &heights);
            let (ch, p, got_r) = strip_anchor_for_scroll(&items, &heights, y).unwrap();
            let (ec, ep) = match items[idx] {
                StripItem::Page(c, pg) => (c, pg),
                _ => unreachable!(),
            };
            assert_eq!((ch, p), (ec, ep));
            assert!(
                (got_r - ratio).abs() < 0.001,
                "ratio mismatch {} vs {}",
                got_r,
                ratio
            );
        }
    }
}
