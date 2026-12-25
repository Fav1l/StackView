//! WIC image decode helpers (worker threads produce BGRA bytes; main thread uploads to D2D).

use std::io::Write;
use std::path::Path;
use windows::Win32::Foundation::GENERIC_READ;
use windows::Win32::Graphics::Imaging::*;
use windows::Win32::System::Com::{CLSCTX_INPROC_SERVER, COINIT_MULTITHREADED, CoCreateInstance};
use windows::core::{Interface, PCWSTR};

#[derive(Debug, Clone, Copy)]
pub struct ImageInfo {
    pub width: u32,
    pub height: u32,
}

pub struct DecodedImage {
    pub width: u32,
    pub height: u32,
    pub src_top: u32,
    pub src_height: u32,
    pub pixels: Vec<u8>, // 32bpp PBGRA/BGRA, premultiplied-compatible for opaque RGB
}

pub fn init_com_mta() {
    unsafe {
        let _ = windows::Win32::System::Com::CoInitializeEx(None, COINIT_MULTITHREADED);
    }
}

pub fn wide_null(s: &str) -> Vec<u16> {
    s.encode_utf16().chain(std::iter::once(0)).collect()
}

fn wic_factory() -> Result<IWICImagingFactory, String> {
    unsafe {
        CoCreateInstance(&CLSID_WICImagingFactory, None, CLSCTX_INPROC_SERVER)
            .map_err(|e| e.to_string())
    }
}

pub fn read_bounds(path: &str) -> Result<ImageInfo, String> {
    if path.is_empty() || !Path::new(path).is_file() {
        return Err("文件不存在：".to_string() + path);
    }
    let factory = wic_factory()?;
    let wide = wide_null(path);
    unsafe {
        let decoder = factory
            .CreateDecoderFromFilename(
                PCWSTR(wide.as_ptr()),
                None,
                GENERIC_READ,
                WICDecodeMetadataCacheOnDemand,
            )
            .map_err(|e| e.to_string())?;
        let frame = decoder.GetFrame(0).map_err(|e| e.to_string())?;
        let (mut w, mut h) = (0u32, 0u32);
        frame.GetSize(&mut w, &mut h).map_err(|e| e.to_string())?;
        Ok(ImageInfo {
            width: w,
            height: h,
        })
    }
}

