//! 栗子（lizi）漫画平台直连适配器：首页栏目 + 排行（ADR-0004 §3.1 实测口径）。

use super::{
    PlatformItem, PlatformSection, USER_AGENT_LIZI, format_hits_wan, lizi_cover_url,
    lizi_updated_text,
};
use serde_json::Value;

pub const PRIMARY_GATEWAY: &str = "https://mh.lizimh.net";
pub const FALLBACK_GATEWAY: &str = "http://api.manshe.top";
pub const PIC_HOST: &str = "https://media.imgo.buzz";
pub const IMG_UA: &str = "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148";
pub const IMAGE_REFERER: &str = "https://mh.lizimh.net/";

/// Detail/chapter endpoints are only mirrored on the two unsigned gateways.
/// Try the currently healthy CDN route first, and fall back to manshe. Do not
/// block the reader on a dead gateway or on the DNS precheck path used by
/// `http_get`: both endpoints used to hang on AVD after the home feed loaded.
fn routed_api(path: &str) -> Result<Vec<u8>, String> {
    let bases = ["http://cdn.xn--49sp21ev1t.com", FALLBACK_GATEWAY];
    let mut last = String::new();
    for base in bases {
        match super::cache::http_get_doh(&format!("{base}{path}"), USER_AGENT_LIZI, None) {
            Ok(bytes) => return Ok(bytes),
            Err(e) => last = e,
        }
    }
    Err(last)
}

#[allow(dead_code)]
fn signed_api(path: &str, query: Option<&str>) -> Result<Value, String> {
    let t = super::epoch_secs();
    let sig = super::lizi_sign(path, t);
    let q = query.unwrap_or("");
    let sep = if q.is_empty() { "?" } else { "&" };
    let url = format!("{PRIMARY_GATEWAY}{path}{q}{sep}lzsign={sig}&t={t}");
    let bytes = super::http_get(&url, USER_AGENT_LIZI, None)?;
    serde_json::from_slice(&bytes).map_err(|e| format!("lizi api {path}: {e}"))
}

#[allow(dead_code)]
fn unsigned_api(host: &str, path: &str) -> Result<Value, String> {
    let bytes = super::http_get(&format!("{host}{path}"), USER_AGENT_LIZI, None)?;
    serde_json::from_slice(&bytes).map_err(|e| format!("lizi api {host}{path}: {e}"))
}

/// Fetch + parse the home feed (热播日漫 / 精选国漫 / 精选韩漫).
/// 首页：缓存优先（TTL 24h 内不拉新），refresh=true 强刷；拉取失败回退旧快照（stale 标注）。
pub fn home(
    storage_root: &std::path::Path,
    force_refresh: bool,
) -> Result<serde_json::Value, String> {
    let cache_key = "lizi:home";
    if !force_refresh
        && let Some(c) = super::cache::read_cache(storage_root, cache_key)
        && super::cache::cache_is_fresh(c.fetched_at_ms, super::cache::HOME_TTL_MS)
    {
        return Ok(serde_json::json!({
            "sections": serde_json::from_slice::<serde_json::Value>(&c.body)
                .map(|b| if b.is_array() { b } else { b.get("sections").cloned().unwrap_or(serde_json::json!([])) }).unwrap_or(serde_json::json!([])),
                "tab_tags": serde_json::from_slice::<serde_json::Value>(&c.body)
                .ok()
                .and_then(|b| b.get("tab_tags").cloned())
                .unwrap_or(serde_json::json!([])),
            "live": false,
            "cached_at_ms": c.fetched_at_ms,
            "stale": false,
            "source": "cache-fresh",
        }));
    }
    // 线路自筛（manshe 镜像 vs 官方明文域），拉取失败回退缓存快照。
    let bases = ["http://api.manshe.top", "http://cdn.xn--49sp21ev1t.com"];
    let chosen = super::cache::select_route(&bases, "/app/api/home/data", USER_AGENT_LIZI);
    let fetch = || -> Result<Value, String> {
        let bytes = super::cache::http_get_doh(
            &format!("{chosen}/app/api/home/data"),
            USER_AGENT_LIZI,
            None,
        )?;
        serde_json::from_slice(&bytes).map_err(|e| format!("home json: {e}"))
    };
    match fetch() {
        Ok(v) => {
            let secs = parse_home(&v)?;
            let tags = parse_tab_tags(&v);
            let out = serde_json::json!({ "sections": secs, "tab_tags": tags, "live": true, "stale": false, "source": "online" });
            // 写入包一层 {"sections": ...}，与读取侧 .get("sections") 对齐（修复：原来直接存数组，
            // 缓存命中读取时数组上取 sections 恒 None → 每次重启漫画区空白 24h）。
            let _ = super::cache::write_cache(
                storage_root,
                cache_key,
                &serde_json::to_vec(&serde_json::json!({
                    "sections": out.get("sections").cloned().unwrap_or(serde_json::json!([])),
                    "tab_tags": out.get("tab_tags").cloned().unwrap_or(serde_json::json!([])),
                }))
                .unwrap_or_default(),
            );
            Ok(out)
        }
        Err(e) => {
            if let Some(c) = super::cache::read_cache(storage_root, cache_key) {
                Ok(serde_json::json!({
                    "sections": serde_json::from_slice::<serde_json::Value>(&c.body)
                        .map(|b| if b.is_array() { b } else { b.get("sections").cloned().unwrap_or(serde_json::json!([])) }).unwrap_or(serde_json::json!([])),
                        "tab_tags": serde_json::from_slice::<serde_json::Value>(&c.body)
                        .ok()
                        .and_then(|b| b.get("tab_tags").cloned())
                        .unwrap_or(serde_json::json!([])),
                    "live": false,
                    "cached_at_ms": c.fetched_at_ms,
                    "stale": true,
                    "source": "cache-stale",
                    "error": e,
                }))
            } else {
                Err(e)
            }
        }
    }
}

