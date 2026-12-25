//! Local comic import (50% Image track): CBZ/ZIP archives and image folders.
//!
//! Safety rules:
//! - Never modify, move or delete the user's original file or folder.
//! - Zip Slip defense (enclosed_name + strict component check); flat output names.
//! - Streaming extraction capped by real copied bytes (not trusting header size),
//!   compression-ratio guard and total byte budget.
//! - Natural sort (1, 2, 10 instead of 1, 10, 2).
//! - Extraction writes into a staging dir; caller publishes atomically.

use std::cmp::Ordering;
use std::collections::BTreeSet;
use std::fmt;
use std::fs::{self, File};
use std::io::{self, BufReader, BufWriter, Read, Write};
use std::path::{Component, Path};
use zip::ZipArchive;
use zip::result::ZipError;

pub const IMAGE_EXTS: [&str; 5] = ["jpg", "jpeg", "png", "webp", "bmp"];
pub const MAX_ENTRIES: usize = 20_000;
pub const MAX_SINGLE_FILE_BYTES: u64 = 256 * 1024 * 1024;
pub const MAX_TOTAL_UNCOMPRESSED_BYTES: u64 = 4 * 1024 * 1024 * 1024;
pub const MAX_COMPRESSION_RATIO: u64 = 200;
pub const MAX_SUSPICIOUS_RATIO_BYTES: u64 = 64 * 1024 * 1024;

#[derive(Debug)]
pub enum ComicImportError {
    Io(String),
    Zip(String),
    TooManyEntries(usize),
    UnsafeEntryPath(String),
    EntryTooLarge(String),
    TotalSizeLimit,
    SuspiciousCompressionRatio(String),
    NoReadablePages,
    FolderNotFound(String),
}

impl ComicImportError {
    pub fn code(&self) -> &'static str {
        match self {
            Self::Io(_) => "COMIC_IO_ERROR",
            Self::Zip(_) => "COMIC_ZIP_FORMAT_ERROR",
            Self::TooManyEntries(_) => "ARCHIVE_TOO_MANY_ENTRIES",
            Self::UnsafeEntryPath(_) => "UNSAFE_ENTRY_PATH",
            Self::EntryTooLarge(_) => "ENTRY_TOO_LARGE",
            Self::TotalSizeLimit => "ARCHIVE_TOTAL_SIZE_LIMIT",
            Self::SuspiciousCompressionRatio(_) => "SUSPICIOUS_COMPRESSION_RATIO",
            Self::NoReadablePages => "NO_READABLE_PAGES",
            Self::FolderNotFound(_) => "FOLDER_NOT_FOUND",
        }
    }
}

impl fmt::Display for ComicImportError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            Self::Io(e) => write!(f, "读取漫画文件失败：{e}"),
            Self::Zip(e) => write!(f, "压缩包格式损坏或不受支持：{e}"),
            Self::TooManyEntries(n) => write!(f, "压缩包条目数 {n} 超过安全上限 {MAX_ENTRIES}"),
            Self::UnsafeEntryPath(p) => write!(f, "压缩包包含不安全的文件路径（已阻止解压）：{p}"),
            Self::EntryTooLarge(name) => write!(f, "单张图片超过体积上限：{name}"),
            Self::TotalSizeLimit => f.write_str("解压总大小超过安全上限，疑似压缩炸弹，已中止"),
            Self::SuspiciousCompressionRatio(name) => {
                write!(f, "条目压缩比异常，疑似压缩炸弹：{name}")
            }
            Self::NoReadablePages => {
                f.write_str("没有找到可识别的漫画图片（支持 jpg/png/webp/bmp）")
            }
            Self::FolderNotFound(p) => write!(f, "所选图片文件夹不存在或不可读：{p}"),
        }
    }
}
impl std::error::Error for ComicImportError {}

