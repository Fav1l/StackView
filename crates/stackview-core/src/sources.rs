//! Import and normalise source packages from the two ecosystems.
//!
//! Two input shapes are accepted:
//! * Legado / 开源阅读 BookSource: nested `ruleSearch`, `ruleToc`, `ruleContent`.
//! * Yiciyuan / 异次元 图源: flat `ruleSearchUrl`, `ruleBookContent` ... They come
//!   from a comic platform, so their content kind is always Image. They must not
//!   enter the novel search lane.
//!
//! This module only parses and classifies. It never performs network requests and
//! never executes scripts. `DeclarativeCandidate` is a static audit, not a live
//! compatibility claim.

use std::collections::BTreeMap;
use std::fmt;
use std::io::Read;

use base64::Engine as _;
use base64::engine::general_purpose::STANDARD as BASE64_STANDARD;
use flate2::read::{GzDecoder, ZlibDecoder};
use serde::Serialize;
use serde_json::Value;

/// Cap on both the uploaded text and the decompressed source payload.
pub const MAX_PAYLOAD_BYTES: usize = 32 * 1024 * 1024;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize)]
#[serde(rename_all = "snake_case")]
pub enum SourceFormat {
    Legado,
    Yiciyuan,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize)]
#[serde(rename_all = "snake_case")]
pub enum ContentKind {
    Text,
    Image,
    Audio,
    File,
    Unknown,
}

impl ContentKind {
    pub fn label(self) -> String {
        match self {
            ContentKind::Text => "text".to_string(),
            ContentKind::Image => "image".to_string(),
            ContentKind::Audio => "audio".to_string(),
            ContentKind::File => "file".to_string(),
            ContentKind::Unknown => "unknown".to_string(),
        }
    }
}

/// Normalised, storage-facing rule slot names. Both input dialects map into the
/// same vocabulary so the future rule engine only has one shape to consume.
pub mod slot {
    pub const SEARCH_URL: &str = "search.url";
    pub const SEARCH_LIST: &str = "search.list";
    pub const SEARCH_NAME: &str = "search.name";
    pub const SEARCH_AUTHOR: &str = "search.author";
    pub const SEARCH_BOOK_URL: &str = "search.book_url";
    pub const SEARCH_COVER_URL: &str = "search.cover_url";
    pub const SEARCH_INTRO: &str = "search.intro";
    pub const SEARCH_KIND: &str = "search.kind";
    pub const SEARCH_LAST_CHAPTER: &str = "search.last_chapter";
    pub const SEARCH_WORD_COUNT: &str = "search.word_count";
    pub const SEARCH_NEXT_URL: &str = "search.next_url";
    pub const SEARCH_COVER_DECODER: &str = "search.cover_decoder";
    pub const SEARCH_CHECK_KEYWORD: &str = "search.check_keyword";

    pub const BOOK_INFO_NAME: &str = "book_info.name";
    pub const BOOK_INFO_AUTHOR: &str = "book_info.author";
    pub const BOOK_INFO_COVER_URL: &str = "book_info.cover_url";
    pub const BOOK_INFO_INTRO: &str = "book_info.intro";
    pub const BOOK_INFO_KIND: &str = "book_info.kind";
    pub const BOOK_INFO_LAST_CHAPTER: &str = "book_info.last_chapter";
    pub const BOOK_INFO_WORD_COUNT: &str = "book_info.word_count";
    pub const BOOK_INFO_TOC_URL: &str = "book_info.toc_url";
    pub const BOOK_INFO_INIT: &str = "book_info.init";
    pub const BOOK_INFO_COVER_DECODER: &str = "book_info.cover_decoder";
    pub const BOOK_INFO_DOWNLOAD_URLS: &str = "book_info.download_urls";

    pub const TOC_LIST: &str = "toc.list";
    pub const TOC_NAME: &str = "toc.name";
    pub const TOC_URL: &str = "toc.url";
    pub const TOC_NEXT_URL: &str = "toc.next_url";
    pub const TOC_IS_VIP: &str = "toc.is_vip";
    pub const TOC_IS_VOLUME: &str = "toc.is_volume";
    pub const TOC_UPDATE_TIME: &str = "toc.update_time";
    pub const TOC_ID: &str = "toc.id";
    pub const TOC_PARENT_ID: &str = "toc.parent_id";
    pub const TOC_PARENT_NAME: &str = "toc.parent_name";