/// Fetch + parse the rank feed (日漫/国漫/韩漫排行).
/// 排行：缓存优先（TTL 24h），refresh 强刷；失败回退旧快照（stale 标注）。
pub fn rank(
    storage_root: &std::path::Path,
    force_refresh: bool,
) -> Result<serde_json::Value, String> {
    let cache_key = "lizi:rank";
    if !force_refresh
        && let Some(c) = super::cache::read_cache(storage_root, cache_key)
        && super::cache::cache_is_fresh(c.fetched_at_ms, super::cache::HOME_TTL_MS)
    {
        return Ok(serde_json::json!({
            "sections": serde_json::from_slice::<serde_json::Value>(&c.body)
                .map(|b| if b.is_array() { b } else { b.get("sections").cloned().unwrap_or(serde_json::json!([])) }).unwrap_or(serde_json::json!([])),
                "tab_tags": serde_json::from_slice::<serde_json::Value>(&c.body)
                .ok()
                .and_then(|b| b.get("tab_tags").cloned())
                .unwrap_or(serde_json::json!([])),
            "live": false,
            "cached_at_ms": c.fetched_at_ms,
            "stale": false,
            "source": "cache-fresh",
        }));
    }
    let bases = ["http://api.manshe.top", "http://cdn.xn--49sp21ev1t.com"];
    let chosen = super::cache::select_route(&bases, "/app/api/rank/list", USER_AGENT_LIZI);
    let fetch = || -> Result<Value, String> {
        let bytes = super::cache::http_get_doh(
            &format!("{chosen}/app/api/rank/list?type=1&page=0"),
            USER_AGENT_LIZI,
            None,
        )?;
        serde_json::from_slice(&bytes).map_err(|e| format!("rank json: {e}"))
    };
    match fetch() {
        Ok(v) => {
            let secs = parse_rank(&v)?;
            let out = serde_json::json!({ "sections": secs, "live": true, "stale": false, "source": "online" });
            // 写入包一层 {"sections": ...}，与读取侧 .get("sections") 对齐（修复：原来直接存数组，
            // 缓存命中读取时数组上取 sections 恒 None → 每次重启漫画区空白 24h）。
            let _ = super::cache::write_cache(
                storage_root,
                cache_key,
                &serde_json::to_vec(&serde_json::json!({ "sections": out.get("sections").cloned().unwrap_or(serde_json::json!([])) }))
                    .unwrap_or_default(),
            );
            Ok(out)
        }
        Err(e) => {
            if let Some(c) = super::cache::read_cache(storage_root, cache_key) {
                Ok(serde_json::json!({
                    "sections": serde_json::from_slice::<serde_json::Value>(&c.body)
                        .map(|b| if b.is_array() { b } else { b.get("sections").cloned().unwrap_or(serde_json::json!([])) }).unwrap_or(serde_json::json!([])),
                        "tab_tags": serde_json::from_slice::<serde_json::Value>(&c.body)
                        .ok()
                        .and_then(|b| b.get("tab_tags").cloned())
                        .unwrap_or(serde_json::json!([])),
                    "live": false,
                    "cached_at_ms": c.fetched_at_ms,
                    "stale": true,
                    "source": "cache-stale",
                    "error": e,
                }))
            } else {
                Err(e)
            }
        }
    }
}