impl From<io::Error> for ComicImportError {
    fn from(e: io::Error) -> Self {
        Self::Io(e.to_string())
    }
}
impl From<ZipError> for ComicImportError {
    fn from(e: ZipError) -> Self {
        Self::Zip(e.to_string())
    }
}

pub fn is_image_name(name: &str) -> bool {
    image_ext_lower(name).is_some()
}

pub fn image_ext_lower(name: &str) -> Option<String> {
    let ext = Path::new(name)
        .extension()
        .and_then(|s| s.to_str())?
        .to_ascii_lowercase();
    if IMAGE_EXTS.contains(&ext.as_str()) {
        Some(ext)
    } else {
        None
    }
}

fn ext_lower(name: &str) -> String {
    Path::new(name)
        .extension()
        .and_then(|s| s.to_str())
        .unwrap_or("jpg")
        .to_ascii_lowercase()
}

fn is_junk_path(norm: &str) -> bool {
    for seg in norm.split('/') {
        if seg.is_empty()
            || seg.starts_with('.')
            || seg == "__MACOSX"
            || seg.eq_ignore_ascii_case("thumbs.db")
        {
            return true;
        }
    }
    false
}

pub fn is_safe_zip_rel(raw: &str) -> bool {
    let norm = raw.replace('\\', "/");
    if norm.starts_with('/') || norm.starts_with('\\') {
        return false;
    }
    if norm.as_bytes().get(1) == Some(&b':') {
        return false;
    }
    for seg in norm.split('/') {
        if seg.is_empty() || seg == ".." || seg == "." || seg.contains('\0') {
            return false;
        }
    }
    true
}

fn enclosed_components_ok(p: &Path) -> bool {
    for c in p.components() {
        match c {
            Component::Normal(_) => {}
            _ => return false,
        }
    }
    true
}

pub fn is_suspicious_ratio(uncompressed: u64, compressed: u64) -> bool {
    uncompressed > MAX_SUSPICIOUS_RATIO_BYTES
        && compressed.saturating_mul(MAX_COMPRESSION_RATIO) < uncompressed
}

pub fn validate_entry_policy(
    name: &str,
    uncompressed: u64,
    compressed: u64,
) -> Result<(), ComicImportError> {
    if uncompressed > MAX_SINGLE_FILE_BYTES {
        return Err(ComicImportError::EntryTooLarge(name.to_string()));
    }
    if is_suspicious_ratio(uncompressed, compressed) {
        return Err(ComicImportError::SuspiciousCompressionRatio(
            name.to_string(),
        ));
    }
    Ok(())
}

/// Copy at most max_bytes + 1 bytes so a lying ZIP header cannot cause OOM/disk bomb.
pub fn copy_capped<R: Read, W: Write>(
    reader: &mut R,
    writer: &mut W,
    max_bytes: u64,
) -> io::Result<u64> {
    let mut limited = reader.take(max_bytes.saturating_add(1));
    io::copy(&mut limited, writer)
}

fn trim_leading_zeros(s: &[char]) -> &[char] {
    let mut i = 0;
    while i < s.len() && s[i] == '0' {
        i += 1;
    }
    &s[i..]
}

/// Natural string ordering: digit runs compared numerically, ties broken by
/// fewer leading zeros first, non-digit runs case-insensitively then ordinal.
pub fn natural_cmp(a: &str, b: &str) -> Ordering {
    let ac: Vec<char> = a.chars().collect();
    let bc: Vec<char> = b.chars().collect();
    let (mut i, mut j) = (0usize, 0usize);
    while i < ac.len() && j < bc.len() {
        if ac[i].is_ascii_digit() && bc[j].is_ascii_digit() {
            let si = i;
            while i < ac.len() && ac[i].is_ascii_digit() {
                i += 1;
            }
            let sj = j;
            while j < bc.len() && bc[j].is_ascii_digit() {
                j += 1;
            }
            let ra = &ac[si..i];
            let rb = &bc[sj..j];
            let ta = trim_leading_zeros(ra);
            let tb = trim_leading_zeros(rb);
            if ta.len() != tb.len() {
                return ta.len().cmp(&tb.len());
            }
            for (x, y) in ta.iter().zip(tb.iter()) {
                if x != y {
                    return x.cmp(y);
                }
            }
            if ra.len() != rb.len() {
                return ra.len().cmp(&rb.len());
            }
        } else {
            let la = ac[i].to_ascii_lowercase();
            let lb = bc[j].to_ascii_lowercase();
            if la != lb {
                return la.cmp(&lb);
            }
            i += 1;
            j += 1;
        }
    }
    (ac.len() - i).cmp(&(bc.len() - j)).then_with(|| a.cmp(b))
}

