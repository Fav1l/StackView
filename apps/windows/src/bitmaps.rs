//! Main-thread D2D bitmap cache with byte budget (<=64 MiB default) and byte LRU eviction.

use std::collections::HashMap;
use windows::Win32::Graphics::Direct2D::ID2D1Bitmap;

#[derive(Clone)]
pub struct BmpEntry {
    pub bmp: ID2D1Bitmap,
    pub w: u32,
    pub h: u32,
    pub src_top: u32,
    pub src_height: u32,
    pub bytes: usize,
    pub last_used: u64,
}

pub struct BmpCache {
    map: HashMap<String, BmpEntry>,
    total_bytes: usize,
    pub max_bytes: usize,
    clock: u64,
}

impl BmpCache {
    pub fn new(max_bytes: usize) -> Self {
        Self {
            map: HashMap::new(),
            total_bytes: 0,
            max_bytes,
            clock: 1,
        }
    }

    pub fn get(&mut self, key: &str) -> Option<BmpEntry> {
        self.clock += 1;
        if let Some(e) = self.map.get_mut(key) {
            e.last_used = self.clock;
            return Some(e.clone());
        }
        None
    }

    pub fn peek(&self, key: &str) -> bool {
        self.map.contains_key(key)
    }

    pub fn insert(
        &mut self,
        key: String,
        bmp: ID2D1Bitmap,
        w: u32,
        h: u32,
        src_top: u32,
        src_height: u32,
    ) {
        self.clock += 1;
        let bytes = (w as usize).saturating_mul(h as usize).saturating_mul(4);
        if let Some(old) = self.map.remove(&key) {
            self.total_bytes = self.total_bytes.saturating_sub(old.bytes);
        }
        self.total_bytes = self.total_bytes.saturating_add(bytes);
        self.map.insert(
            key,
            BmpEntry {
                bmp,
                w,
                h,
                src_top,
                src_height,
                bytes,
                last_used: self.clock,
            },
        );
        self.evict_if_needed();
    }

    fn evict_if_needed(&mut self) {
        while self.total_bytes > self.max_bytes && self.map.len() > 1 {
            let oldest_key = self
                .map
                .iter()
                .min_by_key(|(_, v)| v.last_used)
                .map(|(k, _)| k.clone());
            match oldest_key {
                Some(k) => {
                    if let Some(old) = self.map.remove(&k) {
                        self.total_bytes = self.total_bytes.saturating_sub(old.bytes);
                    }
                }
                None => break,
            }
        }
    }

    pub fn total_mb(&self) -> f64 {
        self.total_bytes as f64 / (1024.0 * 1024.0)
    }

    pub fn len(&self) -> usize {
        self.map.len()
    }
    pub fn clear(&mut self) {
        self.map.clear();
        self.total_bytes = 0;
    }
}