/// Lizi success code is 201 (实测), not 200.
fn check_code(v: &Value) -> Result<(), String> {
    let code = v.get("code").and_then(Value::as_i64).unwrap_or(-1);
    if code == 201 {
        Ok(())
    } else {
        Err(format!("业务码 {code} != 201"))
    }
}

fn parse_comic_list(arr: &Value) -> Vec<PlatformItem> {
    let mut out = Vec::new();
    if let Some(items) = arr.as_array() {
        for it in items {
            let id = match it.get("id").and_then(Value::as_i64) {
                Some(n) => n.to_string(),
                None => match it.get("id").and_then(Value::as_str) {
                    Some(s) => s.to_string(),
                    None => continue,
                },
            };
            let name = it
                .get("name")
                .and_then(Value::as_str)
                .unwrap_or_default()
                .to_string();
            if id.is_empty() || name.is_empty() {
                continue;
            }
            let pic_y = it.get("picY").and_then(Value::as_str).unwrap_or_default();
            let nums = it.get("nums").and_then(Value::as_i64).unwrap_or(0);
            let updated = it.get("updatedAt").and_then(Value::as_i64).unwrap_or(0);
            let score = it.get("score").and_then(Value::as_f64).unwrap_or(0.0);
            let hits = it.get("hits").and_then(Value::as_i64).unwrap_or(0);
            let tags = it.get("tags").and_then(Value::as_str).unwrap_or_default();
            let extra = if score > 0.0 {
                format!("评分 {score:.1} · 人气 {} · {tags}", format_hits_wan(hits))
            } else {
                tags.to_string()
            };
            out.push(PlatformItem {
                id: id.clone(),
                title: name,
                cover_url: lizi_cover_url(pic_y),
                badge: format!("{nums} 话"),
                updated_text: lizi_updated_text(updated),
                extra,
            });
        }
    }
    out
}

/// Banner（home_swiper_list）：pic 路径直拼图源（swiper 用 media 域实测通）。
pub fn parse_swipers(v: &Value) -> Vec<(String, String)> {
    let mut out = Vec::new();
    if let Some(arr) = v
        .pointer("/data/home_swiper_list")
        .and_then(Value::as_array)
    {
        for it in arr {
            let pic = it.get("pic").and_then(Value::as_str).unwrap_or_default();
            if pic.is_empty() {
                continue;
            }
            let stripped = super::lizi_strip_prefix(pic);
            let url = if stripped.starts_with("http") {
                stripped.clone()
            } else if stripped.starts_with('/') && pic.contains("$jp$") {
                format!("{PIC_HOST}{stripped}")
            } else {
                lizi_cover_url(pic)
            };
            let text = it
                .get("text")
                .and_then(Value::as_str)
                .unwrap_or_default()
                .to_string();
            out.push((url, text));
        }
    }
    out
}

/// 关键词搜索（search/full?q=&page=）。
pub fn search(keyword: &str, page: u32) -> Result<Vec<PlatformItem>, String> {
    let q = urlencoding_encode(keyword);
    let v = signed_api(
        "/app/api/search/full",
        Some(&format!("?q={q}&page={}", page.saturating_sub(1))),
    )?;
    parse_search(&v)
}

/// 简易 percent-encode（路径/查询安全字符集）。
fn urlencoding_encode(s: &str) -> String {
    let mut out = String::new();
    for b in s.as_bytes() {
        match b {
            b'A'..=b'Z' | b'a'..=b'z' | b'0'..=b'9' | b'-' | b'_' | b'.' | b'~' => {
                out.push(*b as char)
            }
            _ => out.push_str(&format!("%{b:02X}")),
        }
    }
    out
}