    pub const CONTENT_CONTENT: &str = "content.content";
    pub const CONTENT_NEXT_URL: &str = "content.next_url";
    pub const CONTENT_REPLACE_REGEX: &str = "content.replace_regex";
    pub const CONTENT_IMAGE_STYLE: &str = "content.image_style";
    pub const CONTENT_DECODER: &str = "content.decoder";

    pub const EXPLORE_URL: &str = "explore.url";
    pub const EXPLORE_LIST: &str = "explore.list";
    pub const EXPLORE_NAME: &str = "explore.name";
    pub const EXPLORE_AUTHOR: &str = "explore.author";
    pub const EXPLORE_BOOK_URL: &str = "explore.book_url";
    pub const EXPLORE_COVER_URL: &str = "explore.cover_url";
    pub const EXPLORE_INTRO: &str = "explore.intro";
    pub const EXPLORE_KIND: &str = "explore.kind";
    pub const EXPLORE_LAST_CHAPTER: &str = "explore.last_chapter";
    pub const EXPLORE_WORD_COUNT: &str = "explore.word_count";

    pub const LOGIN_URL: &str = "login.url";
    pub const LOGIN_UI: &str = "login.ui";
    pub const LOGIN_RESULT: &str = "login.result";
    pub const BOOK_URL_PATTERN: &str = "book.url_pattern";
    pub const SOURCE_CHECK_URL: &str = "source.check_url";
}

const CORE_SLOTS: &[&str] = &[
    slot::SEARCH_URL,
    slot::SEARCH_LIST,
    slot::SEARCH_NAME,
    slot::SEARCH_BOOK_URL,
    slot::TOC_LIST,
    slot::TOC_NAME,
    slot::TOC_URL,
    slot::CONTENT_CONTENT,
];

const LOGIN_GROUP_HINTS: &[&str] = &["人机验证", "验证码", "登录", "login", "captcha", "账号"];
const SCRIPT_MARKERS: &[&str] = &[
    "@js:",
    "<js>",
    "</js>",
    "java.",
    "@webview",
    "<put",
    "@put",
    "javascript:",
];

/// Why a source is or is not a first-cohort declarative candidate.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize)]
#[serde(rename_all = "snake_case")]
pub enum Readiness {
    DeclarativeCandidate,
    NeedsScript,
    LoginOrVerification,
    Incomplete,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
pub struct Capability {
    pub readiness: Readiness,
    pub script_slots: Vec<String>,
    pub login_gate_hint: bool,
    pub missing_core_slots: Vec<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
pub struct NormalizedSource {
    pub name: String,
    pub group: Option<String>,
    pub base_url: String,
    pub format: SourceFormat,
    pub kind: ContentKind,
    pub declared_type: Option<String>,
    pub declared_enabled: bool,
    pub rules: BTreeMap<String, String>,
    pub header: Option<String>,
    pub user_agent: Option<String>,
    pub login_url: Option<String>,
    pub comment: Option<String>,
    pub weight: Option<i64>,
    pub capability: Capability,
}

impl NormalizedSource {
    /// Only text sources may enter novel search or the text reader.
    pub fn is_novel_text(&self) -> bool {
        self.kind == ContentKind::Text
    }