#[derive(Debug, Clone, PartialEq)]
pub struct StagedChapter {
    pub title: String,
    pub file_names: Vec<String>,
}

#[derive(Debug, Clone, PartialEq)]
pub struct StagedComic {
    pub title: String,
    pub chapters: Vec<StagedChapter>,
    pub total_pages: usize,
    pub warnings: Vec<String>,
}

struct EntryMeta {
    zip_index: usize,
    rel: String,
}

/// Group relative paths into chapters. If root has no images and there are >=2
/// distinct top-level image folders, each folder is a chapter (naturally sorted);
/// otherwise all pages form one chapter titled default_title.
pub fn group_rel_paths(rel_paths: &[String], default_title: &str) -> Vec<(String, Vec<String>)> {
    let mut root_items = Vec::new();
    let mut top_dirs: BTreeSet<String> = BTreeSet::new();
    for p in rel_paths {
        if let Some((dir, rest)) = p.split_once('/') {
            if !dir.is_empty() && !rest.is_empty() {
                top_dirs.insert(dir.to_string());
            }
        } else {
            root_items.push(p.clone());
        }
    }
    if root_items.is_empty() && top_dirs.len() >= 2 {
        let mut dirs: Vec<String> = top_dirs.into_iter().collect();
        dirs.sort_by(|a, b| natural_cmp(a, b));
        let mut out = Vec::new();
        for dir in dirs {
            let prefix = format!("{dir}/");
            let mut items: Vec<String> = rel_paths
                .iter()
                .filter(|p| p.starts_with(&prefix))
                .cloned()
                .collect();
            items.sort_by(|a, b| natural_cmp(a, b));
            if !items.is_empty() {
                out.push((dir, items));
            }
        }
        return out;
    }
    let mut all: Vec<String> = rel_paths.to_vec();
    all.sort_by(|a, b| natural_cmp(a, b));
    vec![(default_title.to_string(), all)]
}

fn file_title_from_path(path: &Path) -> String {
    path.file_stem()
        .and_then(|s| s.to_str())
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or("本地漫画")
        .to_string()
}