/// Pure parser for search_full。
pub fn parse_search(v: &Value) -> Result<Vec<PlatformItem>, String> {
    check_code(v)?;
    let items = v.pointer("/data/search_full").unwrap_or(&Value::Null);
    Ok(parse_comic_list(items))
}
/// Pure parser (unit-testable without network).
pub fn parse_home(v: &Value) -> Result<Vec<PlatformSection>, String> {
    check_code(v)?;
    let mut out = Vec::new();
    let lists = v
        .pointer("/data/home_content_list")
        .and_then(Value::as_array);
    for sec in lists.into_iter().flatten() {
        let title = sec
            .get("title")
            .and_then(Value::as_str)
            .unwrap_or_default()
            .to_string();
        if title.is_empty() {
            continue;
        }
        // 用户指令（2026-12-25）：去除热播日漫/精选国漫/精选韩漫——内容与日漫/国漫/韩漫排行
        // 三榜一致且不全，漫画首页只保留三大排行。
        if matches!(title.as_str(), "热播日漫" | "精选国漫" | "精选韩漫") {
            continue;
        }
        let items = parse_comic_list(sec.get("comic_list").unwrap_or(&Value::Null));
        if items.is_empty() {
            continue;
        }
        out.push(PlatformSection { title, items });
    }
    Ok(out)
}

/// 首页分类 tags（/data/home_tab_tags，字符串数组：冒险/恋爱/校园/古风/爆笑/科幻/热血）。
/// 分类浏览复用搜索接口（/app/api/search?keyword={tag} 实测可用）。
pub fn parse_tab_tags(v: &Value) -> Vec<String> {
    v.pointer("/data/home_tab_tags")
        .and_then(Value::as_array)
        .map(|a| {
            a.iter()
                .filter_map(|x| x.as_str())
                .filter(|x| !x.trim().is_empty())
                .map(|x| x.trim().to_string())
                .collect()
        })
        .unwrap_or_default()
}

/// Pure parser; rank groups use the platform key name (实测) and get the UI 排行 suffix.
pub fn parse_rank(v: &Value) -> Result<Vec<PlatformSection>, String> {
    check_code(v)?;
    let mut out = Vec::new();
    let lists = v.pointer("/data/rank_list").and_then(Value::as_array);
    for sec in lists.into_iter().flatten() {
        let title = sec.get("name").and_then(Value::as_str).unwrap_or_default();
        if title.is_empty() {
            continue;
        }
        let ui_title = format!("{title}排行");
        let items = parse_comic_list(sec.get("comic_list").unwrap_or(&Value::Null));
        if items.is_empty() {
            continue;
        }
        out.push(PlatformSection {
            title: ui_title,
            items,
        });
    }
    Ok(out)
}

/// One chapter as returned by /app/api/v2/detail.
#[derive(Debug, Clone, serde::Serialize)]
pub struct ChapterInfo {
    pub id: String,
    pub name: String,
    /// 封面路径（=正文图目录推导源）。
    pub cover_path: String,
}

/// Book detail: metadata + ordered chapters (可读性核心)。
#[derive(Debug, Clone, serde::Serialize)]
pub struct BookDetail {
    pub id: String,
    pub title: String,
    pub cover_url: String,
    pub author: String,
    pub description: String,
    pub chapters: Vec<ChapterInfo>,
}

/// Fetch + parse book detail with ordered chapters (manshe 免登录镜像 /app/api/detail)。
pub fn detail(id: &str) -> Result<BookDetail, String> {
    let bytes = routed_api(&format!("/app/api/detail/{id}"))
        .map_err(|_| "漫画详情获取失败，请检查网络后重试".to_string())?;
    let v: Value = serde_json::from_slice(&bytes).map_err(|e| format!("lizi detail: {e}"))?;
    parse_detail(&v, id)
}