/// Decode a whole page scaled to target_width, or a vertical source window (clip_src = (x,y,w,h)) scaled to target_width.
pub fn decode_bgra(
    path: &str,
    target_width: u32,
    clip_src: Option<(u32, u32, u32, u32)>,
) -> Result<DecodedImage, String> {
    if path.is_empty() || !Path::new(path).is_file() {
        return Err("图片文件不存在".to_string());
    }
    let factory = wic_factory()?;
    let wide = wide_null(path);
    unsafe {
        let decoder = factory
            .CreateDecoderFromFilename(
                PCWSTR(wide.as_ptr()),
                None,
                GENERIC_READ,
                WICDecodeMetadataCacheOnDemand,
            )
            .map_err(|e| e.to_string())?;
        let frame = decoder.GetFrame(0).map_err(|e| e.to_string())?;
        let (mut fw, mut fh) = (0u32, 0u32);
        frame.GetSize(&mut fw, &mut fh).map_err(|e| e.to_string())?;
        if fw == 0 || fh == 0 {
            return Err("图片尺寸为 0".to_string());
        }

        let mut src: IWICBitmapSource = frame
            .cast::<IWICBitmapSource>()
            .map_err(|e| e.to_string())?;
        let (sw, sh, src_top) = match clip_src {
            Some((x, y, cw, ch)) => {
                let cx = x.min(fw.saturating_sub(1));
                let cy = y.min(fh.saturating_sub(1));
                let cw = cw.min(fw - cx).max(1);
                let ch = ch.min(fh - cy).max(1);
                let clipper = factory.CreateBitmapClipper().map_err(|e| e.to_string())?;
                let rect = WICRect {
                    X: cx as i32,
                    Y: cy as i32,
                    Width: cw as i32,
                    Height: ch as i32,
                };
                clipper.Initialize(&src, &rect).map_err(|e| e.to_string())?;
                src = clipper
                    .cast::<IWICBitmapSource>()
                    .map_err(|e| e.to_string())?;
                (cw, ch, cy)
            }
            None => (fw, fh, 0),
        };

        let dest_w = target_width.max(1).min(sw.max(1));
        let dest_h = ((sh as u64 * dest_w as u64) / sw.max(1) as u64).clamp(1, 8000) as u32;
        let scaler = factory.CreateBitmapScaler().map_err(|e| e.to_string())?;
        scaler
            .Initialize(&src, dest_w, dest_h, WICBitmapInterpolationModeFant)
            .map_err(|e| e.to_string())?;
        let scaled_src: IWICBitmapSource = scaler
            .cast::<IWICBitmapSource>()
            .map_err(|e| e.to_string())?;

        let converter = factory.CreateFormatConverter().map_err(|e| e.to_string())?;
        converter
            .Initialize(
                &scaled_src,
                &GUID_WICPixelFormat32bppPBGRA,
                WICBitmapDitherTypeNone,
                None,
                0.0f64,
                WICBitmapPaletteTypeCustom,
            )
            .map_err(|e| e.to_string())?;

        let stride = dest_w.saturating_mul(4);
        let mut pixels = vec![0u8; (stride as usize) * (dest_h as usize)];
        converter
            .CopyPixels(std::ptr::null::<WICRect>(), stride, &mut pixels)
            .map_err(|e| e.to_string())?;

        Ok(DecodedImage {
            width: dest_w,
            height: dest_h,
            src_top,
            src_height: sh,
            pixels,
        })
    }
}

// ---------------- Pure-Rust streaming PNG fixture writer (for M2.2 stress tests) ----------------

fn crc32(bytes: &[u8]) -> u32 {
    let mut crc: u32 = 0xFFFF_FFFF;
    for &b in bytes {
        crc ^= u32::from(b);
        for _ in 0..8 {
            crc = if crc & 1 != 0 {
                (crc >> 1) ^ 0xEDB8_8320
            } else {
                crc >> 1
            };
        }
    }
    !crc
}

fn write_chunk(out: &mut Vec<u8>, kind: &[u8; 4], data: &[u8]) {
    out.extend_from_slice(&(data.len() as u32).to_be_bytes());
    let start = out.len();
    out.extend_from_slice(kind);
    out.extend_from_slice(data);
    let crc = crc32(&out[start..]);
    out.extend_from_slice(&crc.to_be_bytes());
}

/// Generate a valid PNG with visible ruler bands and big markers (deterministic, streaming zlib).
#[allow(dead_code)]
pub fn write_test_png(path: &Path, w: u32, h: u32, seed: u32) -> Result<(), String> {
    if let Some(parent) = path.parent() {
        std::fs::create_dir_all(parent).map_err(|e| e.to_string())?;
    }
    let mut ihdr = Vec::new();
    ihdr.extend_from_slice(&w.to_be_bytes());
    ihdr.extend_from_slice(&h.to_be_bytes());
    ihdr.extend_from_slice(&[8, 2, 0, 0, 0]); // 8-bit RGB

    let mut enc = flate2::write::ZlibEncoder::new(Vec::new(), flate2::Compression::default());
    let row_bytes = (w as usize) * 3;
    let mut row = vec![0u8; row_bytes + 1];
    row[0] = 0; // filter None

    for y in 0..h {
        let band = (y / 500) + seed;
        let shade: u8 = if band.is_multiple_of(2) { 238 } else { 224 };
        let marker = y % 500 < 36;
        for x in 0..w as usize {
            let o = 1 + x * 3;
            let dark_text_sim = marker
                && x > 30
                && x < (w as usize / 3)
                && (y % 500) >= 8
                && (y % 500) < 28
                && !(x / 12 + band as usize).is_multiple_of(3);
            if dark_text_sim {
                row[o] = 40;
                row[o + 1] = 38;
                row[o + 2] = 35;
            } else if (x as u32) < 18 || (x as u32 + 18) >= w || y % 500 < 3 {
                row[o] = 150;
                row[o + 1] = 145;
                row[o + 2] = 140;
            } else {
                row[o] = shade;
                row[o + 1] = shade.saturating_sub(2);
                row[o + 2] = shade.saturating_sub(6);
            }
        }
        enc.write_all(&row).map_err(|e| e.to_string())?;
    }
    let compressed = enc.finish().map_err(|e| e.to_string())?;

    let mut png = Vec::with_capacity(compressed.len() + 64);
    png.extend_from_slice(&[0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A]);
    write_chunk(&mut png, b"IHDR", &ihdr);
    write_chunk(&mut png, b"IDAT", &compressed);
    write_chunk(&mut png, b"IEND", &[]);
    std::fs::write(path, png).map_err(|e| e.to_string())
}