    pub fn rule(&self, key: &str) -> Option<&str> {
        self.rules.get(key).map(String::as_str)
    }
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
pub struct RejectedSource {
    pub index: usize,
    pub name: Option<String>,
    pub reason: String,
}

#[derive(Debug, Clone, Default, Serialize)]
pub struct SourceImport {
    pub sources: Vec<NormalizedSource>,
    pub rejected: Vec<RejectedSource>,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum ImportError {
    Empty,
    TooLarge,
    NotUtf8,
    InvalidBase64(String),
    Decompress(String),
    InvalidJson(String),
    UnsupportedShape,
}

impl fmt::Display for ImportError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            ImportError::Empty => write!(f, "文件为空"),
            ImportError::TooLarge => write!(f, "源文件过大（上限 32 MB）"),
            ImportError::NotUtf8 => write!(f, "源文件不是 UTF-8 文本"),
            ImportError::InvalidBase64(e) => write!(f, "Base64 解码失败：{e}"),
            ImportError::Decompress(e) => write!(f, "压缩源解压失败：{e}"),
            ImportError::InvalidJson(e) => write!(f, "不是有效的 JSON：{e}"),
            ImportError::UnsupportedShape => write!(f, "不是书源数组或单个书源对象"),
        }
    }
}

impl std::error::Error for ImportError {}

fn scalar(value: &Value) -> Option<String> {
    let text = match value {
        Value::String(s) => s.clone(),
        Value::Number(n) => n.to_string(),
        Value::Bool(b) => b.to_string(),
        _ => return None,
    };
    let trimmed = text.trim();
    if trimmed.is_empty() {
        None
    } else {
        Some(trimmed.to_string())
    }
}

fn field(value: &Value, key: &str) -> Option<String> {
    value.get(key).and_then(scalar)
}

fn nested(value: &Value, group: &str, key: &str) -> Option<String> {
    value.get(group).and_then(|g| g.get(key)).and_then(scalar)
}

fn put(rules: &mut BTreeMap<String, String>, key: &str, value: Option<String>) {
    if let Some(v) = value {
        rules.insert(key.to_string(), v);
    }
}

fn map_nested(
    value: &Value,
    group: &str,
    mapping: &[(&str, &str)],
    rules: &mut BTreeMap<String, String>,
) {
    for (source_key, slot_name) in mapping {
        put(rules, slot_name, nested(value, group, source_key));
    }
}

fn map_flat(value: &Value, mapping: &[(&str, &str)], rules: &mut BTreeMap<String, String>) {
    for (source_key, slot_name) in mapping {
        put(rules, slot_name, field(value, source_key));
    }
}

fn detect_format(value: &Value) -> Option<SourceFormat> {
    let flat = [
        "ruleSearchUrl",
        "ruleChapterList",
        "ruleBookContent",
        "ruleFindUrl",
        "ruleSearchList",
        "ruleBookName",
    ];
    if flat.iter().any(|k| value.get(*k).is_some()) {
        return Some(SourceFormat::Yiciyuan);
    }
    let nested = [
        "ruleSearch",
        "ruleToc",
        "ruleContent",
        "ruleBookInfo",
        "ruleExplore",
        "searchUrl",
    ];
    if nested.iter().any(|k| value.get(*k).is_some()) {
        return Some(SourceFormat::Legado);
    }
    // Some rows in the Yiciyuan demo pack carry identity/type fields only and no
    // rule at all. Keep them in the image batch as Incomplete instead of losing
    // them, so the import report can explain why they cannot be enabled.
    if matches!(value.get("bookSourceType"), Some(Value::String(_)))
        || value.get("enable").is_some()
        || value.get("serialNumber").is_some()
    {
        return Some(SourceFormat::Yiciyuan);
    }
    if value.get("enabled").is_some() {
        return Some(SourceFormat::Legado);
    }
    None
}

fn declare_kind(format: SourceFormat, declared_type: Option<&str>) -> ContentKind {
    match format {
        // The whole Yiciyuan registry is an image/comic source package. Even rows
        // whose legacy type field says otherwise stay out of the novel lane.
        SourceFormat::Yiciyuan => ContentKind::Image,
        SourceFormat::Legado => match declared_type.unwrap_or("0") {
            "0" => ContentKind::Text,
            "1" => ContentKind::Audio,
            "2" => ContentKind::Image,
            "3" => ContentKind::File,
            _ => ContentKind::Unknown,
        },
    }
}

fn classify(
    rules: &BTreeMap<String, String>,
    group: Option<&str>,
    login_url: Option<&str>,
) -> Capability {
    let script_slots: Vec<String> = rules
        .iter()
        .filter(|(_, v)| {
            let lowered = v.to_lowercase();
            SCRIPT_MARKERS.iter().any(|m| lowered.contains(m))
        })
        .map(|(k, _)| k.clone())
        .collect();
    let missing_core_slots: Vec<String> = CORE_SLOTS
        .iter()
        .filter(|s| !rules.contains_key(**s))
        .map(|s| s.to_string())
        .collect();
    let group_hint = group
        .map(|g| {
            let lowered = g.to_lowercase();
            LOGIN_GROUP_HINTS.iter().any(|h| lowered.contains(h))
        })
        .unwrap_or(false);
    let login_gate_hint = login_url.is_some() || group_hint;
    let readiness = if !missing_core_slots.is_empty() {
        Readiness::Incomplete
    } else if !script_slots.is_empty() {
        Readiness::NeedsScript
    } else if login_gate_hint {
        Readiness::LoginOrVerification
    } else {
        Readiness::DeclarativeCandidate
    };
    Capability {
        readiness,
        script_slots,
        login_gate_hint,
        missing_core_slots,
    }
}

/// Normalise one source object from either dialect. Returns a human-readable
/// rejection reason when the entry has no usable identity.
pub fn normalize_source(value: &Value) -> Result<NormalizedSource, String> {
    if !value.is_object() {
        return Err("书源条目不是对象".to_string());
    }
    let format = detect_format(value)
        .ok_or_else(|| "无法识别书源格式（既非开源阅读也非异次元）".to_string())?;
    let name = field(value, "bookSourceName").ok_or_else(|| "缺少 bookSourceName".to_string())?;
    let base_url = field(value, "bookSourceUrl").ok_or_else(|| "缺少 bookSourceUrl".to_string())?;
    let mut rules = BTreeMap::new();

    if format == SourceFormat::Legado {
        put(&mut rules, slot::SEARCH_URL, field(value, "searchUrl"));
        put(&mut rules, slot::EXPLORE_URL, field(value, "exploreUrl"));
        put(
            &mut rules,
            slot::BOOK_URL_PATTERN,
            field(value, "bookUrlPattern"),
        );
        put(&mut rules, slot::LOGIN_URL, field(value, "loginUrl"));
        put(&mut rules, slot::LOGIN_UI, field(value, "loginUi"));
        put(
            &mut rules,
            slot::LOGIN_RESULT,
            field(value, "loginUrlResult"),
        );
        map_nested(
            value,
            "ruleSearch",
            &[
                ("bookList", slot::SEARCH_LIST),
                ("name", slot::SEARCH_NAME),
                ("author", slot::SEARCH_AUTHOR),
                ("bookUrl", slot::SEARCH_BOOK_URL),
                ("coverUrl", slot::SEARCH_COVER_URL),
                ("intro", slot::SEARCH_INTRO),
                ("kind", slot::SEARCH_KIND),
                ("lastChapter", slot::SEARCH_LAST_CHAPTER),
                ("wordCount", slot::SEARCH_WORD_COUNT),
                ("checkKeyWord", slot::SEARCH_CHECK_KEYWORD),
            ],
            &mut rules,
        );
        map_nested(
            value,
            "ruleBookInfo",
            &[
                ("name", slot::BOOK_INFO_NAME),
                ("author", slot::BOOK_INFO_AUTHOR),
                ("coverUrl", slot::BOOK_INFO_COVER_URL),
                ("intro", slot::BOOK_INFO_INTRO),
                ("kind", slot::BOOK_INFO_KIND),
                ("lastChapter", slot::BOOK_INFO_LAST_CHAPTER),
                ("wordCount", slot::BOOK_INFO_WORD_COUNT),
                ("tocUrl", slot::BOOK_INFO_TOC_URL),
                ("init", slot::BOOK_INFO_INIT),
                ("downloadUrls", slot::BOOK_INFO_DOWNLOAD_URLS),
            ],
            &mut rules,
        );
        map_nested(
            value,
            "ruleToc",
            &[
                ("chapterList", slot::TOC_LIST),
                ("chapterName", slot::TOC_NAME),
                ("chapterUrl", slot::TOC_URL),
                ("nextTocUrl", slot::TOC_NEXT_URL),
                ("isVip", slot::TOC_IS_VIP),
                ("isVolume", slot::TOC_IS_VOLUME),
                ("updateTime", slot::TOC_UPDATE_TIME),
            ],
            &mut rules,
        );
        map_nested(
            value,
            "ruleContent",
            &[
                ("content", slot::CONTENT_CONTENT),
                ("nextContentUrl", slot::CONTENT_NEXT_URL),
                ("replaceRegex", slot::CONTENT_REPLACE_REGEX),
                ("imageStyle", slot::CONTENT_IMAGE_STYLE),
            ],
            &mut rules,
        );
        map_nested(
            value,
            "ruleExplore",
            &[
                ("bookList", slot::EXPLORE_LIST),
                ("name", slot::EXPLORE_NAME),
                ("author", slot::EXPLORE_AUTHOR),
                ("bookUrl", slot::EXPLORE_BOOK_URL),
                ("coverUrl", slot::EXPLORE_COVER_URL),
                ("intro", slot::EXPLORE_INTRO),
                ("kind", slot::EXPLORE_KIND),
                ("lastChapter", slot::EXPLORE_LAST_CHAPTER),
                ("wordCount", slot::EXPLORE_WORD_COUNT),
            ],
            &mut rules,
        );
    } else {
        map_flat(
            value,
            &[
                ("ruleSearchUrl", slot::SEARCH_URL),
                ("ruleSearchList", slot::SEARCH_LIST),
                ("ruleSearchName", slot::SEARCH_NAME),
                ("ruleSearchAuthor", slot::SEARCH_AUTHOR),
                ("ruleSearchNoteUrl", slot::SEARCH_BOOK_URL),
                ("ruleSearchCoverUrl", slot::SEARCH_COVER_URL),
                ("ruleSearchKind", slot::SEARCH_KIND),
                ("ruleSearchLastChapter", slot::SEARCH_LAST_CHAPTER),
                ("ruleSearchUrlNext", slot::SEARCH_NEXT_URL),
                ("ruleSearchCoverDecoder", slot::SEARCH_COVER_DECODER),
                ("ruleBookName", slot::BOOK_INFO_NAME),
                ("ruleBookAuthor", slot::BOOK_INFO_AUTHOR),
                ("ruleCoverUrl", slot::BOOK_INFO_COVER_URL),
                ("ruleIntroduce", slot::BOOK_INFO_INTRO),
                ("ruleBookKind", slot::BOOK_INFO_KIND),
                ("ruleBookLastChapter", slot::BOOK_INFO_LAST_CHAPTER),
                ("ruleChapterUrl", slot::BOOK_INFO_TOC_URL),
                ("ruleCoverDecoder", slot::BOOK_INFO_COVER_DECODER),
                ("ruleChapterList", slot::TOC_LIST),
                ("ruleChapterName", slot::TOC_NAME),
                ("ruleContentUrl", slot::TOC_URL),
                ("ruleChapterUrlNext", slot::TOC_NEXT_URL),
                ("ruleChapterId", slot::TOC_ID),
                ("ruleChapterParentId", slot::TOC_PARENT_ID),
                ("ruleChapterParentName", slot::TOC_PARENT_NAME),
                ("ruleBookContent", slot::CONTENT_CONTENT),
                ("ruleContentUrlNext", slot::CONTENT_NEXT_URL),
                ("ruleBookContentDecoder", slot::CONTENT_DECODER),
                ("ruleFindUrl", slot::EXPLORE_URL),
                ("ruleBookUrlPattern", slot::BOOK_URL_PATTERN),
                ("loginUrl", slot::LOGIN_URL),
                ("loginUrlResult", slot::LOGIN_RESULT),
                ("checkUrl", slot::SOURCE_CHECK_URL),
            ],
            &mut rules,
        );
    }

    let declared_type = field(value, "bookSourceType");
    let kind = declare_kind(format, declared_type.as_deref());
    let group = field(value, "bookSourceGroup");
    let login_url = field(value, "loginUrl");
    let capability = classify(&rules, group.as_deref(), login_url.as_deref());
    let declared_enabled = match format {
        SourceFormat::Legado => value
            .get("enabled")
            .and_then(Value::as_bool)
            .unwrap_or(false),
        SourceFormat::Yiciyuan => value
            .get("enable")
            .and_then(Value::as_bool)
            .unwrap_or(false),
    };
    let header = value
        .get("header")
        .or_else(|| value.get("httpUserAgent"))
        .map(|h| match h {
            Value::String(s) => s.clone(),
            other => other.to_string(),
        });
    let weight = field(value, "weight").and_then(|w| w.parse::<i64>().ok());
    let comment = field(value, "bookSourceComment").or_else(|| field(value, "sourceRemark"));
    let user_agent = field(value, "httpUserAgent");

    Ok(NormalizedSource {
        name,
        group,
        base_url,
        format,
        kind,
        declared_type,
        declared_enabled,
        rules,
        header,
        user_agent,
        login_url,
        comment,
        weight,
        capability,
    })
}

fn read_limited<R: Read>(reader: R) -> Result<Vec<u8>, ImportError> {
    let mut out = Vec::new();
    reader
        .take((MAX_PAYLOAD_BYTES as u64) + 1)
        .read_to_end(&mut out)
        .map_err(|e| ImportError::Decompress(e.to_string()))?;
    if out.len() > MAX_PAYLOAD_BYTES {
        Err(ImportError::TooLarge)
    } else {
        Ok(out)
    }
}

fn decode_wrapped_payload(text: &str) -> Result<Vec<u8>, ImportError> {
    let compact: String = text.chars().filter(|c| !c.is_whitespace()).collect();
    let decoded = BASE64_STANDARD
        .decode(compact.as_bytes())
        .map_err(|e| ImportError::InvalidBase64(e.to_string()))?;
    if decoded.starts_with(&[0x1f, 0x8b]) {
        read_limited(GzDecoder::new(decoded.as_slice()))
    } else if decoded.first() == Some(&0x78) {
        read_limited(ZlibDecoder::new(decoded.as_slice()))
    } else {
        Ok(decoded)
    }
}

/// Parse a raw source file: JSON array, single source object, or the Yiciyuan
/// Base64(zlib(JSON)) wrapper. Bad rows are reported instead of aborting the batch.
pub fn parse_source_payload(raw: &[u8]) -> Result<SourceImport, ImportError> {
    if raw.len() > MAX_PAYLOAD_BYTES {
        return Err(ImportError::TooLarge);
    }
    let body = raw.strip_prefix(&[0xEF, 0xBB, 0xBF]).unwrap_or(raw);
    let text = std::str::from_utf8(body)
        .map_err(|_| ImportError::NotUtf8)?
        .trim();
    if text.is_empty() {
        return Err(ImportError::Empty);
    }
    let json_text: String = if text.starts_with("[") || text.starts_with("{") {
        text.to_string()
    } else {
        let decoded = decode_wrapped_payload(text)?;
        let decoded_str = std::str::from_utf8(&decoded).map_err(|_| ImportError::NotUtf8)?;
        decoded_str.trim().to_string()
    };
    let value: Value =
        serde_json::from_str(&json_text).map_err(|e| ImportError::InvalidJson(e.to_string()))?;
    let items: Vec<Value> = match value {
        Value::Array(items) => items,
        Value::Object(_) => vec![value],
        _ => return Err(ImportError::UnsupportedShape),
    };
    if items.is_empty() {
        return Err(ImportError::Empty);
    }
    let mut result = SourceImport::default();
    for (index, item) in items.iter().enumerate() {
        match normalize_source(item) {
            Ok(source) => result.sources.push(source),
            Err(reason) => result.rejected.push(RejectedSource {
                index,
                name: item.get("bookSourceName").and_then(scalar),
                reason,
            }),
        }
    }
    Ok(result)
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    fn legado_fixture() -> Value {
        json!({
            "bookSourceName": "示例文本源",
            "bookSourceUrl": "https://example.test",
            "bookSourceType": 0,
            "enabled": true,
            "searchUrl": "/search?q={{key}}",
            "ruleSearch": {
                "bookList": "class.result-item",
                "name": "tag.h3@text",
                "author": "class.author@text",
                "bookUrl": "tag.a@href",
                "coverUrl": "tag.img@src"
            },
            "ruleToc": {
                "chapterList": "class.chapter-list li",
                "chapterName": "tag.a@text",
                "chapterUrl": "tag.a@href"
            },
            "ruleContent": { "content": "id.content@html" }
        })
    }

    fn yiciyuan_fixture() -> Value {
        json!({
            "bookSourceName": "示例图源",
            "bookSourceUrl": "https://comic.example.test",
            "bookSourceType": "漫画",
            "enable": true,
            "ruleSearchUrl": "/search/{key}",
            "ruleSearchList": "class.item",
            "ruleSearchName": "tag.h3@text",
            "ruleSearchNoteUrl": "tag.a@href",
            "ruleChapterList": "class.chapter a",
            "ruleChapterName": "text",
            "ruleContentUrl": "href",
            "ruleBookContent": "tag.img@data-src"
        })
    }

    #[test]
    fn legado_nested_rules_are_normalised_into_shared_slots() {
        let source = normalize_source(&legado_fixture()).expect("valid source");
        assert_eq!(source.format, SourceFormat::Legado);
        assert_eq!(source.kind, ContentKind::Text);
        assert_eq!(source.rule(slot::SEARCH_LIST), Some("class.result-item"));
        assert_eq!(source.rule(slot::TOC_URL), Some("tag.a@href"));
        assert_eq!(source.rule(slot::CONTENT_CONTENT), Some("id.content@html"));
        assert!(source.declared_enabled);
        assert_eq!(source.capability.readiness, Readiness::DeclarativeCandidate);
        assert!(source.capability.missing_core_slots.is_empty());
        assert!(source.is_novel_text());
    }

    #[test]
    fn script_marker_downgrades_readiness_without_failing_import() {
        let mut value = legado_fixture();
        value["ruleContent"]["content"] = json!("@js:result.replace('广告','')");
        let source = normalize_source(&value).unwrap();
        assert_eq!(source.capability.readiness, Readiness::NeedsScript);
        assert_eq!(
            source.capability.script_slots,
            vec![slot::CONTENT_CONTENT.to_string()]
        );
    }

    #[test]
    fn login_gate_is_reported_separately_from_script() {
        let mut value = legado_fixture();
        value["bookSourceGroup"] = json!("人机验证-搜索");
        let source = normalize_source(&value).unwrap();
        assert!(source.capability.login_gate_hint);
        assert_eq!(source.capability.readiness, Readiness::LoginOrVerification);
    }

    #[test]
    fn yiciyuan_flat_dialect_is_always_an_image_source() {
        let source = normalize_source(&yiciyuan_fixture()).expect("valid source");
        assert_eq!(source.format, SourceFormat::Yiciyuan);
        assert_eq!(source.kind, ContentKind::Image);
        assert!(!source.is_novel_text());
        assert_eq!(source.declared_type.as_deref(), Some("漫画"));
        assert_eq!(source.rule(slot::SEARCH_BOOK_URL), Some("tag.a@href"));
        assert_eq!(source.rule(slot::TOC_URL), Some("href"));
        assert_eq!(source.rule(slot::CONTENT_CONTENT), Some("tag.img@data-src"));
    }

    #[test]
    fn base64_zlib_wrapper_is_decoded_before_parsing() {
        use flate2::Compression;
        use flate2::write::ZlibEncoder;
        use std::io::Write;
        let payload = serde_json::to_vec(&json!([yiciyuan_fixture()])).unwrap();
        let mut encoder = ZlibEncoder::new(Vec::new(), Compression::default());
        encoder.write_all(&payload).unwrap();
        let compressed = encoder.finish().unwrap();
        let wrapped = BASE64_STANDARD.encode(compressed);
        let parsed = parse_source_payload(wrapped.as_bytes()).unwrap();
        assert_eq!(parsed.sources.len(), 1);
        assert_eq!(parsed.sources[0].name, "示例图源");
        assert!(parsed.rejected.is_empty());
    }

    #[test]
    fn invalid_rows_are_reported_and_do_not_abort_the_batch() {
        let payload = json!([
            { "bookSourceName": "缺地址" },
            legado_fixture()
        ]);
        let parsed =
            parse_source_payload(serde_json::to_vec(&payload).unwrap().as_slice()).unwrap();
        assert_eq!(parsed.sources.len(), 1);
        assert_eq!(parsed.rejected.len(), 1);
        assert_eq!(parsed.rejected[0].index, 0);
    }

    #[test]
    fn empty_or_binary_payloads_fail_cleanly() {
        assert_eq!(
            parse_source_payload(b"   ").unwrap_err(),
            ImportError::Empty
        );
        assert_eq!(
            parse_source_payload(&[0xFF, 0xFE, 0x00]).unwrap_err(),
            ImportError::NotUtf8
        );
    }

    #[test]
    fn empty_yiciyuan_placeholder_is_kept_but_marked_incomplete() {
        let value = json!({
            "bookSourceName": "空壳图源",
            "bookSourceUrl": "https://comic.example.test",
            "bookSourceType": "漫画",
            "enable": true
        });
        let source = normalize_source(&value).unwrap();
        assert_eq!(source.format, SourceFormat::Yiciyuan);
        assert_eq!(source.kind, ContentKind::Image);
        assert_eq!(source.capability.readiness, Readiness::Incomplete);
        assert_eq!(source.capability.missing_core_slots.len(), CORE_SLOTS.len());
    }
}