/// Stream-extract a CBZ/ZIP into staging_dir with flat deterministic filenames.
/// On any error, staging_dir is removed (all handles dropped before removal).
pub fn stage_comic_zip(
    zip_path: &Path,
    staging_dir: &Path,
) -> Result<StagedComic, ComicImportError> {
    fs::create_dir_all(staging_dir)?;
    let result = (|| -> Result<StagedComic, ComicImportError> {
        let title = file_title_from_path(zip_path);
        let file = File::open(zip_path)?;
        let mut archive = ZipArchive::new(BufReader::new(file))?;
        let entry_count = archive.len();
        if entry_count > MAX_ENTRIES {
            return Err(ComicImportError::TooManyEntries(entry_count));
        }

        let mut metas: Vec<EntryMeta> = Vec::new();
        let mut skipped_junk = 0usize;
        let mut skipped_non_image = 0usize;
        let mut skipped_empty = 0usize;

        for i in 0..entry_count {
            let zf = archive.by_index(i)?;
            let raw_name = zf.name()?.into_owned();
            let norm = raw_name.replace('\\', "/");
            if zf.is_dir() || norm.ends_with('/') {
                continue;
            }
            // Safety check BEFORE junk filtering: never let a traversal path like
            // "../x.png" masquerade as a dotfile and get silently skipped.
            if !is_safe_zip_rel(&norm) {
                return Err(ComicImportError::UnsafeEntryPath(raw_name));
            }
            match zf.enclosed_name() {
                Some(p) if enclosed_components_ok(&p) => {}
                _ => return Err(ComicImportError::UnsafeEntryPath(raw_name)),
            }
            if is_junk_path(&norm) {
                skipped_junk += 1;
                continue;
            }
            if !is_image_name(&norm) {
                skipped_non_image += 1;
                continue;
            }
            let size = zf.size();
            let csize = zf.compressed_size();
            if size == 0 {
                skipped_empty += 1;
                continue;
            }
            validate_entry_policy(&norm, size, csize)?;
            metas.push(EntryMeta {
                zip_index: i,
                rel: norm,
            });
        }

        if metas.is_empty() {
            return Err(ComicImportError::NoReadablePages);
        }

        let rels: Vec<String> = metas.iter().map(|m| m.rel.clone()).collect();
        let groups = group_rel_paths(&rels, &title);

        // Map group page rel paths back to zip indices via a lookup.
        let mut rel_to_idx: std::collections::HashMap<String, usize> =
            std::collections::HashMap::new();
        for m in &metas {
            rel_to_idx.insert(m.rel.clone(), m.zip_index);
        }

        let mut chapters: Vec<StagedChapter> = Vec::new();
        let mut total_pages = 0usize;
        let mut actual_total: u64 = 0;

        for (ch_idx, (ch_title, group_rels)) in groups.iter().enumerate() {
            let mut file_names = Vec::with_capacity(group_rels.len());
            for (p_idx, rel) in group_rels.iter().enumerate() {
                let zip_index = *rel_to_idx
                    .get(rel)
                    .ok_or_else(|| ComicImportError::Zip("内部索引不一致".into()))?;
                let ext = ext_lower(rel);
                let out_name = format!("c{:04}_p{:06}.{}", ch_idx + 1, p_idx + 1, ext);
                let out_path = staging_dir.join(&out_name);

                let remaining_budget = MAX_TOTAL_UNCOMPRESSED_BYTES.saturating_sub(actual_total);
                let cap = MAX_SINGLE_FILE_BYTES.min(remaining_budget);

                {
                    let mut zf = archive.by_index(zip_index)?;
                    let out_file = File::create(&out_path)?;
                    let mut writer = BufWriter::new(out_file);
                    let copied = copy_capped(&mut zf, &mut writer, cap)?;
                    writer.flush()?;
                    if copied > cap && (copied > MAX_SINGLE_FILE_BYTES || remaining_budget == cap) {
                        return Err(if copied > MAX_SINGLE_FILE_BYTES {
                            ComicImportError::EntryTooLarge(rel.clone())
                        } else {
                            ComicImportError::TotalSizeLimit
                        });
                    }
                    if is_suspicious_ratio(copied, zf.compressed_size()) {
                        return Err(ComicImportError::SuspiciousCompressionRatio(rel.clone()));
                    }
                    actual_total = actual_total.saturating_add(copied);
                    if actual_total > MAX_TOTAL_UNCOMPRESSED_BYTES {
                        return Err(ComicImportError::TotalSizeLimit);
                    }
                }

                total_pages += 1;
                file_names.push(out_name);
            }
            chapters.push(StagedChapter {
                title: ch_title.clone(),
                file_names,
            });
        }

        let mut warnings = Vec::new();
        let ignored_total = skipped_junk + skipped_non_image + skipped_empty;
        if ignored_total > 0 {
            warnings.push(format!(
                "已忽略 {ignored_total} 个非图片、空文件或系统隐藏文件"
            ));
        }
        Ok(StagedComic {
            title,
            chapters,
            total_pages,
            warnings,
        })
    })();

    if result.is_err() {
        // Inner closure dropped ZipArchive and all File handles before we get here.
        let _ = fs::remove_dir_all(staging_dir);
    }
    result
}