/// 5x7 bitmap glyphs for ASCII 32..=90 subset used in benchmark labels.
fn glyph5x7(ch: char) -> [u8; 7] {
    match ch {
        '0' => [0x0E, 0x11, 0x13, 0x15, 0x19, 0x11, 0x0E],
        '1' => [0x04, 0x0C, 0x04, 0x04, 0x04, 0x04, 0x0E],
        '2' => [0x0E, 0x11, 0x01, 0x02, 0x04, 0x08, 0x1F],
        '3' => [0x1F, 0x02, 0x04, 0x02, 0x01, 0x11, 0x0E],
        '4' => [0x02, 0x06, 0x0A, 0x12, 0x1F, 0x02, 0x02],
        '5' => [0x1F, 0x10, 0x1E, 0x01, 0x01, 0x11, 0x0E],
        '6' => [0x06, 0x08, 0x10, 0x1E, 0x11, 0x11, 0x0E],
        '7' => [0x1F, 0x01, 0x02, 0x04, 0x08, 0x08, 0x08],
        '8' => [0x0E, 0x11, 0x11, 0x0E, 0x11, 0x11, 0x0E],
        '9' => [0x0E, 0x11, 0x11, 0x0F, 0x01, 0x02, 0x0C],
        'A' => [0x0E, 0x11, 0x11, 0x1F, 0x11, 0x11, 0x11],
        'E' => [0x1F, 0x10, 0x10, 0x1E, 0x10, 0x10, 0x1F],
        'G' => [0x0E, 0x11, 0x10, 0x17, 0x11, 0x11, 0x0F],
        'I' => [0x0E, 0x04, 0x04, 0x04, 0x04, 0x04, 0x0E],
        'L' => [0x10, 0x10, 0x10, 0x10, 0x10, 0x10, 0x1F],
        'N' => [0x11, 0x19, 0x15, 0x13, 0x11, 0x11, 0x11],
        'P' => [0x1E, 0x11, 0x11, 0x1E, 0x10, 0x10, 0x10],
        'R' => [0x1E, 0x11, 0x11, 0x1E, 0x14, 0x12, 0x11],
        'S' => [0x0F, 0x10, 0x10, 0x0E, 0x01, 0x01, 0x1E],
        'T' => [0x1F, 0x04, 0x04, 0x04, 0x04, 0x04, 0x04],
        'Y' => [0x11, 0x11, 0x0A, 0x04, 0x04, 0x04, 0x04],
        '-' => [0x00, 0x00, 0x00, 0x1F, 0x00, 0x00, 0x00],
        '=' => [0x00, 0x00, 0x1F, 0x00, 0x1F, 0x00, 0x00],
        _ => [0x00; 7],
    }
}

