//! Shared domain model for both content tracks (50/50: novel text and comic images).
//!
//! Progress locators are tagged by unit so a text character offset can never be
//! confused with a comic page index. Persisted business truth lives in storage.

use serde::{Deserialize, Serialize};
use std::fmt;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum ContentKind {
    Text,
    Image,
}

impl ContentKind {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::Text => "text",
            Self::Image => "image",
        }
    }

    pub fn from_name(value: &str) -> Option<Self> {
        match value {
            "text" => Some(Self::Text),
            "image" => Some(Self::Image),
            _ => None,
        }
    }
}

impl fmt::Display for ContentKind {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        f.write_str(self.as_str())
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Serialize, Deserialize)]
#[serde(tag = "unit", rename_all = "snake_case")]
pub enum Locator {
    CharOffset { char_offset: u32 },
    PageOffset { page_index: u32, page_ratio: f32 },
}

impl Locator {
    pub fn unit_name(self) -> &'static str {
        match self {
            Self::CharOffset { .. } => "char_offset",
            Self::PageOffset { .. } => "page_offset",
        }
    }

    pub fn natural_kind(self) -> ContentKind {
        match self {
            Self::CharOffset { .. } => ContentKind::Text,
            Self::PageOffset { .. } => ContentKind::Image,
        }
    }

    pub fn validate(self) -> Result<(), DomainError> {
        if let Self::PageOffset { page_ratio, .. } = self
            && (!page_ratio.is_finite() || !(0.0..=1.0).contains(&page_ratio))
        {
            return Err(DomainError::InvalidPageRatio);
        }
        Ok(())
    }
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct BookRecord {
    pub id: String,
    pub kind: ContentKind,
    pub title: String,
    #[serde(default)]
    pub author: Option<String>,
    #[serde(default)]
    pub source_path: Option<String>,
    #[serde(default)]
    pub asset_dir: Option<String>,
    #[serde(default)]
    pub cover_path: Option<String>,
    pub chapter_count: u32,
    #[serde(default)]
    pub page_count_total: Option<u64>,
    #[serde(default)]
    pub char_count_total: Option<u64>,
    pub created_at_ms: i64,
    pub updated_at_ms: i64,
    #[serde(default)]
    pub last_read_at_ms: Option<i64>,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ChapterRecord {
    pub book_id: String,
    pub chapter_index: u32,
    pub title: String,
    pub char_count: u64,
    #[serde(default)]
    pub content_text: String,
    pub page_count: u32,
    #[serde(default)]
    pub pages: Vec<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct ChapterMeta {
    pub chapter_index: u32,
    pub title: String,
    pub char_count: u64,
    pub page_count: u32,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ProgressRecord {
    pub book_id: String,
    pub kind: ContentKind,
    pub chapter_index: u32,
    pub locator: Locator,
    pub updated_at_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct BookmarkRecord {
    pub id: String,
    pub book_id: String,
    pub chapter_index: u32,
    pub locator: Locator,
    pub label: String,
    pub created_at_ms: i64,
}

#[derive(Debug, Clone, PartialEq)]
pub enum DomainError {
    LocatorKindMismatch {
        expected: ContentKind,
        got: ContentKind,
    },
    InvalidPageRatio,
    OffsetOutOfBounds(String),
}

impl DomainError {
    pub fn code(&self) -> &'static str {
        match self {
            Self::LocatorKindMismatch { .. } => "LOCATOR_KIND_MISMATCH",
            Self::InvalidPageRatio => "INVALID_PAGE_RATIO",
            Self::OffsetOutOfBounds(_) => "OFFSET_OUT_OF_BOUNDS",
        }
    }
}

impl fmt::Display for DomainError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            Self::LocatorKindMismatch { expected, got } => {
                write!(
                    f,
                    "进度定位单位与作品类型不匹配：作品是 {expected}，定位是 {got}"
                )
            }
            Self::InvalidPageRatio => f.write_str("页内位置比例必须在 0 到 1 之间且为有限数值"),
            Self::OffsetOutOfBounds(msg) => write!(f, "进度位置超出范围：{msg}"),
        }
    }
}

impl std::error::Error for DomainError {}