#[derive(Debug, Clone, PartialEq)]
pub struct FolderComic {
    pub title: String,
    pub page_paths: Vec<String>,
}

/// List images in a user-selected folder in natural order. Read-only: never copies,
/// moves or modifies any file.
pub fn list_folder_images(folder: &Path) -> Result<FolderComic, ComicImportError> {
    if !folder.is_dir() {
        return Err(ComicImportError::FolderNotFound(
            folder.to_string_lossy().into_owned(),
        ));
    }
    let mut entries = Vec::new();
    for e in fs::read_dir(folder)? {
        let entry = e?;
        let name = entry.file_name().to_string_lossy().into_owned();
        if name.starts_with('.') || !is_image_name(&name) {
            continue;
        }
        let p = entry.path();
        if p.is_file() {
            entries.push((name, p));
        }
    }
    entries.sort_by(|a, b| natural_cmp(&a.0, &b.0));
    if entries.is_empty() {
        return Err(ComicImportError::NoReadablePages);
    }
    let page_paths = entries
        .into_iter()
        .map(|(_, p)| abs_path(&p).to_string_lossy().into_owned())
        .collect();
    Ok(FolderComic {
        title: file_title_from_path(folder),
        page_paths,
    })
}

pub fn abs_path(p: &Path) -> std::path::PathBuf {
    if p.is_absolute() {
        p.to_path_buf()
    } else {
        std::env::current_dir()
            .unwrap_or_else(|_| Path::new(".").into())
            .join(p)
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::test_util::TempDirGuard;
    use zip::write::SimpleFileOptions;
    use zip::{CompressionMethod, ZipWriter};

    fn build_zip(entries: &[(&str, &[u8])]) -> Vec<u8> {
        let cursor = std::io::Cursor::new(Vec::new());
        let mut zw = ZipWriter::new(cursor);
        let opts = SimpleFileOptions::default().compression_method(CompressionMethod::Deflated);
        for (name, data) in entries {
            zw.start_file(*name, opts).unwrap();
            zw.write_all(data).unwrap();
        }
        zw.finish().unwrap().into_inner()
    }

    #[test]
    fn natural_sort_orders_numbers_humanly() {
        let mut v = vec![
            "10.jpg", "2.jpg", "02.jpg", "1.jpg", "第10话", "第2话", "A3.png", "a3.PNG", "b1.png",
        ];
        v.sort_by(|a, b| natural_cmp(a, b));
        assert_eq!(
            v,
            vec![
                "1.jpg", "2.jpg", "02.jpg", "10.jpg", "A3.png", "a3.PNG", "b1.png", "第2话",
                "第10话"
            ]
        );
        assert_eq!(natural_cmp("abc", "abc"), Ordering::Equal);
        assert_ne!(natural_cmp("1.jpg", "2.jpg"), Ordering::Equal);
    }

    #[test]
    fn zip_slip_absolute_and_parent_entries_are_blocked_and_staging_cleaned() {
        for bad in [
            "../evil.png",
            "a/../../evil.png",
            "/abs/evil.png",
            "C:/evil.png",
        ] {
            let tmp = TempDirGuard::new("zipslip");
            let bytes = build_zip(&[(bad, b"abc"), ("1.png", b"def")]);
            let zip_path = tmp.path().join("evil.cbz");
            fs::write(&zip_path, bytes).unwrap();
            let staging = tmp.path().join("staging");
            let err = stage_comic_zip(&zip_path, &staging).unwrap_err();
            assert_eq!(err.code(), "UNSAFE_ENTRY_PATH", "input {bad}");
            assert!(
                !staging.exists(),
                "staging dir must be removed on error for {bad}"
            );
            assert!(zip_path.exists(), "original zip untouched");
        }
    }

    #[test]
    fn multi_folder_cbz_groups_and_sorts_naturally_and_skips_junk() {
        let tmp = TempDirGuard::new("cbz-groups");
        let bytes = build_zip(&[
            ("第10话/10.png", b"10"),
            ("第10话/2.png", b"2"),
            ("第2话/1.png", b"1"),
            ("__MACOSX/._1.png", b"junk"),
            (".DS_Store", b"junk"),
            ("说明.txt", b"not an image"),
            ("0字节空图.png", b""),
        ]);
        let zip_path = tmp.path().join("漫画合集.cbz");
        fs::write(&zip_path, bytes).unwrap();
        let staging = tmp.path().join("staging");
        let staged = stage_comic_zip(&zip_path, &staging).unwrap();
        assert_eq!(staged.total_pages, 3);
        assert_eq!(staged.chapters.len(), 2);
        assert_eq!(staged.chapters[0].title, "第2话");
        assert_eq!(staged.chapters[0].file_names.len(), 1);
        assert_eq!(staged.chapters[1].title, "第10话");
        assert_eq!(staged.chapters[1].file_names.len(), 2);
        assert!(staging.join(&staged.chapters[1].file_names[0]).exists());
        assert!(staged.warnings.iter().any(|w| w.contains("已忽略")));
        // Chapter 2 page 1 extracted content is '2' (natural order 2 before 10)
        assert_eq!(
            fs::read(staging.join(&staged.chapters[1].file_names[0])).unwrap(),
            b"2"
        );
        assert_eq!(
            fs::read(staging.join(&staged.chapters[1].file_names[1])).unwrap(),
            b"10"
        );
    }

    #[test]
    fn policy_limits_and_copy_cap_protect_against_header_lies() {
        assert_eq!(
            validate_entry_policy("big.png", MAX_SINGLE_FILE_BYTES + 1, 1000)
                .unwrap_err()
                .code(),
            "ENTRY_TOO_LARGE"
        );
        assert_eq!(
            validate_entry_policy("bomb.png", MAX_SUSPICIOUS_RATIO_BYTES + 1, 1000)
                .unwrap_err()
                .code(),
            "SUSPICIOUS_COMPRESSION_RATIO"
        );
        assert!(validate_entry_policy("ok.png", 2_000_000, 500_000).is_ok());

        // A stream that yields more bytes than declared: copy_capped never writes past cap+1.
        let mut src: &[u8] = &vec![0xAB; 10_000];
        let mut dst = Vec::new();
        let n = copy_capped(&mut src, &mut dst, 1024).unwrap();
        assert_eq!(n, 1025);
        assert_eq!(dst.len(), 1025);
    }

    #[test]
    fn folder_import_is_read_only_and_natural_sorted() {
        let tmp = TempDirGuard::new("folder-comic");
        for name in ["10.jpg", "2.jpg", "1.jpg", "notes.txt", ".hidden.jpg"] {
            fs::write(tmp.path().join(name), b"img").unwrap();
        }
        let before: Vec<_> = fs::read_dir(tmp.path()).unwrap().collect();
        let fc = list_folder_images(tmp.path()).unwrap();
        assert_eq!(fc.page_paths.len(), 3);
        assert!(fc.page_paths[0].ends_with("1.jpg"));
        assert!(fc.page_paths[1].ends_with("2.jpg"));
        assert!(fc.page_paths[2].ends_with("10.jpg"));
        let after: Vec<_> = fs::read_dir(tmp.path()).unwrap().collect();
        assert_eq!(
            before.len(),
            after.len(),
            "folder must not gain or lose files"
        );
        assert_eq!(
            list_folder_images(&tmp.path().join("nope"))
                .unwrap_err()
                .code(),
            "FOLDER_NOT_FOUND"
        );
    }
}
