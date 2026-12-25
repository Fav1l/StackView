//! 栗子（lizi）漫画平台直连适配器：首页栏目 + 排行（ADR-0004 §3.1 实测口径）。

use super::{
    PlatformItem, PlatformSection, USER_AGENT_LIZI, format_hits_wan, http_get_with_fallback,
    lizi_cover_url, lizi_updated_text,
};
use serde_json::Value;

pub const PRIMARY_GATEWAY: &str = "http://api.manshe.top";
pub const FALLBACK_GATEWAY: &str = "http://cdn.xn--49sp21ev1t.com";

fn base_url() -> (&'static str, &'static str) {
    (PRIMARY_GATEWAY, FALLBACK_GATEWAY)
}

/// Fetch + parse the home feed (热播日漫 / 精选国漫 / 精选韩漫).
pub fn home() -> Result<Vec<PlatformSection>, String> {
    let (p, f) = base_url();
    let (bytes, _used) = http_get_with_fallback(
        &format!("{p}/app/api/home/data"),
        &format!("{f}/app/api/home/data"),
        USER_AGENT_LIZI,
    )?;
    let v: Value = serde_json::from_slice(&bytes).map_err(|e| format!("home json: {e}"))?;
    parse_home(&v)
}

/// Fetch + parse the rank feed (日漫/国漫/韩漫排行, 32 each).
pub fn rank() -> Result<Vec<PlatformSection>, String> {
    let (p, f) = base_url();
    let (bytes, _used) = http_get_with_fallback(
        &format!("{p}/app/api/rank/list"),
        &format!("{f}/app/api/rank/list"),
        USER_AGENT_LIZI,
    )?;
    let v: Value = serde_json::from_slice(&bytes).map_err(|e| format!("rank json: {e}"))?;
    parse_rank(&v)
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
        let items = parse_comic_list(sec.get("comic_list").unwrap_or(&Value::Null));
        if items.is_empty() {
            continue;
        }
        out.push(PlatformSection { title, items });
    }
    Ok(out)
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
        assert_eq!(secs.len(), 2); // 空栏目丢弃
        assert_eq!(secs[0].title, "热播日漫");
        let it = &secs[0].items[0];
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
}
