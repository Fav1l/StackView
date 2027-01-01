//! SQLite persistence: WAL user library DB separated from disposable cache DB.
//!
//! library.db holds books, chapters, reading progress, bookmarks and settings.
//! cache.db holds page-manifest and image cache indexes only.
//! clear_cache() never touches library.db or imported/ (verified by tests).

use crate::domain::{
    BookRecord, BookmarkRecord, ChapterMeta, ChapterRecord, ContentKind, DomainError, Locator,
    ProgressRecord, validate_locator,
};
use rusqlite::{Connection, OptionalExtension, Row, params};
use std::fmt;
use std::fs;
use std::path::{Path, PathBuf};

pub const SCHEMA_VERSION: i64 = 4;

/// rusqlite 行元组别名（clippy type_complexity 缓解）。
type OnlineBookRow = (String, String, String, String, String, String, String, i64);

#[derive(Debug)]
pub enum StorageError {
    Sqlite(rusqlite::Error),
    Json(serde_json::Error),
    Io(std::io::Error),
    Domain(DomainError),
    SchemaTooNew { found: i64, supported: i64 },
    BookNotFound(String),
    ChapterNotFound(String),
}

impl StorageError {
    pub fn code(&self) -> &'static str {
        match self {
            Self::Sqlite(_) => "DB_ERROR",
            Self::Json(_) => "JSON_ERROR",
            Self::Io(_) => "IO_ERROR",
            Self::Domain(e) => e.code(),
            Self::SchemaTooNew { .. } => "SCHEMA_TOO_NEW",
            Self::BookNotFound(_) => "BOOK_NOT_FOUND",
            Self::ChapterNotFound(_) => "CHAPTER_NOT_FOUND",
        }
    }
}

impl fmt::Display for StorageError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            Self::Sqlite(e) => write!(f, "数据库操作失败：{e}"),
            Self::Json(e) => write!(f, "数据序列化失败：{e}"),
            Self::Io(e) => write!(f, "文件读写失败：{e}"),
            Self::Domain(e) => write!(f, "{e}"),
            Self::SchemaTooNew { found, supported } => {
                write!(
                    f,
                    "数据库版本 {found} 高于本版本支持的 {supported}，已停止以防破坏数据"
                )
            }
            Self::BookNotFound(id) => write!(f, "书架中不存在该作品（{id}）"),
            Self::ChapterNotFound(msg) => write!(f, "找不到对应章节：{msg}"),
        }
    }
}
impl std::error::Error for StorageError {}
impl From<rusqlite::Error> for StorageError {
    fn from(e: rusqlite::Error) -> Self {
        Self::Sqlite(e)
    }
}
impl From<serde_json::Error> for StorageError {
    fn from(e: serde_json::Error) -> Self {
        Self::Json(e)
    }
}
impl From<std::io::Error> for StorageError {
    fn from(e: std::io::Error) -> Self {
        Self::Io(e)
    }
}
impl From<DomainError> for StorageError {
    fn from(e: DomainError) -> Self {
        Self::Domain(e)
    }
}

