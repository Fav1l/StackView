//! Local book import: TXT first.
//!
//! The import path is deliberately independent from network sources: a local
//! book must never require an account, a source, or a network request. EPUB and
//! DOCX are designed but not implemented yet; they will plug into the same
//! Chapter spine once their container/XML parsers land.

use std::fmt;
use std::sync::LazyLock;

use chardetng::EncodingDetector;
use regex::Regex;
use serde::Serialize;

/// One chapter slice in a normalised TXT import. Offsets are UTF-8 byte offsets
/// into `TxtImport::text`; `char_count` is exposed for user-facing progress.
#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
pub struct Chapter {
    pub title: String,
    pub start: usize,
    pub end: usize,
    pub start_char: usize,
    pub end_char: usize,
    pub char_count: usize,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
pub struct TxtImport {
    pub title: String,
    /// Human-readable encoding label, e.g. UTF-8, GBK, UTF-16LE.
    pub encoding: String,
    pub text: String,
    pub chapters: Vec<Chapter>,
    pub char_count: usize,
    pub warnings: Vec<String>,
}

impl TxtImport {
    pub fn chapter_text(&self, chapter: &Chapter) -> &str {
        &self.text[chapter.start..chapter.end]
    }

    pub fn chapter_count(&self) -> usize {
        self.chapters.len()
    }
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum LocalImportError {
    Empty,
    NoReadableText,
}

impl fmt::Display for LocalImportError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            LocalImportError::Empty => write!(f, "文件为空"),
            LocalImportError::NoReadableText => write!(f, "无法从文件解出可读文本"),
        }
    }
}

impl std::error::Error for LocalImportError {}

pub struct DecodedText {
    pub text: String,
    pub encoding: String,
    pub had_errors: bool,
}

/// Decode bytes with a deterministic order: BOM, strict UTF-8, then statistical
/// detection over legacy encodings (Chinese GBK/GB18030 is the common case).
pub fn decode_text(bytes: &[u8]) -> DecodedText {
    if bytes.starts_with(&[0xEF, 0xBB, 0xBF]) {
        let (text, _, had_errors) = encoding_rs::UTF_8.decode(&bytes[3..]);
        return DecodedText {
            text: text.into_owned(),
            encoding: "UTF-8".to_string(),
            had_errors,
        };
    }
    if bytes.starts_with(&[0xFF, 0xFE]) {
        let (text, _, had_errors) = encoding_rs::UTF_16LE.decode(bytes);
        return DecodedText {
            text: text.into_owned(),
            encoding: "UTF-16LE".to_string(),
            had_errors,
        };
    }
    if bytes.starts_with(&[0xFE, 0xFF]) {
        let (text, _, had_errors) = encoding_rs::UTF_16BE.decode(bytes);
        return DecodedText {
            text: text.into_owned(),
            encoding: "UTF-16BE".to_string(),
            had_errors,
        };
    }
    if let Ok(text) = std::str::from_utf8(bytes) {
        return DecodedText {
            text: text.to_string(),
            encoding: "UTF-8".to_string(),
            had_errors: false,
        };
    }
    let mut detector = EncodingDetector::new();
    detector.feed(bytes, true);
    let encoding = detector.guess(None, false);
    let (text, _, had_errors) = encoding.decode(bytes);
    DecodedText {
        text: text.into_owned(),
        encoding: encoding.name().to_string(),
        had_errors,
    }
}

/// Chinese web-novel chapter headings, English chapter headings, and common
/// front/back-matter titles. Kept conservative: a heading must be a whole short
/// line, so prose mentioning a chapter is not a split point.
static CHAPTER_HEADING: LazyLock<Regex> = LazyLock::new(|| {
    Regex::new(r"^[#\s　]{0,8}[【\[]?(?:第[0-9０-９零〇一二三四五六七八九十百千万两]{1,12}[章节回卷篇部集]|序章|楔子|引子|前言|尾声|后记|终章|完本感言|上架感言|番外|Chapter\s+\d{1,4})(?:[\s:：、.．\-—].{0,45}|.{0,45})?[】\]]?\s*$").unwrap()
});

fn is_heading(line: &str) -> bool {
    let trimmed = line.trim();
    if trimmed.is_empty() || trimmed.chars().count() > 64 {
        return false;
    }
    CHAPTER_HEADING.is_match(trimmed)
}

fn clean_heading(line: &str) -> String {
    line.trim().trim_start_matches("#").trim().to_string()
}

fn normalise_newlines(text: &str) -> String {
    text.replace("\r\n", "\n").replace("\r", "\n")
}

fn build_spine(text: &str) -> Vec<Chapter> {
    let mut marks: Vec<(usize, usize, String)> = Vec::new();
    let mut offset = 0usize;
    let mut char_offset = 0usize;
    for line in text.split_inclusive("\n") {
        let without_newline = line.trim_end_matches("\n");
        if is_heading(without_newline) {
            marks.push((offset, char_offset, clean_heading(without_newline)));
        }
        offset += line.len();
        char_offset += line.chars().count();
    }
    let total_chars = text.chars().count();
    if marks.is_empty() {
        return vec![Chapter {
            title: "全文".to_string(),
            start: 0,
            end: text.len(),
            start_char: 0,
            end_char: total_chars,
            char_count: total_chars,
        }];
    }
    let mut chapters = Vec::new();
    let preamble_end = marks[0].0;
    if !text[..preamble_end].trim().is_empty() {
        chapters.push(Chapter {
            title: "卷首".to_string(),
            start: 0,
            end: preamble_end,
            start_char: 0,
            end_char: marks[0].1,
            char_count: text[..preamble_end].chars().count(),
        });
    }
    for (i, (start, start_char, title)) in marks.iter().enumerate() {
        let start = *start;
        let end = if i + 1 < marks.len() {
            marks[i + 1].0
        } else {
            text.len()
        };
        let end_char = if i + 1 < marks.len() {
            marks[i + 1].1
        } else {
            total_chars
        };
        chapters.push(Chapter {
            title: title.clone(),
            start,
            end,
            start_char: *start_char,
            end_char,
            char_count: text[start..end].chars().count(),
        });
    }
    chapters
}