fn draw_label_into(
    buf: &mut [u8],
    w: u32,
    h: u32,
    x0: u32,
    y0: u32,
    scale: u32,
    text: &str,
    rgb: (u8, u8, u8),
) {
    let mut cx = x0;
    for ch in text.chars() {
        let g = glyph5x7(ch);
        for (gy, rowbits) in g.iter().enumerate() {
            for gx in 0..5u32 {
                if (rowbits >> (4 - gx)) & 1 != 0 {
                    for sy in 0..scale {
                        for sx in 0..scale {
                            let px = cx + gx * scale + sx;
                            let py = y0 + (gy as u32) * scale + sy;
                            if px < w && py < h {
                                let o = ((py as usize) * (w as usize) + (px as usize)) * 3;
                                buf[o] = rgb.0;
                                buf[o + 1] = rgb.1;
                                buf[o + 2] = rgb.2;
                            }
                        }
                    }
                }
            }
        }
        cx += 6 * scale;
    }
}

/// Write a PNG with crisp page labels and ruler ticks so screenshots prove exact page/position.
pub fn write_labeled_png(
    path: &Path,
    w: u32,
    h: u32,
    label: &str,
    seed: u32,
) -> Result<(), String> {
    if let Some(parent) = path.parent() {
        std::fs::create_dir_all(parent).map_err(|e| e.to_string())?;
    }
    let stride_rgb = (w as usize) * 3;
    let mut raw = vec![0u8; (stride_rgb + 1) * (h as usize)];
    for y in 0..h as usize {
        let ro = y * (stride_rgb + 1);
        raw[ro] = 0;
        let row = &mut raw[ro + 1..ro + 1 + stride_rgb];
        for x in 0..w as usize {
            let o = x * 3;
            let border = x < 10 || x >= w as usize - 10 || y < 10 || y >= h as usize - 10;
            let tick = (y % 1000) < 8 && x > 40 && x < (w as usize - 40);
            if border {
                row[o] = 70;
                row[o + 1] = 72;
                row[o + 2] = 76;
            } else if tick {
                row[o] = 225;
                row[o + 1] = 90;
                row[o + 2] = 60;
            } else {
                let t = ((y / 1000) + (seed as usize)) % 2;
                let base = if t == 0 { 250 } else { 242 };
                row[o] = base;
                row[o + 1] = base;
                row[o + 2] = base - 3;
            }
        }
    }
    let scale = (w / 38).clamp(2, 8);
    draw_label_into(
        &mut raw,
        w,
        h,
        (w / 2)
            .saturating_sub((label.len() as u32 * 6 * scale) / 2)
            .max(30),
        90,
        scale,
        label,
        (30, 33, 38),
    );
    // Also stamp top-left ruler coordinate labels every 1000px (for tall strips)
    if h >= 2000 {
        for my in (1000..h).step_by(1000) {
            let txt = format!("Y={}", my);
            draw_label_into(&mut raw, w, h, 48, my + 22, 3, &txt, (150, 40, 30));
        }
    }
    // Compress streaming rows to keep peak memory small even at 20000px
    let mut enc = flate2::write::ZlibEncoder::new(Vec::new(), flate2::Compression::new(3));
    let full_rows = stride_rgb + 1;
    for y in 0..h as usize {
        enc.write_all(&raw[y * full_rows..(y + 1) * full_rows])
            .map_err(|e| e.to_string())?;
    }
    let compressed = enc.finish().map_err(|e| e.to_string())?;
    drop(raw);

    let mut ihdr = Vec::new();
    ihdr.extend_from_slice(&w.to_be_bytes());
    ihdr.extend_from_slice(&h.to_be_bytes());
    ihdr.extend_from_slice(&[8, 2, 0, 0, 0]);
    let mut png = Vec::with_capacity(compressed.len() + 64);
    png.extend_from_slice(&[0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A]);
    write_chunk(&mut png, b"IHDR", &ihdr);
    write_chunk(&mut png, b"IDAT", &compressed);
    write_chunk(&mut png, b"IEND", &[]);
    std::fs::write(path, png).map_err(|e| e.to_string())
}