pub fn now_ms() -> i64 {
    std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

pub struct Storage {
    user: Connection,
    cache: Connection,
    root_dir: PathBuf,
}

impl Storage {
    pub fn open(root_dir: impl AsRef<Path>) -> Result<Self, StorageError> {
        let root = root_dir.as_ref().to_path_buf();
        fs::create_dir_all(root.join("db"))?;
        fs::create_dir_all(root.join("imported"))?;
        fs::create_dir_all(root.join("cache"))?;
        let user = Connection::open(root.join("db").join("library.db"))?;
        let cache = Connection::open(root.join("db").join("cache.db"))?;
        let storage = Self {
            user,
            cache,
            root_dir: root,
        };
        storage.migrate()?;
        Ok(storage)
    }

    pub fn root_dir(&self) -> &Path {
        &self.root_dir
    }
    pub fn user_db_path(&self) -> PathBuf {
        self.root_dir.join("db").join("library.db")
    }
    pub fn cache_db_path(&self) -> PathBuf {
        self.root_dir.join("db").join("cache.db")
    }

    fn configure(conn: &Connection) -> Result<(), StorageError> {
        conn.execute_batch(
            "PRAGMA journal_mode=WAL; PRAGMA foreign_keys=ON; PRAGMA synchronous=NORMAL; PRAGMA busy_timeout=5000;",
        )?;
        Ok(())
    }

    fn migrate(&self) -> Result<(), StorageError> {
        Self::configure(&self.user)?;
        Self::configure(&self.cache)?;

        let user_version: i64 = self
            .user
            .pragma_query_value(None, "user_version", |r| r.get(0))?;
        if user_version > SCHEMA_VERSION {
            return Err(StorageError::SchemaTooNew {
                found: user_version,
                supported: SCHEMA_VERSION,
            });
        }
        if user_version < 1 {
            let tx = self.user.unchecked_transaction()?;
            tx.execute_batch(
                "CREATE TABLE books (
                    id TEXT PRIMARY KEY,
                    kind TEXT NOT NULL CHECK(kind IN ('text', 'image')),
                    title TEXT NOT NULL,
                    author TEXT,
                    source_path TEXT UNIQUE,
                    asset_dir TEXT,
                    cover_path TEXT,
                    chapter_count INTEGER NOT NULL DEFAULT 0,
                    page_count_total INTEGER,
                    char_count_total INTEGER,
                    created_at_ms INTEGER NOT NULL,
                    updated_at_ms INTEGER NOT NULL,
                    last_read_at_ms INTEGER
                );
                CREATE INDEX idx_books_kind ON books(kind);
                CREATE INDEX idx_books_last_read ON books(last_read_at_ms);

                CREATE TABLE chapters (
                    book_id TEXT NOT NULL,
                    chapter_index INTEGER NOT NULL,
                    title TEXT NOT NULL,
                    char_count INTEGER NOT NULL DEFAULT 0,
                    content_text TEXT NOT NULL DEFAULT '',
                    page_count INTEGER NOT NULL DEFAULT 0,
                    pages_json TEXT NOT NULL DEFAULT '[]',
                    PRIMARY KEY (book_id, chapter_index),
                    FOREIGN KEY (book_id) REFERENCES books(id) ON DELETE CASCADE
                );

                CREATE TABLE reading_progress (
                    book_id TEXT PRIMARY KEY,
                    kind TEXT NOT NULL CHECK(kind IN ('text', 'image')),
                    chapter_index INTEGER NOT NULL,
                    locator_json TEXT NOT NULL,
                    updated_at_ms INTEGER NOT NULL,
                    FOREIGN KEY (book_id) REFERENCES books(id) ON DELETE CASCADE
                );

                CREATE TABLE bookmarks (
                    id TEXT PRIMARY KEY,
                    book_id TEXT NOT NULL,
                    chapter_index INTEGER NOT NULL,
                    locator_json TEXT NOT NULL,
                    label TEXT NOT NULL DEFAULT '',
                    created_at_ms INTEGER NOT NULL,
                    FOREIGN KEY (book_id) REFERENCES books(id) ON DELETE CASCADE
                );
                CREATE INDEX idx_bookmarks_book ON bookmarks(book_id, chapter_index);

                CREATE TABLE settings (
                    key TEXT PRIMARY KEY,
                    value_json TEXT NOT NULL,
                    updated_at_ms INTEGER NOT NULL
                );",
            )?;
            tx.pragma_update(None, "user_version", SCHEMA_VERSION)?;
            tx.commit()?;
        }

        if user_version < 2 {
            // v2: per-book style override (M2.3). Global settings stay in `settings`;
            // book-level rows are keyed by book_id and cascade-delete with the book.
            let tx = self.user.unchecked_transaction()?;
            tx.execute_batch(
                "CREATE TABLE book_style (
                    book_id TEXT PRIMARY KEY,
                    style_json TEXT NOT NULL,
                    updated_at_ms INTEGER NOT NULL,
                    FOREIGN KEY (book_id) REFERENCES books(id) ON DELETE CASCADE
                );",
            )?;
            tx.pragma_update(None, "user_version", 2)?;
            tx.commit()?;
        }
        if user_version < 3 {
            // v3: online discovery persistence (M2.4) — 在线书真源与合并历史。
            let tx = self.user.unchecked_transaction()?;
            tx.execute_batch(
                "CREATE TABLE online_books (
                    id TEXT PRIMARY KEY,
                    kind TEXT NOT NULL,
                    platform TEXT NOT NULL,
                    platform_item_id TEXT NOT NULL,
                    title TEXT NOT NULL,
                    cover_url TEXT NOT NULL DEFAULT '',
                    extra_json TEXT NOT NULL DEFAULT '{}',
                    added_at_ms INTEGER NOT NULL
                );
                CREATE INDEX idx_online_books_platform ON online_books(platform, platform_item_id);
                CREATE TABLE online_progress (
                    online_id TEXT PRIMARY KEY,
                    chapter_index INTEGER NOT NULL,
                    in_chapter_json TEXT NOT NULL,
                    updated_at_ms INTEGER NOT NULL,
                    FOREIGN KEY (online_id) REFERENCES online_books(id) ON DELETE CASCADE
                );
                CREATE TABLE reading_history (
                    online_id TEXT PRIMARY KEY,
                    kind TEXT NOT NULL,
                    platform TEXT NOT NULL,
                    title TEXT NOT NULL,
                    cover_url TEXT NOT NULL DEFAULT '',
                    chapter_index INTEGER NOT NULL DEFAULT 0,
                    position_json TEXT NOT NULL DEFAULT '{}',
                    visited_at_ms INTEGER NOT NULL,
                    FOREIGN KEY (online_id) REFERENCES online_books(id) ON DELETE CASCADE
                );
                CREATE INDEX idx_history_visited ON reading_history(visited_at_ms DESC);
                CREATE INDEX idx_history_kind ON reading_history(kind, visited_at_ms DESC);
                ",
            )?;
            tx.pragma_update(None, "user_version", 3)?;
            tx.commit()?;
        }

        if user_version < 4 {
            // v4: 在线书签（不依赖本地 books 行）+ 划线/想法（笔记）。
            let tx = self.user.unchecked_transaction()?;
            tx.execute_batch(
                "CREATE TABLE online_bookmarks (
                    id TEXT PRIMARY KEY,
                    online_id TEXT NOT NULL,
                    chapter_index INTEGER NOT NULL,
                    char_offset INTEGER NOT NULL DEFAULT 0,
                    label TEXT NOT NULL DEFAULT '',
                    created_at_ms INTEGER NOT NULL
                );
                CREATE INDEX idx_online_bookmarks_online ON online_bookmarks(online_id, chapter_index);
                CREATE TABLE highlights (
                    id TEXT PRIMARY KEY,
                    book_key TEXT NOT NULL,
                    chapter_index INTEGER NOT NULL,
                    char_start INTEGER NOT NULL,
                    char_end INTEGER NOT NULL,
                    quote TEXT NOT NULL DEFAULT '',
                    kind TEXT NOT NULL DEFAULT 'underline',
                    thought TEXT NOT NULL DEFAULT '',
                    created_at_ms INTEGER NOT NULL
                );
                CREATE INDEX idx_highlights_book ON highlights(book_key, created_at_ms DESC);
                ",
            )?;
            tx.pragma_update(None, "user_version", 4)?;
            tx.commit()?;
        }

        let cache_version: i64 = self
            .cache
            .pragma_query_value(None, "user_version", |r| r.get(0))?;
        if cache_version < 1 {
            let tx = self.cache.unchecked_transaction()?;
            tx.execute_batch(
                "CREATE TABLE page_manifest_cache (
                    book_id TEXT NOT NULL,
                    chapter_index INTEGER NOT NULL,
                    manifest_json TEXT NOT NULL,
                    updated_at_ms INTEGER NOT NULL,
                    PRIMARY KEY (book_id, chapter_index)
                );
                CREATE TABLE image_cache_index (
                    cache_key TEXT PRIMARY KEY,
                    file_path TEXT NOT NULL,
                    size_bytes INTEGER NOT NULL,
                    last_access_ms INTEGER NOT NULL
                );",
            )?;
            tx.pragma_update(None, "user_version", 1)?;
            tx.commit()?;
        }
        Ok(())
    }

    pub fn upsert_book_with_chapters(
        &self,
        book: &BookRecord,
        chapters: &[ChapterRecord],
    ) -> Result<(), StorageError> {
        if book.kind == ContentKind::Text && chapters.iter().any(|c| c.page_count != 0) {
            return Err(StorageError::Domain(DomainError::LocatorKindMismatch {
                expected: ContentKind::Text,
                got: ContentKind::Image,
            }));
        }
        if book.kind == ContentKind::Image
            && chapters
                .iter()
                .any(|c| c.page_count as usize != c.pages.len())
        {
            return Err(StorageError::ChapterNotFound(
                "漫画章节 page_count 与页面清单长度不一致".into(),
            ));
        }
        let tx = self.user.unchecked_transaction()?;
        tx.execute(
            "INSERT INTO books (id, kind, title, author, source_path, asset_dir, cover_path, chapter_count, page_count_total, char_count_total, created_at_ms, updated_at_ms, last_read_at_ms)
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13)
             ON CONFLICT(id) DO UPDATE SET
               kind=excluded.kind, title=excluded.title, author=excluded.author,
               source_path=excluded.source_path, asset_dir=excluded.asset_dir, cover_path=excluded.cover_path,
               chapter_count=excluded.chapter_count, page_count_total=excluded.page_count_total,
               char_count_total=excluded.char_count_total, updated_at_ms=excluded.updated_at_ms,
               last_read_at_ms=COALESCE(excluded.last_read_at_ms, books.last_read_at_ms)",
            params![
                book.id, book.kind.as_str(), book.title, book.author, book.source_path, book.asset_dir,
                book.cover_path, book.chapter_count as i64, book.page_count_total.map(|v| v as i64),
                book.char_count_total.map(|v| v as i64), book.created_at_ms, book.updated_at_ms,
                book.last_read_at_ms,
            ],
        )?;
        tx.execute("DELETE FROM chapters WHERE book_id = ?1", params![book.id])?;
        for ch in chapters {
            let pages_json = serde_json::to_string(&ch.pages)?;
            tx.execute(
                "INSERT INTO chapters (book_id, chapter_index, title, char_count, content_text, page_count, pages_json)
                 VALUES (?1,?2,?3,?4,?5,?6,?7)",
                params![ch.book_id, ch.chapter_index as i64, ch.title, ch.char_count as i64, ch.content_text, ch.page_count as i64, pages_json],
            )?;
        }
        tx.commit()?;
        Ok(())
    }

    pub fn list_books(&self, kind: Option<ContentKind>) -> Result<Vec<BookRecord>, StorageError> {
        let mut stmt = self.user.prepare(
            "SELECT id, kind, title, author, source_path, asset_dir, cover_path, chapter_count, page_count_total, char_count_total, created_at_ms, updated_at_ms, last_read_at_ms
             FROM books WHERE (?1 IS NULL OR kind = ?1)
             ORDER BY COALESCE(last_read_at_ms, 0) DESC, updated_at_ms DESC, id ASC",
        )?;
        let rows = stmt.query_map(params![kind.map(|k| k.as_str())], map_book)?;
        let mut out = Vec::new();
        for r in rows {
            out.push(r?);
        }
        Ok(out)
    }

    pub fn get_book(&self, book_id: &str) -> Result<Option<BookRecord>, StorageError> {
        let row = self.user.query_row(
            "SELECT id, kind, title, author, source_path, asset_dir, cover_path, chapter_count, page_count_total, char_count_total, created_at_ms, updated_at_ms, last_read_at_ms FROM books WHERE id = ?1",
            params![book_id],
            map_book,
        ).optional()?;
        Ok(row)
    }

    pub fn get_chapter(
        &self,
        book_id: &str,
        chapter_index: u32,
        include_text: bool,
    ) -> Result<Option<ChapterRecord>, StorageError> {
        let row = self.user.query_row(
            "SELECT book_id, chapter_index, title, char_count, content_text, page_count, pages_json FROM chapters WHERE book_id = ?1 AND chapter_index = ?2",
            params![book_id, chapter_index as i64],
            |r| {
                let pages_json: String = r.get(6)?;
                let mut text: String = r.get(4)?;
                if !include_text { text.clear(); }
                let pages: Vec<String> = serde_json::from_str(&pages_json)
                    .map_err(|e| rusqlite::Error::FromSqlConversionFailure(6, rusqlite::types::Type::Text, Box::new(e)))?;
                Ok(ChapterRecord {
                    book_id: r.get(0)?,
                    chapter_index: r.get::<_, i64>(1)? as u32,
                    title: r.get(2)?,
                    char_count: r.get::<_, i64>(3)? as u64,
                    content_text: text,
                    page_count: r.get::<_, i64>(5)? as u32,
                    pages,
                })
            },
        ).optional()?;
        Ok(row)
    }

    pub fn list_chapter_meta(&self, book_id: &str) -> Result<Vec<ChapterMeta>, StorageError> {
        let mut stmt = self.user.prepare(
            "SELECT chapter_index, title, char_count, page_count FROM chapters WHERE book_id = ?1 ORDER BY chapter_index ASC",
        )?;
        let rows = stmt.query_map(params![book_id], |r| {
            Ok(ChapterMeta {
                chapter_index: r.get::<_, i64>(0)? as u32,
                title: r.get(1)?,
                char_count: r.get::<_, i64>(2)? as u64,
                page_count: r.get::<_, i64>(3)? as u32,
            })
        })?;
        let mut out = Vec::new();
        for r in rows {
            out.push(r?);
        }
        Ok(out)
    }

    /// 本地书全文搜索：每章取第一个命中，返回章索引、章名、摘要与字符偏移。
    ///
    /// 用 `instr()` 而不是 `LIKE`：`LIKE` 需要预先转义 `%` / `_`，而 `instr` 是纯子串查找。
    /// 返回的 `offset` 是 **Unicode 字符**偏移，与正文 `content_text` 的 charOffset 口径一致
    /// （不是字节偏移，否则中文定位会漂）。
    pub fn search_chapters(
        &self,
        book_id: &str,
        q: &str,
        limit: usize,
    ) -> Result<Vec<serde_json::Value>, StorageError> {
        let query = q.trim();
        if query.is_empty() {
            return Ok(Vec::new());
        }
        let mut stmt = self.user.prepare(
            "SELECT chapter_index, title, content_text FROM chapters
             WHERE book_id = ?1 AND instr(content_text, ?2) > 0
             ORDER BY chapter_index ASC LIMIT ?3",
        )?;
        let rows = stmt.query_map(params![book_id, query, limit as i64], |r| {
            Ok((
                r.get::<_, i64>(0)?,
                r.get::<_, String>(1)?,
                r.get::<_, String>(2)?,
            ))
        })?;
        let mut out = Vec::new();
        for row in rows {
            let (chapter_index, title, text) = row?;
            let Some(byte_pos) = text.find(query) else {
                continue;
            };
            let chars: Vec<char> = text.chars().collect();
            let at = text[..byte_pos].chars().count();
            let start = at.saturating_sub(28);
            let end = (at + query.chars().count() + 42).min(chars.len());
            let snippet: String = chars[start..end]
                .iter()
                .collect::<String>()
                .replace('\n', " ");
            out.push(serde_json::json!({
                "chapter_index": chapter_index,
                "title": title,
                "snippet": snippet,
                "offset": at,
            }));
        }
        Ok(out)
    }

    pub fn save_progress(&self, rec: &ProgressRecord) -> Result<(), StorageError> {
        let tx = self.user.unchecked_transaction()?;
        let book_kind_str: Option<String> = tx
            .query_row(
                "SELECT kind FROM books WHERE id = ?1",
                params![rec.book_id],
                |r| r.get(0),
            )
            .optional()?;
        let Some(bk) = book_kind_str else {
            return Err(StorageError::BookNotFound(rec.book_id.clone()));
        };
        let book_kind = ContentKind::from_name(&bk)
            .ok_or_else(|| StorageError::BookNotFound(format!("未知类型 {bk}")))?;
        if book_kind != rec.kind {
            return Err(StorageError::Domain(DomainError::LocatorKindMismatch {
                expected: book_kind,
                got: rec.kind,
            }));
        }
        let bounds: Option<(i64, i64)> = tx.query_row(
            "SELECT char_count, page_count FROM chapters WHERE book_id = ?1 AND chapter_index = ?2",
            params![rec.book_id, rec.chapter_index as i64],
            |r| Ok((r.get(0)?, r.get(1)?)),
        ).optional()?;
        let Some((cc, pc)) = bounds else {
            return Err(StorageError::ChapterNotFound(format!(
                "{} 第 {} 章",
                rec.book_id, rec.chapter_index
            )));
        };
        validate_locator(
            rec.kind,
            rec.locator,
            Some((cc.max(0) as u64, pc.max(0) as u32)),
        )?;
        let locator_json = serde_json::to_string(&rec.locator)?;
        tx.execute(
            "INSERT INTO reading_progress (book_id, kind, chapter_index, locator_json, updated_at_ms)
             VALUES (?1,?2,?3,?4,?5)
             ON CONFLICT(book_id) DO UPDATE SET kind=excluded.kind, chapter_index=excluded.chapter_index, locator_json=excluded.locator_json, updated_at_ms=excluded.updated_at_ms",
            params![rec.book_id, rec.kind.as_str(), rec.chapter_index as i64, locator_json, rec.updated_at_ms],
        )?;
        tx.execute(
            "UPDATE books SET last_read_at_ms = ?2 WHERE id = ?1",
            params![rec.book_id, rec.updated_at_ms],
        )?;
        tx.commit()?;
        Ok(())
    }

    pub fn get_progress(&self, book_id: &str) -> Result<Option<ProgressRecord>, StorageError> {
        let row = self.user.query_row(
            "SELECT book_id, kind, chapter_index, locator_json, updated_at_ms FROM reading_progress WHERE book_id = ?1",
            params![book_id],
            |r| {
                Ok((
                    r.get::<_, String>(0)?,
                    r.get::<_, String>(1)?,
                    r.get::<_, i64>(2)?,
                    r.get::<_, String>(3)?,
                    r.get::<_, i64>(4)?,
                ))
            },
        ).optional()?;
        match row {
            None => Ok(None),
            Some((id, ks, ci, ls, ts)) => {
                let kind = ContentKind::from_name(&ks)
                    .ok_or_else(|| StorageError::ChapterNotFound(format!("未知进度类型 {ks}")))?;
                let locator: Locator = serde_json::from_str(&ls)?;
                Ok(Some(ProgressRecord {
                    book_id: id,
                    kind,
                    chapter_index: ci as u32,
                    locator,
                    updated_at_ms: ts,
                }))
            }
        }
    }

    pub fn save_bookmark(&self, bm: &BookmarkRecord) -> Result<(), StorageError> {
        let book = self
            .get_book(&bm.book_id)?
            .ok_or_else(|| StorageError::BookNotFound(bm.book_id.clone()))?;
        let bounds = self
            .get_chapter(&bm.book_id, bm.chapter_index, false)?
            .map(|c| (c.char_count, c.page_count));
        validate_locator(book.kind, bm.locator, bounds)?;
        let loc_json = serde_json::to_string(&bm.locator)?;
        self.user.execute(
            "INSERT INTO bookmarks (id, book_id, chapter_index, locator_json, label, created_at_ms)
             VALUES (?1,?2,?3,?4,?5,?6)
             ON CONFLICT(id) DO UPDATE SET chapter_index=excluded.chapter_index, locator_json=excluded.locator_json, label=excluded.label",
            params![bm.id, bm.book_id, bm.chapter_index as i64, loc_json, bm.label, bm.created_at_ms],
        )?;
        Ok(())
    }

    pub fn list_bookmarks(&self, book_id: &str) -> Result<Vec<BookmarkRecord>, StorageError> {
        let mut stmt = self.user.prepare(
            "SELECT id, book_id, chapter_index, locator_json, label, created_at_ms FROM bookmarks WHERE book_id = ?1 ORDER BY created_at_ms DESC, id ASC",
        )?;
        let rows = stmt.query_map(params![book_id], |r| {
            let loc_s: String = r.get(3)?;
            let loc: Locator = serde_json::from_str(&loc_s).map_err(|e| {
                rusqlite::Error::FromSqlConversionFailure(
                    3,
                    rusqlite::types::Type::Text,
                    Box::new(e),
                )
            })?;
            Ok(BookmarkRecord {
                id: r.get(0)?,
                book_id: r.get(1)?,
                chapter_index: r.get::<_, i64>(2)? as u32,
                locator: loc,
                label: r.get(4)?,
                created_at_ms: r.get(5)?,
            })
        })?;
        let mut out = Vec::new();
        for r in rows {
            out.push(r?);
        }
        Ok(out)
    }

    pub fn delete_bookmark(&self, id: &str) -> Result<bool, StorageError> {
        let n = self
            .user
            .execute("DELETE FROM bookmarks WHERE id = ?1", params![id])?;
        Ok(n > 0)
    }

    pub fn set_setting(&self, key: &str, value: &serde_json::Value) -> Result<(), StorageError> {
        let s = serde_json::to_string(value)?;
        self.user.execute(
            "INSERT INTO settings (key, value_json, updated_at_ms) VALUES (?1,?2,?3)
             ON CONFLICT(key) DO UPDATE SET value_json=excluded.value_json, updated_at_ms=excluded.updated_at_ms",
            params![key, s, now_ms()],
        )?;
        Ok(())
    }

    pub fn get_setting(&self, key: &str) -> Result<Option<serde_json::Value>, StorageError> {
        let s: Option<String> = self
            .user
            .query_row(
                "SELECT value_json FROM settings WHERE key = ?1",
                params![key],
                |r| r.get(0),
            )
            .optional()?;
        match s {
            Some(raw) => Ok(Some(serde_json::from_str(&raw)?)),
            None => Ok(None),
        }
    }

    fn book_exists(&self, book_id: &str) -> Result<bool, StorageError> {
        let n: i64 = self.user.query_row(
            "SELECT COUNT(*) FROM books WHERE id = ?1",
            params![book_id],
            |r| r.get(0),
        )?;
        Ok(n > 0)
    }
    /// M2.3: per-book reader style override. `style_json` is the platform's opaque
    /// style object; the kernel stores it verbatim (true source in library.db).
    pub fn set_book_style(
        &self,
        book_id: &str,
        style_json: &serde_json::Value,
    ) -> Result<(), StorageError> {
        if !self.book_exists(book_id)? {
            return Err(StorageError::BookNotFound(format!("book {book_id} 不存在")));
        }
        let s = serde_json::to_string(style_json)?;
        self.user.execute(
            "INSERT INTO book_style (book_id, style_json, updated_at_ms) VALUES (?1,?2,?3)
             ON CONFLICT(book_id) DO UPDATE SET style_json=excluded.style_json, updated_at_ms=excluded.updated_at_ms",
            params![book_id, s, now_ms()],
        )?;
        Ok(())
    }

    pub fn get_book_style(&self, book_id: &str) -> Result<Option<serde_json::Value>, StorageError> {
        let raw: Option<String> = self
            .user
            .query_row(
                "SELECT style_json FROM book_style WHERE book_id = ?1",
                params![book_id],
                |r| r.get(0),
            )
            .optional()?;
        match raw {
            Some(s) => Ok(Some(serde_json::from_str(&s)?)),
            None => Ok(None),
        }
    }

    // ---------------- M2.4 在线发现持久化（真源：library.db） ----------------

    /// 打开（或继续读）一个在线书：upsert online_books + 记录历史行。
    #[allow(clippy::too_many_arguments)]
    pub fn record_online_open(
        &self,
        online_id: &str,
        kind: &str,
        platform: &str,
        platform_item_id: &str,
        title: &str,
        cover_url: &str,
        extra_json: &serde_json::Value,
    ) -> Result<(), StorageError> {
        let now = now_ms();
        let extra = serde_json::to_string(extra_json)?;
        self.user.execute(
            "INSERT INTO online_books (id, kind, platform, platform_item_id, title, cover_url, extra_json, added_at_ms)
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8)
             ON CONFLICT(id) DO UPDATE SET title=excluded.title, cover_url=excluded.cover_url, extra_json=excluded.extra_json",
            params![online_id, kind, platform, platform_item_id, title, cover_url, extra, now],
        )?;
        self.user.execute(
            "INSERT INTO reading_history (online_id, kind, platform, title, cover_url, chapter_index, position_json, visited_at_ms)
             VALUES (?1,?2,?3,?4,?5,0,'{}',?6)
             ON CONFLICT(online_id) DO UPDATE SET visited_at_ms=excluded.visited_at_ms, title=excluded.title, cover_url=excluded.cover_url",
            params![online_id, kind, platform, title, cover_url, now],
        )?;
        Ok(())
    }

    pub fn get_online_book(
        &self,
        online_id: &str,
    ) -> Result<Option<serde_json::Value>, StorageError> {
        #[allow(clippy::type_complexity)]
        let raw: Option<OnlineBookRow> = self
            .user
            .query_row(
                "SELECT id, kind, platform, platform_item_id, title, cover_url, extra_json, added_at_ms FROM online_books WHERE id = ?1",
                params![online_id],
                |r| {
                    Ok((r.get(0)?, r.get(1)?, r.get(2)?, r.get(3)?, r.get(4)?, r.get(5)?, r.get(6)?, r.get(7)?))
                },
            )
            .optional()?;
        Ok(raw.map(|(id, kind, platform, platform_item_id, title, cover_url, extra_json, added_at_ms)| {
            serde_json::json!({
                "id": id, "kind": kind, "platform": platform,
                "platform_item_id": platform_item_id, "title": title,
                "cover_url": cover_url,
                "extra": serde_json::from_str::<serde_json::Value>(&extra_json).unwrap_or(serde_json::Value::Null),
                "added_at_ms": added_at_ms,
            })
        }))
    }

    pub fn save_online_progress(
        &self,
        online_id: &str,
        chapter_index: i64,
        in_chapter_json: &serde_json::Value,
    ) -> Result<(), StorageError> {
        let s = serde_json::to_string(in_chapter_json)?;
        self.user.execute(
            "INSERT INTO online_progress (online_id, chapter_index, in_chapter_json, updated_at_ms)
             VALUES (?1,?2,?3,?4)
             ON CONFLICT(online_id) DO UPDATE SET chapter_index=excluded.chapter_index, in_chapter_json=excluded.in_chapter_json, updated_at_ms=excluded.updated_at_ms",
            params![online_id, chapter_index, s, now_ms()],
        )?;
        Ok(())
    }

    pub fn get_online_progress(
        &self,
        online_id: &str,
    ) -> Result<Option<serde_json::Value>, StorageError> {
        let raw: Option<(i64, String, i64)> = self
            .user
            .query_row(
                "SELECT chapter_index, in_chapter_json, updated_at_ms FROM online_progress WHERE online_id = ?1",
                params![online_id],
                |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?)),
            )
            .optional()?;
        Ok(raw.map(|(ch, json, ts)| {
            serde_json::json!({
                "online_id": online_id,
                "chapter_index": ch,
                "in_chapter": serde_json::from_str::<serde_json::Value>(&json).unwrap_or(serde_json::Value::Null),
                "updated_at_ms": ts,
            })
        }))
    }

    // ---------- v4: 在线书签（不依赖本地 books 行） ----------

    pub fn save_online_bookmark(
        &self,
        id: &str,
        online_id: &str,
        chapter_index: i64,
        char_offset: i64,
        label: &str,
    ) -> Result<(), StorageError> {
        self.user.execute(
            "INSERT INTO online_bookmarks (id, online_id, chapter_index, char_offset, label, created_at_ms)
             VALUES (?1,?2,?3,?4,?5,?6)
             ON CONFLICT(id) DO UPDATE SET chapter_index=excluded.chapter_index, char_offset=excluded.char_offset, label=excluded.label",
            params![id, online_id, chapter_index, char_offset, label, now_ms()],
        )?;
        Ok(())
    }

    pub fn list_online_bookmarks(
        &self,
        online_id: &str,
    ) -> Result<Vec<serde_json::Value>, StorageError> {
        let mut stmt = self.user.prepare(
            "SELECT id, online_id, chapter_index, char_offset, label, created_at_ms
             FROM online_bookmarks WHERE online_id = ?1 ORDER BY chapter_index ASC, created_at_ms DESC",
        )?;
        let rows = stmt
            .query_map(params![online_id], |r| {
                Ok(serde_json::json!({
                    "id": r.get::<_, String>(0)?,
                    "online_id": r.get::<_, String>(1)?,
                    "chapter_index": r.get::<_, i64>(2)?,
                    "char_offset": r.get::<_, i64>(3)?,
                    "label": r.get::<_, String>(4)?,
                    "created_at_ms": r.get::<_, i64>(5)?,
                }))
            })?
            .collect::<Result<Vec<_>, _>>()?;
        Ok(rows)
    }

    pub fn delete_online_bookmark(&self, id: &str) -> Result<bool, StorageError> {
        let n = self
            .user
            .execute("DELETE FROM online_bookmarks WHERE id = ?1", params![id])?;
        Ok(n > 0)
    }

    // ---------- v4: 划线 / 想法（笔记） ----------

    #[allow(clippy::too_many_arguments)]
    pub fn save_highlight(
        &self,
        id: &str,
        book_key: &str,
        chapter_index: i64,
        char_start: i64,
        char_end: i64,
        quote: &str,
        kind: &str,
        thought: &str,
    ) -> Result<(), StorageError> {
        self.user.execute(
            "INSERT INTO highlights (id, book_key, chapter_index, char_start, char_end, quote, kind, thought, created_at_ms)
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9)
             ON CONFLICT(id) DO UPDATE SET char_start=excluded.char_start, char_end=excluded.char_end, quote=excluded.quote, kind=excluded.kind, thought=excluded.thought",
            params![id, book_key, chapter_index, char_start, char_end, quote, kind, thought, now_ms()],
        )?;
        Ok(())
    }

    pub fn list_highlights(
        &self,
        book_key: Option<&str>,
    ) -> Result<Vec<serde_json::Value>, StorageError> {
        let map_row = |r: &rusqlite::Row<'_>| {
            Ok(serde_json::json!({
                "id": r.get::<_, String>(0)?,
                "book_key": r.get::<_, String>(1)?,
                "chapter_index": r.get::<_, i64>(2)?,
                "char_start": r.get::<_, i64>(3)?,
                "char_end": r.get::<_, i64>(4)?,
                "quote": r.get::<_, String>(5)?,
                "kind": r.get::<_, String>(6)?,
                "thought": r.get::<_, String>(7)?,
                "created_at_ms": r.get::<_, i64>(8)?,
            }))
        };
        let out = if let Some(k) = book_key {
            let mut stmt = self.user.prepare(
                "SELECT id, book_key, chapter_index, char_start, char_end, quote, kind, thought, created_at_ms
                 FROM highlights WHERE book_key = ?1 ORDER BY created_at_ms DESC",
            )?;
            stmt.query_map(params![k], map_row)?
                .collect::<Result<Vec<_>, _>>()?
        } else {
            let mut stmt = self.user.prepare(
                "SELECT id, book_key, chapter_index, char_start, char_end, quote, kind, thought, created_at_ms
                 FROM highlights ORDER BY created_at_ms DESC",
            )?;
            stmt.query_map([], map_row)?
                .collect::<Result<Vec<_>, _>>()?
        };
        Ok(out)
    }

    /// 「我的 · 笔记」按书聚合：book_key、书名（本地 books / 在线 online_books）、条数、最近时间。
    pub fn highlight_books(&self) -> Result<Vec<serde_json::Value>, StorageError> {
        let mut stmt = self.user.prepare(
            "SELECT h.book_key,
                    COALESCE((SELECT b.title FROM books b WHERE b.id = h.book_key),
                             (SELECT o.title FROM online_books o WHERE o.id = h.book_key),
                             h.book_key) AS title,
                    COUNT(*) AS cnt,
                    MAX(h.created_at_ms) AS ts
             FROM highlights h GROUP BY h.book_key ORDER BY ts DESC",
        )?;
        let rows = stmt
            .query_map([], |r| {
                Ok(serde_json::json!({
                    "book_key": r.get::<_, String>(0)?,
                    "title": r.get::<_, String>(1)?,
                    "count": r.get::<_, i64>(2)?,
                    "updated_at_ms": r.get::<_, i64>(3)?,
                }))
            })?
            .collect::<Result<Vec<_>, _>>()?;
        Ok(rows)
    }

    pub fn delete_highlight(&self, id: &str) -> Result<bool, StorageError> {
        let n = self
            .user
            .execute("DELETE FROM highlights WHERE id = ?1", params![id])?;
        Ok(n > 0)
    }

    /// 合并历史（漫画+小说），kind_filter: "all"/"image"/"text"，按最近访问排序。
    pub fn list_history(
        &self,
        kind_filter: &str,
        limit: i64,
    ) -> Result<Vec<serde_json::Value>, StorageError> {
        let sql = if kind_filter == "all" {
            "SELECT online_id, kind, platform, title, cover_url, chapter_index, position_json, visited_at_ms
             FROM reading_history ORDER BY visited_at_ms DESC LIMIT ?1"
        } else {
            "SELECT online_id, kind, platform, title, cover_url, chapter_index, position_json, visited_at_ms
             FROM reading_history WHERE kind = ?1 ORDER BY visited_at_ms DESC LIMIT ?2"
        };
        let mut stmt = self.user.prepare(sql)?;
        let map = |r: &rusqlite::Row| -> rusqlite::Result<serde_json::Value> {
            let online_id: String = r.get(0)?;
            let kind: String = r.get(1)?;
            let platform: String = r.get(2)?;
            let title: String = r.get(3)?;
            let cover: String = r.get(4)?;
            let ch: i64 = r.get(5)?;
            let pos_raw: String = r.get(6)?;
            let visited: i64 = r.get(7)?;
            Ok(serde_json::json!({
                "online_id": online_id, "kind": kind, "platform": platform,
                "title": title, "cover_url": cover, "chapter_index": ch,
                "position": serde_json::from_str::<serde_json::Value>(&pos_raw).unwrap_or(serde_json::Value::Null),
                "visited_at_ms": visited,
            }))
        };
        let rows = if kind_filter == "all" {
            stmt.query_map(params![limit], map)?
                .collect::<Result<Vec<_>, _>>()?
        } else {
            stmt.query_map(params![kind_filter, limit], map)?
                .collect::<Result<Vec<_>, _>>()?
        };
        Ok(rows)
    }

    /// M2.4-e：在线书落库（复用本地阅读器）。幂等键 = source_path（platform:itemId）。
    /// 小说：写 books(kind=text) + chapters(content_text)。返回 book_id。
    #[allow(clippy::too_many_arguments)]
    pub fn import_online_novel(
        &self,
        platform: &str,
        platform_item_id: &str,
        title: &str,
        author: &str,
        cover_url: &str,
        chapters_data: &[(String, String)], // (title, content)
    ) -> Result<String, StorageError> {
        let source_path = format!("{platform}:{platform_item_id}");
        let now = now_ms();
        // 幂等：已存在直接返回旧 id
        let existing: Option<String> = self
            .user
            .query_row(
                "SELECT id FROM books WHERE source_path = ?1",
                params![source_path],
                |r| r.get(0),
            )
            .optional()?
            .flatten();
        let book_id = match existing {
            Some(id) => {
                self.user.execute(
                    "UPDATE books SET title=?1, updated_at_ms=?2 WHERE id=?3",
                    params![title, now, id],
                )?;
                id
            }
            None => {
                let id = format!("online-{platform}-{platform_item_id}");
                self.user.execute(
                    "INSERT INTO books (id, kind, title, author, source_path, chapter_count, created_at_ms, updated_at_ms)
                     VALUES (?1, 'text', ?2, ?3, ?4, ?5, ?6, ?6)",
                    params![id, title, if author.is_empty() { None } else { Some(author.to_string()) }, source_path, chapters_data.len() as i64, now],
                )?;
                id
            }
        };
        // 章节全量替换（重入刷新正文）
        self.user
            .execute("DELETE FROM chapters WHERE book_id = ?1", params![book_id])?;
        for (idx, (ch_title, content)) in chapters_data.iter().enumerate() {
            self.user.execute(
                "INSERT INTO chapters (book_id, chapter_index, title, char_count, content_text, page_count, pages_json)
                 VALUES (?1,?2,?3,?4,?5,0,'[]')",
                params![book_id, idx as i64, ch_title, content.chars().count() as i64, content],
            )?;
        }
        self.user.execute(
            "UPDATE books SET chapter_count=?1, char_count_total=(SELECT COALESCE(SUM(char_count),0) FROM chapters WHERE book_id=?2), updated_at_ms=?3 WHERE id=?2",
            params![chapters_data.len() as i64, book_id, now],
        )?;
        // 记历史
        self.record_online_open(
            &format!("{platform}:{platform_item_id}"),
            "text",
            platform,
            platform_item_id,
            title,
            cover_url,
            &serde_json::json!({ "book_id": book_id }),
        )?;
        Ok(book_id)
    }

    /// 漫画：登记在线书 + 追加/替换一个章节的本地页文件列表（页图已下载到 asset_dir）。
    #[allow(clippy::too_many_arguments)]
    pub fn import_online_comic_chapter(
        &self,
        platform: &str,
        platform_item_id: &str,
        title: &str,
        cover_url: &str,
        asset_dir: &str,
        chapter_index: i64,
        chapter_title: &str,
        page_files: &[String],
        _total_chapters: i64,
    ) -> Result<String, StorageError> {
        let source_path = format!("{platform}:{platform_item_id}");
        let now = now_ms();
        let existing: Option<String> = self
            .user
            .query_row(
                "SELECT id FROM books WHERE source_path = ?1",
                params![source_path],
                |r| r.get(0),
            )
            .optional()?
            .flatten();
        let book_id = match existing {
            Some(id) => id,
            None => {
                let id = format!("online-{platform}-{platform_item_id}");
                self.user.execute(
                    "INSERT INTO books (id, kind, title, source_path, asset_dir, chapter_count, created_at_ms, updated_at_ms)
                     VALUES (?1, 'image', ?2, ?3, ?4, 0, ?5, ?5)",
                    params![id, title, source_path, asset_dir, now],
                )?;
                id
            }
        };
        let pages_json = serde_json::to_string(page_files)?;
        let page_count = page_files.len() as i64;
        self.user.execute(
            "INSERT INTO chapters (book_id, chapter_index, title, char_count, content_text, page_count, pages_json)
             VALUES (?1,?2,?3,0,'',?4,?5)
             ON CONFLICT(book_id, chapter_index) DO UPDATE SET title=excluded.title, page_count=excluded.page_count, pages_json=excluded.pages_json",
            params![book_id, chapter_index, chapter_title, page_count, pages_json],
        )?;
        let n: i64 = self.user.query_row(
            "SELECT COUNT(*) FROM chapters WHERE book_id = ?1",
            params![book_id],
            |r| r.get(0),
        )?;
        self.user.execute(
            "UPDATE books SET chapter_count=?1, updated_at_ms=?2 WHERE id=?3",
            params![n, now, book_id],
        )?;
        self.record_online_open(
            &format!("{platform}:{platform_item_id}"),
            "image",
            platform,
            platform_item_id,
            title,
            cover_url,
            &serde_json::json!({ "book_id": book_id, "chapter_index": chapter_index }),
        )?;
        Ok(book_id)
    }
    pub fn clear_history(&self) -> Result<i64, StorageError> {
        let n = self.user.execute("DELETE FROM reading_history", [])?;
        Ok(n as i64)
    }
    pub fn clear_book_style(&self, book_id: &str) -> Result<bool, StorageError> {
        let n = self.user.execute(
            "DELETE FROM book_style WHERE book_id = ?1",
            params![book_id],
        )?;
        Ok(n > 0)
    }
    pub fn remove_book(&self, book_id: &str) -> Result<Option<BookRecord>, StorageError> {
        let existing = self.get_book(book_id)?;
        if existing.is_some() {
            self.user
                .execute("DELETE FROM books WHERE id = ?1", params![book_id])?;
        }
        Ok(existing)
    }

    /// Clears ONLY disposable cache DB tables. Never touches library.db or imported/.
    pub fn clear_cache(&self) -> Result<(usize, usize), StorageError> {
        let a = self.cache.execute("DELETE FROM page_manifest_cache", [])?;
        let b = self.cache.execute("DELETE FROM image_cache_index", [])?;
        Ok((a, b))
    }

    pub fn seed_test_cache_rows(&self) -> Result<(), StorageError> {
        self.cache.execute(
            "INSERT OR REPLACE INTO image_cache_index (cache_key, file_path, size_bytes, last_access_ms) VALUES ('k','/tmp/x',10,1)", [],
        )?;
        Ok(())
    }

    pub fn count_cache_index_rows(&self) -> Result<i64, StorageError> {
        Ok(self
            .cache
            .query_row("SELECT count(*) FROM image_cache_index", [], |r| r.get(0))?)
    }

    pub fn list_progress_map(
        &self,
    ) -> Result<std::collections::HashMap<String, ProgressRecord>, StorageError> {
        let mut stmt = self.user.prepare("SELECT book_id, kind, chapter_index, locator_json, updated_at_ms FROM reading_progress")?;
        let rows = stmt.query_map([], |r| {
            Ok((
                r.get::<_, String>(0)?,
                r.get::<_, String>(1)?,
                r.get::<_, i64>(2)?,
                r.get::<_, String>(3)?,
                r.get::<_, i64>(4)?,
            ))
        })?;
        let mut map = std::collections::HashMap::new();
        for r in rows {
            let (id, ks, ci, ls, ts) = r?;
            if let (Some(kind), Ok(locator)) = (
                ContentKind::from_name(&ks),
                serde_json::from_str::<Locator>(&ls),
            ) {
                map.insert(
                    id.clone(),
                    ProgressRecord {
                        book_id: id,
                        kind,
                        chapter_index: ci as u32,
                        locator,
                        updated_at_ms: ts,
                    },
                );
            }
        }
        Ok(map)
    }

    pub fn counts(&self) -> Result<serde_json::Value, StorageError> {
        let total: i64 = self
            .user
            .query_row("SELECT count(*) FROM books", [], |r| r.get(0))?;
        let text: i64 =
            self.user
                .query_row("SELECT count(*) FROM books WHERE kind = 'text'", [], |r| {
                    r.get(0)
                })?;
        let image: i64 =
            self.user
                .query_row("SELECT count(*) FROM books WHERE kind = 'image'", [], |r| {
                    r.get(0)
                })?;
        let progress: i64 =
            self.user
                .query_row("SELECT count(*) FROM reading_progress", [], |r| r.get(0))?;
        Ok(
            serde_json::json!({ "books_total": total, "text_books": text, "image_books": image, "progress_rows": progress }),
        )
    }
}