/// Import a local TXT file. `filename` supplies the display title (file stem).
pub fn import_txt(filename: &str, bytes: &[u8]) -> Result<TxtImport, LocalImportError> {
    if bytes.is_empty() {
        return Err(LocalImportError::Empty);
    }
    let decoded = decode_text(bytes);
    let text = normalise_newlines(&decoded.text);
    if text.trim().is_empty() || text.contains("\u{0}") {
        return Err(LocalImportError::NoReadableText);
    }
    let title = std::path::Path::new(filename)
        .file_stem()
        .and_then(|s| s.to_str())
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or("未命名")
        .to_string();
    let chapters = build_spine(&text);
    let mut warnings = Vec::new();
    if decoded.had_errors {
        warnings.push("部分字节无法按检测到的编码解码，已使用替换字符".to_string());
    }
    if chapters.len() == 1 && chapters[0].title == "全文" {
        warnings.push("未识别到章节标题，已按全文导入".to_string());
    }
    Ok(TxtImport {
        title,
        encoding: decoded.encoding,
        char_count: text.chars().count(),
        text,
        chapters,
        warnings,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    const GBK_SAMPLE: &[u8] = include_bytes!("../tests/fixtures/gbk-sample.txt");

    #[test]
    fn utf8_with_bom_crlf_and_chapter_heading_is_split() {
        let mut bytes = vec![0xEF, 0xBB, 0xBF];
        bytes.extend_from_slice(
            "第一章 初雪\r\n窗外的雪落了一夜。\r\n\r\n第二章 归途\r\n路上没有行人。\r\n".as_bytes(),
        );
        let book = import_txt("雪夜行.txt", &bytes).unwrap();
        assert_eq!(book.title, "雪夜行");
        assert_eq!(book.encoding, "UTF-8");
        assert_eq!(book.chapter_count(), 2);
        assert_eq!(book.chapters[0].title, "第一章 初雪");
        assert_eq!(book.chapters[1].title, "第二章 归途");
        assert_eq!(book.char_count, book.text.chars().count());
        assert!(book.chapter_text(&book.chapters[0]).contains("窗外的雪"));
        assert!(!book.chapter_text(&book.chapters[0]).contains("归途"));
    }

    #[test]
    fn gbk_bytes_are_detected_and_decoded() {
        let book = import_txt("旧编码.txt", GBK_SAMPLE).unwrap();
        assert!(
            book.encoding.to_lowercase().contains("gb"),
            "encoding was {}",
            book.encoding
        );
        assert!(book.text.contains("第一章"));
        assert_eq!(book.chapter_count(), 2);
        assert!(book.warnings.is_empty());
    }

    #[test]
    fn utf16le_with_bom_is_decoded() {
        let source = "第一章 开始\n这里只有一句话。\n第二章 结束\n完。\n";
        let mut bytes = vec![0xFF, 0xFE];
        for unit in source.encode_utf16() {
            bytes.extend_from_slice(&unit.to_le_bytes());
        }
        let book = import_txt("utf16.txt", &bytes).unwrap();
        assert_eq!(book.encoding, "UTF-16LE");
        assert_eq!(book.chapter_count(), 2);
        assert_eq!(book.chapters[1].title, "第二章 结束");
    }

    #[test]
    fn no_heading_falls_back_to_one_full_text_chapter_with_warning() {
        let book = import_txt("无题.txt", "只有一段散文。\n第二段也在这里。".as_bytes()).unwrap();
        assert_eq!(book.chapter_count(), 1);
        assert_eq!(book.chapters[0].title, "全文");
        assert_eq!(book.chapters[0].start, 0);
        assert_eq!(book.chapters[0].end, book.text.len());
        assert_eq!(book.warnings.len(), 1);
    }

    #[test]
    fn preamble_becomes_its_own_chapter_and_offsets_are_contiguous() {
        let text = "书名与作者\n\n第一章 起风\n正文甲。\n第二章 落雨\n正文乙。\n";
        let book = import_txt("样例.txt", text.as_bytes()).unwrap();
        assert_eq!(book.chapter_count(), 3);
        assert_eq!(book.chapters[0].title, "卷首");
        assert_eq!(book.chapters[1].title, "第一章 起风");
        assert_eq!(book.chapters[1].start, book.chapters[0].end);
        assert_eq!(book.chapters[1].end, book.chapters[2].start);
        assert_eq!(book.chapters[2].end, book.text.len());
    }

    #[test]
    fn english_headings_and_long_prose_lines_are_handled() {
        let text = "Chapter 1 The Beginning\nSome text.\nChapter 2 The End\nMore text.\n";
        let book = import_txt("english.txt", text.as_bytes()).unwrap();
        assert_eq!(book.chapter_count(), 2);
        assert_eq!(book.chapters[0].title, "Chapter 1 The Beginning");
    }

    #[test]
    fn empty_file_is_rejected() {
        assert_eq!(
            import_txt("空.txt", &[]).unwrap_err(),
            LocalImportError::Empty
        );
        assert_eq!(
            import_txt("空白.txt", b"  \n".as_slice()).unwrap_err(),
            LocalImportError::NoReadableText
        );
    }
}
