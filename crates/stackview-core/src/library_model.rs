//! Minimal library domain model for the StackView novel prototype.
//!
//! Presentation-facing subset of the shared domain described in
//! docs/research/source-contract-v2.md. It carries no network or database
//! dependency, and UIs must not construct it from raw source JSON.

use serde::Serialize;

/// A stable, opaque source-scoped reference to a book.
#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
pub struct BookRef {
    pub source_id: String,
    pub book_id: String,
}

/// A book row shown in the library, search, or a list.
#[derive(Debug, Clone, PartialEq, Serialize)]
pub struct BookSummary {
    pub book_ref: BookRef,
    pub title: String,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub author: Option<String>,
    /// Display-only text. Never used for ordering or equality.
    #[serde(skip_serializing_if = "Option::is_none")]
    pub number_label: Option<String>,
    /// Local-only reading marker. `None` means unknown, not empty.
    #[serde(skip_serializing_if = "Option::is_none")]
    pub reading_position: Option<ReadingPosition>,
}

/// Reading position for one book. The unit is chapter + Unicode scalar offset,
/// not a page index: changing font size, theme, or window width must not move
/// the reader to a different sentence.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize)]
pub struct ReadingPosition {
    pub chapter_index: u32,
    /// 0-based offset in Unicode scalar values from the start of the chapter.
    pub char_offset: u32,
}

impl ReadingPosition {
    /// A persisted offset is valid only inside the current chapter length.
    pub fn is_within(self, chapter_chars: u32) -> bool {
        self.char_offset <= chapter_chars
    }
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
    pub summary: BookSummary,
    pub state: LibraryState,
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn book_ref_requires_source_scope() {
        let book_ref = BookRef {
            source_id: "local".to_string(),
            book_id: "lamp".to_string(),
        };
        assert_eq!(book_ref.source_id, "local");
        assert_eq!(book_ref.book_id, "lamp");
    }

    #[test]
    fn reading_position_is_bounded_by_chapter_length() {
        let position = ReadingPosition {
            chapter_index: 2,
            char_offset: 400,
        };
        assert!(position.is_within(1200));
        assert!(!position.is_within(399));
    }
}