pub fn validate_locator(
    kind: ContentKind,
    locator: Locator,
    chapter_bounds: Option<(u64, u32)>,
) -> Result<(), DomainError> {
    locator.validate()?;
    if locator.natural_kind() != kind {
        return Err(DomainError::LocatorKindMismatch {
            expected: kind,
            got: locator.natural_kind(),
        });
    }
    if let Some((char_count, page_count)) = chapter_bounds {
        match locator {
            Locator::CharOffset { char_offset } => {
                if u64::from(char_offset) > char_count {
                    return Err(DomainError::OffsetOutOfBounds(format!(
                        "字符偏移 {char_offset} 超过本章总字数 {char_count}"
                    )));
                }
            }
            Locator::PageOffset { page_index, .. } => {
                if page_count == 0 || page_index >= page_count {
                    return Err(DomainError::OffsetOutOfBounds(format!(
                        "页码 {page_index} 超出本章页数范围（共 {page_count} 页）"
                    )));
                }
            }
        }
    }
    Ok(())
}

pub fn stable_id(prefix: &str, material: &str) -> String {
    let mut hash: u64 = 0xcbf29ce484222325;
    for byte in prefix
        .as_bytes()
        .iter()
        .chain(b":")
        .chain(material.as_bytes())
    {
        hash ^= u64::from(*byte);
        hash = hash.wrapping_mul(0x100000001b3);
    }
    format!("{prefix}-{hash:016x}")
}

pub fn stable_book_id(kind: ContentKind, source_key: &str) -> String {
    stable_id(kind.as_str(), source_key)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn locator_json_is_tagged_and_roundtrips() {
        let c = Locator::CharOffset { char_offset: 42 };
        let s = serde_json::to_string(&c).unwrap();
        assert_eq!(s, "{\"unit\":\"char_offset\",\"char_offset\":42}");
        assert_eq!(serde_json::from_str::<Locator>(&s).unwrap(), c);

        let p = Locator::PageOffset {
            page_index: 3,
            page_ratio: 0.5,
        };
        let ps = serde_json::to_string(&p).unwrap();
        assert_eq!(serde_json::from_str::<Locator>(&ps).unwrap(), p);
    }

    #[test]
    fn text_rejects_page_locator_and_image_rejects_char_locator() {
        let page = Locator::PageOffset {
            page_index: 0,
            page_ratio: 0.0,
        };
        assert!(matches!(
            validate_locator(ContentKind::Text, page, Some((1000, 0))),
            Err(DomainError::LocatorKindMismatch { .. })
        ));
        let ch = Locator::CharOffset { char_offset: 10 };
        assert!(matches!(
            validate_locator(ContentKind::Image, ch, Some((0, 20))),
            Err(DomainError::LocatorKindMismatch { .. })
        ));
    }

    #[test]
    fn bounds_and_ratio_edges_are_enforced() {
        assert!(
            validate_locator(
                ContentKind::Text,
                Locator::CharOffset { char_offset: 1000 },
                Some((1000, 0))
            )
            .is_ok()
        );
        assert!(
            validate_locator(
                ContentKind::Text,
                Locator::CharOffset { char_offset: 1001 },
                Some((1000, 0))
            )
            .is_err()
        );
        for ratio in [-0.01, 1.01, f32::NAN, f32::INFINITY] {
            assert!(
                validate_locator(
                    ContentKind::Image,
                    Locator::PageOffset {
                        page_index: 0,
                        page_ratio: ratio
                    },
                    Some((0, 10))
                )
                .is_err()
            );
        }
        assert!(
            validate_locator(
                ContentKind::Image,
                Locator::PageOffset {
                    page_index: 9,
                    page_ratio: 1.0
                },
                Some((0, 10))
            )
            .is_ok()
        );
        assert!(
            validate_locator(
                ContentKind::Image,
                Locator::PageOffset {
                    page_index: 10,
                    page_ratio: 0.0
                },
                Some((0, 10))
            )
            .is_err()
        );
        assert!(
            validate_locator(
                ContentKind::Image,
                Locator::PageOffset {
                    page_index: 0,
                    page_ratio: 0.0
                },
                Some((0, 0))
            )
            .is_err()
        );
    }

    #[test]
    fn stable_id_is_deterministic_and_kind_scoped() {
        assert_eq!(
            stable_book_id(ContentKind::Text, "/a/b.txt"),
            stable_book_id(ContentKind::Text, "/a/b.txt")
        );
        assert_ne!(
            stable_book_id(ContentKind::Text, "/a/b.txt"),
            stable_book_id(ContentKind::Image, "/a/b.txt")
        );
    }
}