/// Pure parser: data.data nesting is what the reference reader observes.
pub fn parse_detail(v: &Value, fallback_id: &str) -> Result<BookDetail, String> {
    let c = v
        .pointer("/data/data")
        .unwrap_or(v.pointer("/data").unwrap_or(v));
    let id = c
        .get("id")
        .map(|x| match x {
            Value::Number(n) => n.to_string(),
            Value::String(s) => s.clone(),
            _ => fallback_id.to_string(),
        })
        .unwrap_or_else(|| fallback_id.to_string());
    let title = c
        .get("name")
        .and_then(Value::as_str)
        .unwrap_or(fallback_id)
        .to_string();
    let cover = c
        .get("picY")
        .or_else(|| c.get("picX"))
        .and_then(Value::as_str)
        .unwrap_or_default();
    let mut chapters = Vec::new();
    if let Some(arr) = c.get("chapters").and_then(Value::as_array) {
        for ch in arr {
            let cid = match ch.get("id") {
                Some(Value::Number(n)) => n.to_string(),
                Some(Value::String(s)) => s.clone(),
                _ => continue,
            };
            let name = ch
                .get("name")
                .and_then(Value::as_str)
                .unwrap_or(&cid)
                .to_string();
            let cover_path = ch.get("cover").and_then(Value::as_str).unwrap_or_default();
            chapters.push(ChapterInfo {
                id: cid,
                name,
                cover_path: cover_path.to_string(),
            });
        }
    }
    Ok(BookDetail {
        id,
        title,
        cover_url: lizi_cover_url(cover),
        author: c
            .get("author")
            .and_then(Value::as_str)
            .unwrap_or_default()
            .to_string(),
        description: c
            .get("content")
            .and_then(Value::as_str)
            .unwrap_or_default()
            .to_string(),
        chapters,
    })
}

/// 正文图目录 = 章节 cover 去前缀后去掉文件名。纯函数。
pub fn chapter_dir_from_cover(cover_path: &str) -> String {
    let stripped = super::lizi_strip_prefix(cover_path);
    match stripped.rfind('/') {
        Some(i) => stripped[..i].to_string(),
        None => String::new(),
    }
}

/// 章节扩展名从 cover 路径尾缀推导，默认 jpg。
pub fn chapter_ext_from_cover(cover_path: &str) -> String {
    let stripped = super::lizi_strip_prefix(cover_path);
    match stripped.rfind('.') {
        Some(i) if !stripped[i..].contains('/') => stripped[i + 1..].to_string(),
        _ => "jpg".to_string(),
    }
}

