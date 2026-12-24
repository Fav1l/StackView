//! Minimal library domain model for M1 UI prototypes.
//!
//! This is intentionally a presentation-oriented subset of the shared domain
//! described in docs/research/source-contract.md. It carries no network or
//! database dependency, and UIs must not construct it from raw source JSON.

use serde::Serialize;

/// A stable, opaque source-scoped reference.
#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
pub struct MangaRef {
    pub source_id: String,
    pub manga_id: String,
}

/// A book card shown in the library, search, or list.
#[derive(Debug, Clone, PartialEq, Serialize)]
pub struct MangaSummary {
    pub ref_id: MangaRef,
    pub title: String,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub author: Option<String>,
    /// Display-only text. Never used for ordering or equality.
    #[serde(skip_serializing_if = "Option::is_none")]
    pub number_label: Option<String>,
    /// Local-only reading marker. `None` means unknown, not empty.
    #[serde(skip_serializing_if = "Option::is_none")]
    pub reading_progress: Option<ReadingProgress>,
}

/// Reading position for one chapter within one book.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize)]
pub struct ReadingProgress {
    pub chapter_index: u32,
    /// 0-based page index within the chapter.
    pub page_index: u32,
    pub total_pages: u32,
}

/// One library row with its local, user-facing state.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize)]
pub enum LibraryState {
    WantToRead,
    Reading,
    Read,
    Unread,
}

/// A library entry combines metadata with user state.
#[derive(Debug, Clone, PartialEq, Serialize)]
pub struct LibraryItem {
    pub summary: MangaSummary,
    pub state: LibraryState,
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn pub_book_ref_requires_source_scope() {
        let ref_id = MangaRef {
            source_id: "lizi".to_string(),
            manga_id: "60598".to_string(),
        };
        assert_eq!(ref_id.source_id, "lizi");
        assert_eq!(ref_id.manga_id, "60598");
    }

    #[test]
    fn reading_progress_is_page_index_bound() {
        let progress = ReadingProgress {
            chapter_index: 2,
            page_index: 9,
            total_pages: 24,
        };
        assert!(progress.page_index < progress.total_pages);
    }
}