fn map_book(r: &Row<'_>) -> rusqlite::Result<BookRecord> {
    let ks: String = r.get(1)?;
    let kind = ContentKind::from_name(&ks)
        .ok_or_else(|| rusqlite::Error::InvalidColumnName(format!("未知作品类型 {ks}")))?;
    Ok(BookRecord {
        id: r.get(0)?,
        kind,
        title: r.get(2)?,
        author: r.get(3)?,
        source_path: r.get(4)?,
        asset_dir: r.get(5)?,
        cover_path: r.get(6)?,
        chapter_count: r.get::<_, i64>(7)? as u32,
        page_count_total: r.get::<_, Option<i64>>(8)?.map(|v| v as u64),
        char_count_total: r.get::<_, Option<i64>>(9)?.map(|v| v as u64),
        created_at_ms: r.get(10)?,
        updated_at_ms: r.get(11)?,
        last_read_at_ms: r.get(12)?,
    })
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::test_util::TempDirGuard;

    fn sample_text_book(root: &Path) -> (BookRecord, Vec<ChapterRecord>) {
        let book = BookRecord {
            id: "text-1".into(),
            kind: ContentKind::Text,
            title: "灯下客".into(),
            author: Some("沈砚".into()),
            source_path: Some(root.join("a.txt").to_string_lossy().into_owned()),
            asset_dir: None,
            cover_path: None,
            chapter_count: 2,
            page_count_total: None,
            char_count_total: Some(18),
            created_at_ms: 100,
            updated_at_ms: 100,
            last_read_at_ms: None,
        };
        let chs = vec![
            ChapterRecord {
                book_id: "text-1".into(),
                chapter_index: 0,
                title: "第一章".into(),
                char_count: 10,
                content_text: "0123456789".into(),
                page_count: 0,
                pages: vec![],
            },
            ChapterRecord {
                book_id: "text-1".into(),
                chapter_index: 1,
                title: "第二章".into(),
                char_count: 8,
                content_text: "abcdefgh".into(),
                page_count: 0,
                pages: vec![],
            },
        ];
        (book, chs)
    }

    #[test]
    fn progress_survives_reopen_and_clear_cache_never_touches_user_data() {
        let tmp = TempDirGuard::new("storage-reopen");
        let root = tmp.path().to_path_buf();
        let (book, chs) = sample_text_book(&root);
        {
            let st = Storage::open(&root).unwrap();
            st.upsert_book_with_chapters(&book, &chs).unwrap();
            st.save_progress(&ProgressRecord {
                book_id: "text-1".into(),
                kind: ContentKind::Text,
                chapter_index: 1,
                locator: Locator::CharOffset { char_offset: 5 },
                updated_at_ms: 500,
            })
            .unwrap();
            st.set_setting("theme", &serde_json::json!("parchment"))
                .unwrap();
            st.seed_test_cache_rows().unwrap();
            assert_eq!(st.count_cache_index_rows().unwrap(), 1);
            st.clear_cache().unwrap();
            assert_eq!(st.count_cache_index_rows().unwrap(), 0);
            assert_eq!(
                st.get_progress("text-1").unwrap().unwrap().locator,
                Locator::CharOffset { char_offset: 5 }
            );
            assert!(st.user_db_path().exists() && st.cache_db_path().exists());
            assert_ne!(st.user_db_path(), st.cache_db_path());
        }
        // Reopen: persistence across process-like reopen
        let st2 = Storage::open(&root).unwrap();
        let p = st2.get_progress("text-1").unwrap().unwrap();
        assert_eq!(p.chapter_index, 1);
        assert_eq!(p.locator, Locator::CharOffset { char_offset: 5 });
        assert_eq!(
            st2.get_book("text-1").unwrap().unwrap().last_read_at_ms,
            Some(500)
        );
        assert_eq!(
            st2.get_setting("theme").unwrap().unwrap(),
            serde_json::json!("parchment")
        );
    }

    #[test]
    fn save_progress_rejects_wrong_kind_bad_bounds_and_missing_chapter() {
        let tmp = TempDirGuard::new("storage-bounds");
        let st = Storage::open(tmp.path()).unwrap();
        let (book, chs) = sample_text_book(tmp.path());
        st.upsert_book_with_chapters(&book, &chs).unwrap();

        let bad_unit = ProgressRecord {
            book_id: "text-1".into(),
            kind: ContentKind::Text,
            chapter_index: 0,
            locator: Locator::PageOffset {
                page_index: 0,
                page_ratio: 0.0,
            },
            updated_at_ms: 1,
        };
        assert!(st.save_progress(&bad_unit).is_err());

        let bad_kind = ProgressRecord {
            kind: ContentKind::Image,
            ..bad_unit.clone()
        };
        assert!(st.save_progress(&bad_kind).is_err());

        let overflow = ProgressRecord {
            book_id: "text-1".into(),
            kind: ContentKind::Text,
            chapter_index: 0,
            locator: Locator::CharOffset { char_offset: 11 },
            updated_at_ms: 1,
        };
        assert!(st.save_progress(&overflow).is_err());

        let missing_ch = ProgressRecord {
            chapter_index: 99,
            ..overflow
        };
        assert!(matches!(
            st.save_progress(&missing_ch),
            Err(StorageError::ChapterNotFound(_))
        ));

        let missing_book = ProgressRecord {
            book_id: "ghost".into(),
            kind: ContentKind::Text,
            chapter_index: 0,
            locator: Locator::CharOffset { char_offset: 0 },
            updated_at_ms: 1,
        };
        assert!(matches!(
            st.save_progress(&missing_book),
            Err(StorageError::BookNotFound(_))
        ));
    }

    #[test]
    fn remove_book_cascades_chapters_progress_and_bookmarks() {
        let tmp = TempDirGuard::new("storage-cascade");
        let st = Storage::open(tmp.path()).unwrap();
        let (book, chs) = sample_text_book(tmp.path());
        st.upsert_book_with_chapters(&book, &chs).unwrap();
        st.save_progress(&ProgressRecord {
            book_id: "text-1".into(),
            kind: ContentKind::Text,
            chapter_index: 0,
            locator: Locator::CharOffset { char_offset: 2 },
            updated_at_ms: 10,
        })
        .unwrap();
        st.save_bookmark(&BookmarkRecord {
            id: "bm1".into(),
            book_id: "text-1".into(),
            chapter_index: 0,
            locator: Locator::CharOffset { char_offset: 2 },
            label: "起".into(),
            created_at_ms: 11,
        })
        .unwrap();
        assert_eq!(st.list_bookmarks("text-1").unwrap().len(), 1);
        st.remove_book("text-1").unwrap();
        assert!(st.get_book("text-1").unwrap().is_none());
        assert!(st.get_progress("text-1").unwrap().is_none());
        assert!(st.list_bookmarks("text-1").unwrap().is_empty());
        assert!(st.list_chapter_meta("text-1").unwrap().is_empty());
    }

    #[test]
    fn schema_newer_than_supported_is_refused_safely() {
        let tmp = TempDirGuard::new("storage-schema");
        {
            let st = Storage::open(tmp.path()).unwrap();
            st.user.pragma_update(None, "user_version", 999).unwrap();
        }
        assert!(matches!(
            Storage::open(tmp.path()),
            Err(StorageError::SchemaTooNew { found: 999, .. })
        ));
    }
}