/// 正文图 = /app/api/chapter/v3/<chapterId> 的 data.pics（免登录镜像实测 code:201，62 张），
/// 路径直拼 media.imgo.buzz（JPEG 实测 206）。$jp$ 前缀按线路规则去掉。
pub fn chapter_images(chapter_id: &str) -> Result<Vec<String>, String> {
    let bytes = routed_api(&format!("/app/api/chapter/v3/{chapter_id}")).map_err(|e| {
        if e.contains("401") || e.contains("403") {
            "该章节未解锁或没有公开访问权限（平台返回 401）".to_string()
        } else {
            "本话图片地址获取失败，请检查网络后重试".to_string()
        }
    })?;
    let v: Value = serde_json::from_slice(&bytes).map_err(|e| format!("lizi chapter: {e}"))?;
    let code = v.get("code").and_then(Value::as_i64).unwrap_or(-1);
    if code == 4001 {
        return Err("该章节未解锁（平台 4001）".into());
    }
    if code != 201 {
        return Err(format!("章节业务码 {code} != 201"));
    }
    let pics = v.pointer("/data/pics").and_then(Value::as_array);
    let mut out = Vec::new();
    for p in pics.into_iter().flatten() {
        if let Some(path) = p.as_str() {
            let stripped = super::lizi_strip_prefix(path);
            if stripped.is_empty() {
                continue;
            }
            if stripped.starts_with("http") {
                out.push(stripped.to_string());
                continue;
            }
            out.push(format!("{PIC_HOST}{stripped}"));
        }
    }
    if out.is_empty() {
        return Err("章节页图列表为空".into());
    }
    Ok(out)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn home_fixture_maps_sections_with_ui_fields() {
        let v: Value = serde_json::from_str(
            r#"{"code":201,"data":{"home_content_list":[
                {"title":"热播日漫","type":1,"comic_list":[
                    {"id":22613,"name":"备胎女友","picY":"/picY/5699a6771ecf810d280fc617c6afaf56.jpg",
                     "nums":37,"updatedAt":1795255152,"score":9.2,"hits":1476933,"tags":"爱情,校园"}]},
                {"title":"精选国漫","comic_list":[]},
                {"title":"精选韩漫","comic_list":[{"id":2,"name":"空名测试"}]}]}}"#,
        ).unwrap();
        let secs = parse_home(&v).unwrap();
        // 用户指令：热播日漫/精选国漫/精选韩漫 三区去除（与三大排行重复）
        assert_eq!(secs.len(), 0);
        // 分类 tags 解析
        let v2: Value =
            serde_json::from_str(r#"{"code":201,"data":{"home_tab_tags":["冒险","恋爱","校园"]}}"#)
                .unwrap();
        let tags = parse_tab_tags(&v2);
        assert_eq!(
            tags,
            vec!["冒险".to_string(), "恋爱".to_string(), "校园".to_string()]
        );
        // 保留原 UI 字段断言：用非过滤标题构造
        let v3: Value = serde_json::from_str(
            r#"{"code":201,"data":{"home_content_list":[
                {"title":"热播日漫X","type":1,"comic_list":[
                    {"id":22613,"name":"备胎女友","picY":"/picY/5699a6771ecf810d280fc617c6afaf56.jpg",
                     "nums":37,"updatedAt":1795255152,"score":9.2,"hits":1476933,"tags":"爱情,校园"}]}]}}"#,
        ).unwrap();
        let secs3 = parse_home(&v3).unwrap();
        assert_eq!(secs3.len(), 1);
        assert_eq!(secs3[0].title, "热播日漫X");
        let it = &secs3[0].items[0];
        assert_eq!(it.id, "22613");
        assert_eq!(it.badge, "37 话");
        assert_eq!(
            it.cover_url,
            "http://img.xn--49sp21ev1t.com/picY/5699a6771ecf810d280fc617c6afaf56.jpg"
        );
        assert!(it.extra.starts_with("评分 9.2 · 人气 147.7万"));
        assert_eq!(it.updated_text.chars().take(4).count(), 4);
    }

    #[test]
    fn rank_fixture_uses_name_key_and_appends_rank_suffix() {
        let v: Value = serde_json::from_str(
            r#"{"code":201,"data":{"rank_list":[{"name":"日漫","comic_list":[{"id":1,"name":"A"}]}]}}"#,
        ).unwrap();
        let secs = parse_rank(&v).unwrap();
        assert_eq!(secs[0].title, "日漫排行");
    }

    #[test]
    fn wrong_business_code_is_rejected() {
        let v: Value = serde_json::from_str(r#"{"code":200}"#).unwrap();
        assert!(parse_home(&v).is_err());
    }

    #[test]
    fn isend_is_never_trusted_for_completion_label() {
        let v: Value = serde_json::from_str(
            r#"{"code":201,"data":{"home_content_list":[{"title":"X","comic_list":[{"id":9,"name":"B","isend":1}]}]}}"#,
        ).unwrap();
        let secs = parse_home(&v).unwrap();
        assert!(!secs[0].items[0].extra.contains("完结"));
    }
    #[test]
    fn detail_fixture_parses_nested_chapters() {
        let v: Value = serde_json::from_str(
            r#"{"code":201,"data":{"data":{"id":22613,"name":"测试书","picY":"/picY/x.jpg","author":"作者","content":"简介",
            "chapters":[{"id":492177,"name":"第1话","cover":"$jp$/3/26824/492177/1.jpg"},{"id":492178,"name":"第2话","cover":"$jp$/3/26824/492178/1.jpg"}]}}}"#
        ).unwrap();
        let d = parse_detail(&v, "22613").unwrap();
        assert_eq!(d.id, "22613");
        assert_eq!(d.chapters.len(), 2);
        assert_eq!(d.chapters[0].cover_path, "$jp$/3/26824/492177/1.jpg");
        assert_eq!(
            chapter_dir_from_cover("$jp$/3/26824/492177/1.jpg"),
            "/3/26824/492177"
        );
        assert_eq!(chapter_ext_from_cover("$jp$/3/26824/492177/1.jpg"), "jpg");
        assert_eq!(chapter_dir_from_cover("$jpcf$/3/x/1.webp"), "/3/x");
        assert_eq!(chapter_ext_from_cover("$jpcf$/3/x/1.webp"), "webp");
    }
}
