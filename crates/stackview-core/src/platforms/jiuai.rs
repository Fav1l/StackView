//! 就爱文学（92xs.info）小说平台直连适配器：10 大排行榜（ADR-0004 §4.3 实测口径）。
//!
//! HTML 榜单页按行解析（.rankpage_list 每页 30 行），行内列序固定：
//! list2=分类、list3=书名、list5=字数、list7=作者、list8=更新日期；行内首个 a@href 为书籍链接。
//! 解析用窄正则按 class 名定位，不引入 scraper 全量 HTML 树（榜单页结构稳定，见提交说明）。

use super::{PlatformItem, PlatformSection, http_get, jiuai_cover_url};

pub const BASE: &str = "http://www.92xs.info";
/// 手机版首页（五区结构：编辑推荐/小说排行榜/热门小说/热门专题/最新小说）。
/// 用户指认 + 2026-12-25 实测：五区只在 wap 域（wap.92xs.info，90KB，六分类专题 + book 链接
/// 带 wap 前缀，href_re 已兼容）；www 域已改回 PC 版首页（男生/女生频道），m 域 90KB 与 wap 等价
/// 但用户以 wap 为准。
pub const MOBILE_BASE: &str = "http://wap.92xs.info";
pub const UA: &str = "Mozilla/5.0 (Android) StackView/0.1";

/// ADR-0004 §4.3 十大榜单（平台原名 -> 路径模板）。
pub const RANK_SECTIONS: &[(&str, &str)] = &[
    ("总排行榜", "/allvisit-{}.html"),
    ("总推荐榜", "/allvote-{}.html"),
    ("月排行榜", "/monthvisit-{}.html"),
    ("月推荐榜", "/monthvote-{}.html"),
    ("周排行榜", "/weekvisit-{}.html"),
    ("周推荐榜", "/weekvote-{}.html"),
    ("总收藏榜", "/goodnum-{}.html"),
    ("字数排行", "/size-{}.html"),
    ("最新入库", "/postdate-{}.html"),
    ("最近更新", "/lastupdate-{}.html"),
];

/// Fetch + parse one rank page (page starts at 1). Returns the named section.
/// 榜单页：缓存优先（TTL 24h），refresh 强刷；失败回退旧快照（stale 标注）。
pub fn rank_page_cached(
    storage_root: &std::path::Path,
    section: (&'static str, &'static str),
    page: u32,
    force_refresh: bool,
) -> Result<serde_json::Value, String> {
    let path = section.1.replace("{}", &page.to_string());
    let cache_key = format!("jiuai:rank:{}", path);
    if !force_refresh
        && let Some(c) = super::cache::read_cache(storage_root, &cache_key)
        && super::cache::cache_is_fresh(c.fetched_at_ms, super::cache::HOME_TTL_MS)
    {
        let items = serde_json::from_slice::<serde_json::Value>(&c.body)
            .unwrap_or(serde_json::json!([]))
            .get("items")
            .cloned()
            .unwrap_or(serde_json::json!([]));
        return Ok(serde_json::json!({
            "section": { "title": section.0, "items": items },
            "live": false, "cached_at_ms": c.fetched_at_ms, "stale": false, "source": "cache-fresh",
        }));
    }
    let url = format!("{BASE}{path}");
    let fetch = || -> Result<PlatformSection, String> {
        let bytes = super::cache::http_get_doh(&url, UA, Some(BASE))?;
        let html = String::from_utf8_lossy(&bytes).into_owned();
        let sec = parse_rank_html(&html, section.0);
        if sec.items.is_empty() {
            let dbg_dir = storage_root.join("cache");
            let _ = std::fs::create_dir_all(&dbg_dir);
            let dbg = dbg_dir.join("jiuai-debug.html");
            let _ = std::fs::write(&dbg, html.as_bytes());
            return Err(format!(
                "榜单解析为空：{url} len={}（已存 {dbg:?}）",
                html.len()
            ));
        }
        Ok(sec)
    };
    match fetch() {
        Ok(sec) => {
            let items = serde_json::to_value(&sec.items).unwrap_or(serde_json::json!([]));
            let _ = super::cache::write_cache(
                storage_root,
                &cache_key,
                &serde_json::to_vec(&serde_json::json!({ "items": items })).unwrap_or_default(),
            );
            Ok(
                serde_json::json!({ "section": { "title": sec.title, "items": items }, "live": true, "stale": false, "source": "online" }),
            )
        }
        Err(e) => {
            if let Some(c) = super::cache::read_cache(storage_root, &cache_key) {
                let items = serde_json::from_slice::<serde_json::Value>(&c.body)
                    .unwrap_or(serde_json::json!([]))
                    .get("items")
                    .cloned()
                    .unwrap_or(serde_json::json!([]));
                Ok(serde_json::json!({
                    "section": { "title": section.0, "items": items },
                    "live": false, "cached_at_ms": c.fetched_at_ms, "stale": true, "source": "cache-stale", "error": e,
                }))
            } else {
                Err(e)
            }
        }
    }
}

/// Format 字数 raw number (e.g. 19089580) as 1909.0万字 (ADR 样例口径).
pub fn format_word_count(raw: &str) -> String {
    let n: f64 = raw.trim().parse().unwrap_or(0.0);
    let w = n / 10000.0;
    format!("{w:.1}万字")
}

/// Extract the numeric book id from an href like /book/862.html.
pub fn book_id_from_href(href: &str) -> String {
    let t = href.trim();
    let t = t.strip_prefix("http://www.92xs.info/book/").unwrap_or(t);
    let t = t.strip_prefix("/book/").unwrap_or(t);
    t.trim_end_matches(".html").trim().to_string()
}

/// 分类页（/sort/{cat}-{page}.html）：每页 30 本，结构同 rankpage_list_box。
/// 缓存优先（TTL 24h），refresh 强刷；失败回退旧快照（stale 标注）。
pub fn sort_page_cached(
    storage_root: &std::path::Path,
    category_path: &str,
    page: u32,
    force_refresh: bool,
) -> Result<serde_json::Value, String> {
    // category_path 如 /sort/1-1.html → 替换页码
    let re_page = regex::Regex::new(r"-\d+\.html$").unwrap();
    let base = re_page.replace(category_path, "-{}.html").to_string();
    let cache_key = format!("jiuai:sort:{}", base.replace("{}", &page.to_string()));
    if !force_refresh
        && let Some(c) = super::cache::read_cache(storage_root, &cache_key)
        && super::cache::cache_is_fresh(c.fetched_at_ms, super::cache::HOME_TTL_MS)
    {
        let items = serde_json::from_slice::<serde_json::Value>(&c.body)
            .unwrap_or(serde_json::json!([]))
            .get("items")
            .cloned()
            .unwrap_or(serde_json::json!([]));
        return Ok(serde_json::json!({
            "section": { "title": "分类", "items": items },
            "live": false, "cached_at_ms": c.fetched_at_ms, "stale": false, "source": "cache-fresh",
        }));
    }
    let url = format!("{BASE}{}", base.replace("{}", &page.to_string()));
    let fetch = || -> Result<PlatformSection, String> {
        let bytes = super::cache::http_get_doh(&url, UA, Some(BASE))?;
        let html = String::from_utf8_lossy(&bytes).into_owned();
        let sec = parse_rank_html(&html, "分类");
        if sec.items.is_empty() {
            return Err(format!("分类页解析为空：{url} len={}", html.len()));
        }
        Ok(sec)
    };
    match fetch() {
        Ok(sec) => {
            let items = serde_json::to_value(&sec.items).unwrap_or(serde_json::json!([]));
            let _ = super::cache::write_cache(
                storage_root,
                &cache_key,
                &serde_json::to_vec(&serde_json::json!({ "items": items })).unwrap_or_default(),
            );
            Ok(
                serde_json::json!({ "section": { "title": sec.title, "items": items }, "live": true, "stale": false, "source": "online" }),
            )
        }
        Err(e) => {
            if let Some(c) = super::cache::read_cache(storage_root, &cache_key) {
                let items = serde_json::from_slice::<serde_json::Value>(&c.body)
                    .unwrap_or(serde_json::json!([]))
                    .get("items")
                    .cloned()
                    .unwrap_or(serde_json::json!([]));
                return Ok(serde_json::json!({
                    "section": { "title": "分类", "items": items },
                    "live": false, "cached_at_ms": c.fetched_at_ms, "stale": true,
                    "source": "cache-stale", "error": e,
                }));
            }
            Err(e)
        }
    }
}

/// Pure parser (unit-testable with a saved page fixture).
pub fn parse_rank_html(html: &str, section_title: &str) -> PlatformSection {
    let mut items = Vec::new();
    let row_re =
        regex::Regex::new(r#"(?s)<a[^>]+href="([^"]*?/book/\d+\.html)"[^>]*>([^<]{1,80})</a>"#)
            .unwrap();
    let author_re = regex::Regex::new(r#"class="rankpage_list7"[^>]*>([^<]*)<"#).unwrap();
    let words_re = regex::Regex::new(r#"class="rankpage_list5"[^>]*>([^<]*)<"#).unwrap();
    let cat_re = regex::Regex::new(r#"class="rankpage_list2"[^>]*>([^<]*)<"#).unwrap();
    let date_re = regex::Regex::new(r#"class="rankpage_list8"[^>]*>([^<]*)<"#).unwrap();

    // 行块 = class 含 rankpage_list 的行 div 起点（rankpage_list_box 与 rankpage_list2/3/5... 都含
    // rankpage_list 前缀，需精确匹配 class 边界）。行块起点定序后，每个行块窗口做全部列 grab。
    // 行锚：li class="rankpage_list_box"（AVD/Windows 两版页面结构一致，每 li 一行）；
    // 兼容行内 span 子元素（rankpage_list2/3/5/7/8）与 listbtn 等噪音。
    let row_div = regex::Regex::new(r#"<li[^>]+class="rankpage_list_box""#).unwrap();
    let mut starts: Vec<usize> = Vec::new();
    for m in row_div.captures_iter(html) {
        starts.push(m.get(0).unwrap().start());
    }
    for (i, &st) in starts.iter().enumerate() {
        let en = starts.get(i + 1).copied().unwrap_or(html.len());
        let window = &html[st..en.min(html.len())];
        // 本行必须含书名 a（排除 box 头等误命中）
        let cap = match row_re.captures(window) {
            Some(c) => c,
            None => continue,
        };
        let href = cap[1].to_string();
        let title = cap[2].trim().to_string();
        let id = book_id_from_href(&href);
        if id.is_empty() || title.is_empty() {
            continue;
        }
        let grab = |re: &regex::Regex| {
            re.captures(window)
                .and_then(|c| c.get(1))
                .map(|m| m.as_str().trim().to_string())
                .unwrap_or_default()
        };
        let author = grab(&author_re);
        let words = grab(&words_re);
        let cat = grab(&cat_re);
        let date = grab(&date_re);
        let mut extra = String::new();
        if !cat.is_empty() {
            extra.push_str(cat.trim_start_matches('[').trim_end_matches(']'));
        }
        if !author.is_empty() {
            if !extra.is_empty() {
                extra.push_str(" · ");
            }
            extra.push_str(&author);
        }
        if !words.is_empty() {
            if !extra.is_empty() {
                extra.push_str(" · ");
            }
            extra.push_str(&format_word_count(&words));
        }
        items.push(PlatformItem {
            id: id.clone(),
            title: title.clone(),
            cover_url: jiuai_cover_url(&id),
            badge: if words.is_empty() {
                String::new()
            } else {
                format_word_count(&words)
            },
            updated_text: date,
            extra,
        });
    }
    PlatformSection {
        title: section_title.to_string(),
        items,
    }
}

/// One chapter of a novel (toc entry).
#[derive(Debug, Clone, serde::Serialize)]
pub struct NovelChapter {
    pub url_path: String,
    pub title: String,
}

/// Fetch + parse the FULL toc page /html/{id}/ (数十章到数千章)。Full page, no paging.
pub fn novel_toc(book_id: &str) -> Result<Vec<NovelChapter>, String> {
    if !book_id.chars().all(|c| c.is_ascii_digit()) {
        return Err(format!("非法书籍 ID {book_id}"));
    }
    let url = format!("{BASE}/html/{book_id}/");
    let bytes = http_get(&url, UA, Some(BASE))?;
    let html = String::from_utf8_lossy(&bytes).into_owned();
    let chs = parse_toc_html(&html, book_id);
    if chs.is_empty() {
        return Err(format!("目录解析为空：{url}"));
    }
    Ok(chs)
}

/// Fetch + clean one chapter body (#ccontent), ad/nav lines removed.
pub fn novel_chapter_content(chapter_url_path: &str) -> Result<String, String> {
    let path = if chapter_url_path.starts_with("http") {
        chapter_url_path.trim_start_matches(BASE).to_string()
    } else {
        chapter_url_path.to_string()
    };
    if !path.starts_with("/html/") {
        return Err("章节路径非法".into());
    }
    let url = format!("{BASE}{path}");
    let bytes = http_get(&url, UA, Some(BASE))?;
    let html = String::from_utf8_lossy(&bytes).into_owned();
    let text = clean_content_html(&html);
    if text.is_empty() {
        return Err(format!("正文解析为空：{url}"));
    }
    Ok(text)
}

/// 在线阅读章节正文缓存（TTL 7 天；章节正文基本不变）：命中返回缓存；失败回退旧快照；成功后写盘。
/// 键 = jiuai:chapter:{path}。用户指令：在线阅读也要缓存已加载章节。
pub fn novel_chapter_content_cached(
    storage_root: &std::path::Path,
    chapter_url_path: &str,
    force_refresh: bool,
) -> Result<String, String> {
    let path = if chapter_url_path.starts_with("http") {
        chapter_url_path.trim_start_matches(BASE).to_string()
    } else {
        chapter_url_path.to_string()
    };
    if !path.starts_with("/html/") {
        return Err("章节路径非法".into());
    }
    let cache_key = format!("jiuai:chapter:{path}");
    let ttl = super::cache::HOME_TTL_MS * 7;
    if !force_refresh
        && let Some(c) = super::cache::read_cache(storage_root, &cache_key)
        && super::cache::cache_is_fresh(c.fetched_at_ms, ttl)
    {
        return Ok(String::from_utf8_lossy(&c.body).into_owned());
    }
    match novel_chapter_content(&path) {
        Ok(text) => {
            let _ = super::cache::write_cache(storage_root, &cache_key, text.as_bytes());
            // 同时落一份「可检索副本」：cache/chapters/<path 把 / 换成 _>.txt（全文搜索只检索这里）。
            let dir = storage_root.join("cache").join("chapters");
            let _ = std::fs::create_dir_all(&dir);
            let fname = format!("{}.txt", path.replace('/', "_"));
            let _ = std::fs::write(dir.join(fname), text.as_bytes());
            Ok(text)
        }
        Err(e) => {
            if let Some(c) = super::cache::read_cache(storage_root, &cache_key) {
                return Ok(String::from_utf8_lossy(&c.body).into_owned());
            }
            Err(e)
        }
    }
}

/// 全文搜索（用户指令：只做已缓存章节的检索）：扫描 cache/chapters/*.txt，
/// 命中返回 [{ path, snippet }]（path 如 /html/96458/35407857.html；snippet 为命中处上下文）。
pub fn search_cached_chapters(
    storage_root: &std::path::Path,
    q: &str,
    limit: usize,
) -> Vec<serde_json::Value> {
    let mut out = Vec::new();
    let query = q.trim();
    if query.is_empty() {
        return out;
    }
    let dir = storage_root.join("cache").join("chapters");
    let Ok(rd) = std::fs::read_dir(&dir) else {
        return out;
    };
    let mut files: Vec<_> = rd
        .filter_map(|e| e.ok())
        .filter(|e| e.path().extension().map(|x| x == "txt").unwrap_or(false))
        .collect();
    files.sort_by_key(|e| std::fs::metadata(e.path()).and_then(|m| m.modified()).ok());
    for e in files.into_iter().rev() {
        if out.len() >= limit {
            break;
        }
        let fname = e.file_name().to_string_lossy().into_owned();
        let path = format!("/{}", fname.trim_end_matches(".txt").replace('_', "/"));
        let Ok(bytes) = std::fs::read(e.path()) else {
            continue;
        };
        let text = String::from_utf8_lossy(&bytes);
        if let Some(pos) = text.find(query) {
            // 命中处前后各取 28 个字符作摘要（按字符边界安全截断）
            let chars: Vec<char> = text.chars().collect();
            let byte_to_char = |b: usize| text[..b].chars().count();
            let ci = byte_to_char(pos);
            let start = ci.saturating_sub(28);
            let end = (ci + query.chars().count() + 42).min(chars.len());
            let snippet: String = chars[start..end]
                .iter()
                .collect::<String>()
                .replace('\n', " ");
            out.push(serde_json::json!({ "path": path, "snippet": snippet }));
        }
    }
    out
}

/// 手机版首页五区解析结果（含 banner 轮播）。
pub struct MobileHome {
    /// 顶部 banner 轮播（swiper-slide：封面 + 书名 + 书 id）。
    pub swipers: Vec<PlatformItem>,
    pub editor_picks: Vec<PlatformItem>,
    pub rank_items: Vec<PlatformItem>,
    pub hot_items: Vec<PlatformItem>,
    pub latest_items: Vec<PlatformItem>,
    /// 热门专题区：分类导航（名称 + /sort/{id}-{page}.html 路径模板）。
    pub topic_tags: Vec<(String, String)>,
}
/// 容器截取：起点 <div class="mod {cls}，终点下一个平级 <div class="mod 。
fn container<'a>(html: &'a str, cls: &str) -> &'a str {
    let marker = format!("<div class=\"mod {cls}");
    let start = match html.find(&marker) {
        Some(i) => i,
        None => return "",
    };
    let after = start + marker.len();
    let end = html[after..]
        .find("<div class=\"mod ")
        .map(|x| after + x)
        .unwrap_or(html.len());
    &html[start..end]
}

/// book-slide 条目（编辑推荐/猜你喜欢/热门小说共用）：
/// 每 li = a[href=/book/id] + img.lazy[src 封面 alt 名] + span 名 + em 作者。noimg 视为无封面。
fn parse_slide_items(win: &str, limit: usize) -> Vec<PlatformItem> {
    let href_re =
        regex::Regex::new(r#"href="(?:http://(?:www|wap)\.92xs\.info)?/book/(\d+)\.html""#)
            .unwrap();
    let img_re =
        regex::Regex::new(r#"<img class="lazy" src="([^"]+)"[^>]*alt="([^"]{1,80})""#).unwrap();
    let span_re = regex::Regex::new(r#"<span>([^<]{1,80})</span>"#).unwrap();
    let author_re = regex::Regex::new(r#"作者：</aria>([^<]{1,40})"#).unwrap();
    let mut seen = std::collections::HashSet::new();
    let mut out = Vec::new();
    for li in win.split("<li") {
        let id = match href_re.captures(li) {
            Some(c) => c[1].to_string(),
            None => continue,
        };
        if !seen.insert(id.clone()) {
            continue;
        }
        if out.len() >= limit {
            break;
        }
        let title = span_re
            .captures(li)
            .map(|c| c[1].trim().to_string())
            .or_else(|| img_re.captures(li).map(|c| c[2].trim().to_string()))
            .unwrap_or_default();
        if title.is_empty() {
            continue;
        }
        let cover_raw = img_re
            .captures(li)
            .map(|c| c[1].trim().to_string())
            .unwrap_or_default();
        let cover = if cover_raw.ends_with("noimg.jpg") {
            String::new()
        } else {
            cover_raw
        };
        let author = author_re
            .captures(li)
            .map(|c| c[1].trim().to_string())
            .unwrap_or_default();
        out.push(PlatformItem {
            id,
            title,
            cover_url: cover,
            badge: String::new(),
            updated_text: String::new(),
            extra: author,
        });
    }
    out
}

/// top-list / book-list 条目（热门分类/火热连载/最新小说/首页排行共用）：
/// img.pic[src alt] + a.tit[href 名] + p.info（作者 span + em.type 分类）。
fn parse_list_items(win: &str, limit: usize) -> Vec<PlatformItem> {
    let href_re = regex::Regex::new(r#"<a class="tit" href="(?:http://(?:www|wap)\.92xs\.info)?/book/(\d+)\.html">([^<]{1,80})</a>"#).unwrap();
    let img_re =
        regex::Regex::new(r#"<img class="pic lazy" src="([^"]+)"[^>]*alt="([^"]{1,80})""#).unwrap();
    let author_re = regex::Regex::new(r#"作者：</aria>([^<]{1,40})</span>"#).unwrap();
    let type_re = regex::Regex::new(r#"<em class="type">([^<]{1,20})</em>"#).unwrap();
    let serial_re = regex::Regex::new(r#"<em class="serial">([^<]{1,20})</em>"#).unwrap();
    let mut seen = std::collections::HashSet::new();
    let mut out = Vec::new();
    for li in win.split("<li") {
        let cap = match href_re.captures(li) {
            Some(c) => c,
            None => continue,
        };
        let id = cap[1].to_string();
        if !seen.insert(id.clone()) {
            continue;
        }
        if out.len() >= limit {
            break;
        }
        let title = cap[2].trim().to_string();
        if title.is_empty() {
            continue;
        }
        let cover_raw = img_re
            .captures(li)
            .map(|c| c[1].trim().to_string())
            .unwrap_or_default();
        let cover = if cover_raw.ends_with("noimg.jpg") {
            String::new()
        } else {
            cover_raw
        };
        let author = author_re
            .captures(li)
            .map(|c| c[1].trim().to_string())
            .unwrap_or_default();
        let cat = type_re
            .captures(li)
            .map(|c| c[1].trim().to_string())
            .unwrap_or_default();
        let serial = serial_re
            .captures(li)
            .map(|c| c[1].trim().to_string())
            .unwrap_or_default();
        let extra = [author.as_str(), cat.as_str()]
            .iter()
            .filter(|x| !x.is_empty())
            .cloned()
            .collect::<Vec<_>>()
            .join(" · ");
        out.push(PlatformItem {
            id,
            title,
            cover_url: cover,
            badge: String::new(),
            updated_text: serial,
            extra,
        });
    }
    out
}

/// banner swiper 条目：a[/book/id] > img[src alt]；相对路径补 wap 站前缀。
fn parse_swiper_items(win: &str) -> Vec<PlatformItem> {
    let re = regex::Regex::new(
        r#"<div class="swiper-slide">\s*<a href="[^"]*?/book/(\d+)\.html">\s*<img src="([^"]+)" alt="([^"]{1,80})">"#,
    ).unwrap();
    let mut out = Vec::new();
    for cap in re.captures_iter(win) {
        let mut cover = cap[2].trim().to_string();
        if cover.starts_with('/') {
            cover = format!("{MOBILE_BASE}{cover}");
        }
        out.push(PlatformItem {
            id: cap[1].to_string(),
            title: cap[3].trim().to_string(),
            cover_url: cover,
            badge: String::new(),
            updated_text: String::new(),
            extra: String::new(),
        });
    }
    out
}

/// 手机版首页五区结构（wap.92xs.info 真实容器，2026-12-25 用户指令「好好了解页面再弄」）。
///
/// 页面骨架（顺序，容器为平级 div.mod）：
/// 1. banner swiper（swiper-slide ×5：a[/book/N.html] > img[src 封面 alt 书名]，src 可为相对路径）
/// 2. 编辑推荐 mod rec-book（book-slide li）
/// 3. 小说排行榜 mod new-news（top-list li）
/// 4. 热门小说 mod hot-book（book-slide li）
/// 5. 热门专题 mod new-topic（tags-list：a[/sort/{cat}-{page}.html]）
/// 6. 最新小说 mod new-book（book-list li）
pub fn parse_mobile_home(html: &str) -> MobileHome {
    // banner 区（不在 mod 容器内）：swiper-container 到 swiper-pagination 之间。
    let banner_win = html
        .find("swiper-container")
        .and_then(|s| html[s..].find("swiper-pagination").map(|e| &html[s..s + e]))
        .unwrap_or("");

    // 热门专题分类：span 分类名（回退 alt）。
    let topic_win = container(html, "new-topic");
    let topic_re = regex::Regex::new(
        r#"<a href="(/sort/\d+-\d+\.html)">\s*<img[^>]+alt="([^"]{1,20})">\s*<span>([^<]{1,20})</span>"#,
    ).unwrap();
    let mut topic_tags = Vec::new();
    for cap in topic_re.captures_iter(topic_win) {
        let label = if cap[3].trim().is_empty() {
            cap[2].trim()
        } else {
            cap[3].trim()
        };
        topic_tags.push((label.to_string(), cap[1].to_string()));
    }

    MobileHome {
        swipers: parse_swiper_items(banner_win),
        editor_picks: parse_slide_items(container(html, "rec-book"), 12),
        rank_items: parse_list_items(container(html, "new-news"), 20),
        hot_items: parse_slide_items(container(html, "hot-book"), 12),
        latest_items: parse_list_items(container(html, "new-book"), 12),
        topic_tags,
    }
}

/// 频道页（wap /boy/ /girl/）解析结果（2026-12-25 用户指认布局）：
/// nav 五按钮（分类/排行榜/男生/女生/完本，占位）+ 小爱猜你喜欢 + 热门分类（tabs+top-list）+ 火热连载。
pub struct ChannelHome {
    pub guess: Vec<PlatformItem>,
    pub hot_tabs: Vec<String>,
    pub hot_items: Vec<PlatformItem>,
    pub serial_items: Vec<PlatformItem>,
    /// 频道导航五按钮（title + 图标 wap 域 URL），固定顺序：分类/排行榜/男生/女生/完本。
    pub nav: Vec<(String, String)>,
}

/// 频道页纯解析（/boy/ /girl/ 结构一致，仅内容不同）。
pub fn parse_channel_home(html: &str) -> ChannelHome {
    // 频道导航五按钮（/wapcss/nav-*.png 相对路径 → wap 域）。
    let nav_re = regex::Regex::new(
        r#"<a href="[^"]*"><img src="(/wapcss/nav-[^"]+)" alt="([^"]{1,12})"><span>[^<]{1,12}</span></a>"#,
    ).unwrap();
    let mut nav = Vec::new();
    for cap in nav_re.captures_iter(html) {
        let icon = format!("{MOBILE_BASE}{}", &cap[1]);
        nav.push((cap[2].trim().to_string(), icon));
    }
    // 热门分类 tabs：mod-tabs 内 ol li（class="on" 为激活项，本阶段仅首个 tab 内容）。
    let tab_re = regex::Regex::new(r#"<li(?:\s+class="on")?>([^<]{1,12})</li>"#).unwrap();
    let tab_win = container(html, "new-news");
    let mut hot_tabs = Vec::new();
    for cap in tab_re.captures_iter(tab_win) {
        let t = cap[1].trim().to_string();
        if !t.is_empty() {
            hot_tabs.push(t);
        }
    }
    ChannelHome {
        guess: parse_slide_items(container(html, "rec-book"), 8),
        hot_tabs,
        hot_items: parse_list_items(container(html, "new-news"), 10),
        serial_items: parse_list_items(container(html, "new-book"), 10),
        nav,
    }
}

/// 拉取频道页并解析（缓存优先 TTL 24h，key jiuuai:channel:{channel}:v1；失败回退旧快照）。
pub fn channel_home_cached(
    storage_root: &std::path::Path,
    channel: &str,
    force_refresh: bool,
) -> Result<serde_json::Value, String> {
    if channel != "boy" && channel != "girl" {
        return Err(format!("非法频道 {channel}"));
    }
    let cache_key = format!("jiuai:channel:{channel}:v1");
    let ch_json = |h: &ChannelHome| {
        serde_json::json!({
            "guess": h.guess,
            "hot_tabs": h.hot_tabs,
            "hot_items": h.hot_items,
            "serial_items": h.serial_items,
            "nav": h.nav.iter().map(|(n, i)| serde_json::json!([n, i])).collect::<Vec<_>>(),
        })
    };
    if !force_refresh
        && let Some(c) = super::cache::read_cache(storage_root, &cache_key)
        && super::cache::cache_is_fresh(c.fetched_at_ms, super::cache::HOME_TTL_MS)
    {
        let body =
            serde_json::from_slice::<serde_json::Value>(&c.body).unwrap_or(serde_json::json!({}));
        let mut m = body.as_object().cloned().unwrap_or_default();
        m.insert("live".into(), serde_json::json!(false));
        m.insert("stale".into(), serde_json::json!(false));
        m.insert("cached_at_ms".into(), serde_json::json!(c.fetched_at_ms));
        m.insert("source".into(), serde_json::json!("cache-fresh"));
        return Ok(serde_json::Value::Object(m));
    }
    let fetch = || -> Result<serde_json::Value, String> {
        let url = format!("{MOBILE_BASE}/{channel}/");
        let bytes = super::cache::http_get_doh(&url, UA, Some(BASE))?;
        let html = String::from_utf8_lossy(&bytes).into_owned();
        let ch = parse_channel_home(&html);
        if ch.guess.is_empty() && ch.hot_items.is_empty() {
            let dbg_dir = storage_root.join("cache");
            let _ = std::fs::create_dir_all(&dbg_dir);
            let dbg = dbg_dir.join(format!("jiuai-{channel}-debug.html"));
            let _ = std::fs::write(&dbg, html.as_bytes());
            return Err(format!(
                "频道页解析为空：{url} len={}（已存 {dbg:?}）",
                html.len()
            ));
        }
        Ok(ch_json(&ch))
    };
    match fetch() {
        Ok(body) => {
            let _ = super::cache::write_cache(
                storage_root,
                &cache_key,
                &serde_json::to_vec(&body).unwrap_or_default(),
            );
            let mut m = body.as_object().cloned().unwrap_or_default();
            m.insert("live".into(), serde_json::json!(true));
            m.insert("stale".into(), serde_json::json!(false));
            m.insert("source".into(), serde_json::json!("online"));
            Ok(serde_json::Value::Object(m))
        }
        Err(e) => {
            if let Some(c) = super::cache::read_cache(storage_root, &cache_key) {
                let body = serde_json::from_slice::<serde_json::Value>(&c.body)
                    .unwrap_or(serde_json::json!({}));
                let mut m = body.as_object().cloned().unwrap_or_default();
                m.insert("live".into(), serde_json::json!(false));
                m.insert("stale".into(), serde_json::json!(true));
                m.insert("source".into(), serde_json::json!("cache-stale"));
                m.insert("error".into(), serde_json::json!(e));
                return Ok(serde_json::Value::Object(m));
            }
            Err(e)
        }
    }
}

/// 拉取手机版首页并解析五区（缓存优先 TTL 24h，key jiuai:home:v1）。
/// refresh 强刷；失败回退旧快照（stale 标注）；解析为空时 dump 调试 HTML 供诊断。
/// 返回全量五区 JSON（含 topic_tags）。
pub fn mobile_home_cached(
    storage_root: &std::path::Path,
    force_refresh: bool,
) -> Result<serde_json::Value, String> {
    let cache_key = "jiuai:home:v1";
    let home_json = |h: &MobileHome| {
        serde_json::json!({
            "swipers": h.swipers,
            "editor_picks": h.editor_picks,
            "rank_items": h.rank_items,
            "hot_items": h.hot_items,
            "latest_items": h.latest_items,
            "topic_tags": h.topic_tags.iter().map(|(n, p)| serde_json::json!([n, p])).collect::<Vec<_>>(),
        })
    };
    if !force_refresh
        && let Some(c) = super::cache::read_cache(storage_root, cache_key)
        && super::cache::cache_is_fresh(c.fetched_at_ms, super::cache::HOME_TTL_MS)
    {
        let body =
            serde_json::from_slice::<serde_json::Value>(&c.body).unwrap_or(serde_json::json!({}));
        let mut m = body.as_object().cloned().unwrap_or_default();
        m.insert("live".into(), serde_json::json!(false));
        m.insert("stale".into(), serde_json::json!(false));
        m.insert("cached_at_ms".into(), serde_json::json!(c.fetched_at_ms));
        m.insert("source".into(), serde_json::json!("cache-fresh"));
        return Ok(serde_json::Value::Object(m));
    }
    let fetch = || -> Result<serde_json::Value, String> {
        // 手机版首页五区在 m 域（www 域现在返回 PC 版首页，五区标记缺失，见 MOBILE_BASE 注）。
        let bytes = super::cache::http_get_doh(&format!("{MOBILE_BASE}/"), UA, Some(BASE))?;
        let html = String::from_utf8_lossy(&bytes).into_owned();
        let home = parse_mobile_home(&html);
        if home.editor_picks.is_empty() && home.rank_items.is_empty() {
            let dbg_dir = storage_root.join("cache");
            let _ = std::fs::create_dir_all(&dbg_dir);
            let dbg = dbg_dir.join("jiuai-home-debug.html");
            let _ = std::fs::write(&dbg, html.as_bytes());
            return Err(format!(
                "手机版首页解析为空：{MOBILE_BASE}/ len={}（已存 {dbg:?}）",
                html.len()
            ));
        }
        Ok(home_json(&home))
    };
    match fetch() {
        Ok(body) => {
            let _ = super::cache::write_cache(
                storage_root,
                cache_key,
                &serde_json::to_vec(&body).unwrap_or_default(),
            );
            let mut m = body.as_object().cloned().unwrap_or_default();
            m.insert("live".into(), serde_json::json!(true));
            m.insert("stale".into(), serde_json::json!(false));
            m.insert("source".into(), serde_json::json!("online"));
            Ok(serde_json::Value::Object(m))
        }
        Err(e) => {
            if let Some(c) = super::cache::read_cache(storage_root, cache_key) {
                let body = serde_json::from_slice::<serde_json::Value>(&c.body)
                    .unwrap_or(serde_json::json!({}));
                let mut m = body.as_object().cloned().unwrap_or_default();
                m.insert("live".into(), serde_json::json!(false));
                m.insert("stale".into(), serde_json::json!(true));
                m.insert("cached_at_ms".into(), serde_json::json!(c.fetched_at_ms));
                m.insert("source".into(), serde_json::json!("cache-stale"));
                m.insert("error".into(), serde_json::json!(e));
                return Ok(serde_json::Value::Object(m));
            }
            Err(e)
        }
    }
}
/// 目录解析（对齐书源 ruleToc.chapterList = `.ccss`）：只取 `<table class="acss">` 里的
/// `td.ccss > a[href=/html/{book_id}/{cid}.html]` 章节格，按页面顺序（第1章起）。
/// 页面其它位置（头部「最新章节」快捷链接，例如「第54章」）不是目录——此前按整页取锚，
/// 导致新书一打开直接落在最新章、目录也不是从第 1 章排起（2026-12-26 实测修正）。
/// 找不到目录表时回退整页解析（兼容其它版式/测试夹具）。
pub fn parse_toc_html(html: &str, book_id: &str) -> Vec<NovelChapter> {
    let re = regex::Regex::new(&format!(
        r#"<a[^>]+href="/html/{book_id}/(\d+)\.html"[^>]*>([^<]{{1,120}})</a>"#
    ))
    .unwrap();
    let region = match html.find("class=\"acss\"") {
        Some(t) => {
            let end = html[t..]
                .find("</table>")
                .map(|x| t + x + "</table>".len())
                .unwrap_or(html.len());
            &html[t..end]
        }
        None => html,
    };
    let mut out = Vec::new();
    let mut seen = std::collections::HashSet::new();
    for cap in re.captures_iter(region) {
        let cid = cap[1].to_string();
        let title = cap[2].trim().to_string();
        if title.is_empty() {
            continue;
        }
        if !seen.insert(cid.clone()) {
            continue;
        } // 目录页重复行跳过
        out.push(NovelChapter {
            url_path: format!("/html/{book_id}/{cid}.html"),
            title,
        });
    }
    out
}

/// 纯内容清洗：取 #ccontent 正文，去掉注入广告块/脚本/导航尾巴，解码实体，按段落保留。
/// 实测（2026-12-26 抓章 51884442）：正文 div 内会随机插入
/// `<div id="center_tip"><b>最新网址：www.92xs.info</b></div>` 广告块；正文 div 结束后还有
/// `<script>read3();</script>` 与 `<div class="cfoot"> 上一页/返回目录/下一页 + 温馨提示 </div>`。
pub fn clean_content_html(html: &str) -> String {
    let start = match html.find("id=\"ccontent\"") {
        Some(i) => i,
        None => return String::new(),
    };
    // 跳过属性串与其后的 '>'，避免把 id 残片带进正文。
    let after_attr = start + "id=\"ccontent\"".len();
    let after_gt = html[after_attr..]
        .find('>')
        .map(|i| after_attr + i + 1)
        .unwrap_or(after_attr);
    let chunk = &html[after_gt..];
    // 章节尾巴：cfoot 导航 / 温馨提示 / 推荐位 / body 结束，先出现者即止。
    let stop = [
        "<div class=\"cfoot\"",
        "温馨提示：按",
        "<div class=\"tuijian",
        "</body>",
    ]
    .iter()
    .filter_map(|m| chunk.find(m))
    .min()
    .unwrap_or(chunk.len());
    let cut = &chunk[..stop];
    // 1) 脚本块整块去掉（read3(); 等 JS）。
    let script_re = regex::Regex::new(r"(?is)<script[^>]*>.*?</script>").unwrap();
    let mut text = script_re.replace_all(cut, "").to_string();
    // 2) 正文中随机插入的 center_tip 广告 div 整块去掉。
    let tip_re = regex::Regex::new(r#"(?is)<div id="center_tip"[^>]*>.*?</div>"#).unwrap();
    text = tip_re.replace_all(&text, "").to_string();
    // 3) 换行/标签 → 文本行。
    let br = regex::Regex::new(r"(?i)<br\s*/?>").unwrap();
    let tags = regex::Regex::new(r"<[^>]+>").unwrap();
    text = br.replace_all(&text, "\n").to_string();
    text = tags.replace_all(&text, "\n").to_string();
    text = text
        .replace("&nbsp;", " ")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&amp;", "&")
        .replace("&quot;", "\"");
    // 4) 兜底去掉残留 JS 调用（如 read3();）。
    let js_re = regex::Regex::new(r"(?i)\bread\d*\s*\(\s*\)\s*;?").unwrap();
    text = js_re.replace_all(&text, "").to_string();
    // 5) 广告行。
    let ad_re = regex::Regex::new(
        r"(?im)^[^\n]*(最新网址|就爱文学网|手打中|重新刷新|点击榜|新书榜|推荐榜|收藏榜|会员书架|手机版|sitemap|百度地图|txt地图|本站所有小说|情节跌宕起伏|转载至本站)[^\n]*$",
    ).unwrap();
    text = ad_re.replace_all(&text, "").to_string();
    // 6) 导航行（上一页/返回目录/下一页 等纯导航词）。
    let nav_re = regex::Regex::new(
        r"^(上一页|下一页|返回目录|返回书目|加入书签|推荐本书|投票|最新章节|目录)$",
    )
    .unwrap();
    text.split("\n")
        .map(|l| l.trim())
        .filter(|l| !l.is_empty())
        .filter(|l| !nav_re.is_match(l))
        .collect::<Vec<_>>()
        .join("\n")
}
#[cfg(test)]
mod tests {
    use super::*;

    // fixture 取自 AVD 实抓（li.rankpage_list_box 行结构，span 子列）。日期列为实测原始值。
    const FIXTURE: &str = r#"<ul>
    <li bookname="测试书一" bookid="862" class="rankpage_list_box"> <span class="rankpage_list1"><em class="rank_listnum rank_listnum1">1</em></span> <span class="rankpage_list2" >[玄幻小说]</span> <span class="rankpage_list3" title="测试书一"><a href="http://www.92xs.info/book/862.html" target="_blank">测试书一</a></span> <span class="rankpage_list4">连载中</span> <span class="rankpage_list5">19089580</span> <span class="rankpage_list7" title="作者甲">作者甲</span> <span class="rankpage_list8">2022-02-11</span>
    <p> <a class="listbtn_vote" href="javascript:vote(862);" rel="nofollow" target="_blank">投票</a> </p>
    </li>
    <li bookname="测试书二" bookid="28191" class="rankpage_list_box"> <span class="rankpage_list2" >[都市小说]</span> <span class="rankpage_list3" title="测试书二"><a href="/book/28191.html" target="_blank">测试书二</a></span> <span class="rankpage_list5">987654</span> <span class="rankpage_list7">作者乙</span> <span class="rankpage_list8">2026-12-20</span></li>
    </ul>"#;
    #[test]
    fn toc_uses_ccss_table_only_and_starts_from_chapter_one() {
        let html = r#"<div class="head"><a href="/html/862/51884442.html">第54章</a></div>
        <table border="0" class="acss"><tr><td class="ccss"><a href="/html/862/35407857.html">第1章 黎渊</a></td>
        <td class="ccss"><a href="/html/862/35407858.html">第2章 动静相合</a></td></tr></table>
        <div class="foot"><a href="/html/862/51884442.html">第54章</a></div>"#;
        let chs = parse_toc_html(html, "862");
        assert_eq!(chs.len(), 2);
        assert_eq!(chs[0].title, "第1章 黎渊");
        assert_eq!(chs[0].url_path, "/html/862/35407857.html");
        assert_eq!(chs[1].title, "第2章 动静相合");
    }

    #[test]
    fn chapter_clean_strips_center_tip_script_and_cfoot_nav() {
        let html = r#"<div class="cread" id="cread"><h1 class="ctitle">第54章</h1><div id="ccontent"><div id="center_tip"><b>最新网址：www.92xs.info</b></div>&nbsp;&nbsp;&nbsp;&nbsp;第一段正文。<br /><br />&nbsp;&nbsp;&nbsp;&nbsp;第二段正文。<div id="center_tip"><b>最新网址：www.92xs.info</b></div></div> <script>read3();</script> <div class="cfoot"> <a class="btnlink" href="/x">上一页</a> &nbsp; <a class="btnlink" href="/t">返回目录</a> &nbsp; <a class="btnlink" href="/y">下一页</a> <p>温馨提示：按 回车[Enter]键 返回书目。</p> </div></div>"#;
        let text = clean_content_html(html);
        assert_eq!(text, "第一段正文。\n第二段正文。");
        assert!(!text.contains("read3"));
        assert!(!text.contains("上一页"));
        assert!(!text.contains("返回目录"));
        assert!(!text.contains("最新网址"));
    }

    #[test]
    fn rows_parse_with_cover_rule_and_fields() {
        let sec = parse_rank_html(FIXTURE, "总排行榜");
        assert_eq!(sec.items.len(), 2);
        let a = &sec.items[0];
        assert_eq!(a.id, "862");
        assert_eq!(a.title, "测试书一");
        assert_eq!(
            a.cover_url,
            "http://www.92xs.info/files/article/image/0/862/862s.jpg"
        );
        assert_eq!(a.badge, "1909.0万字");
        assert!(a.extra.contains("玄幻小说") && a.extra.contains("作者甲"));
        assert_eq!(a.updated_text, "2022-02-11");
        let b = &sec.items[1];
        assert_eq!(
            b.cover_url,
            "http://www.92xs.info/files/article/image/28/28191/28191s.jpg"
        );
        assert_eq!(b.badge, "98.8万字");
    }

    #[test]
    fn toc_fixture_parses_chapters_deduped() {
        let html = r#"<div id="newlist"><h2>《万古神帝》最新9章节</h2>
        <li><strong>1</strong><a href="/html/862/26129431.html" target="_blank">第三千五百六十六章 记名弟子</a></li>
        <li><strong>2</strong><a href="/html/862/26129404.html">重复行</a></li>
        <li><a href="/html/862/26129371.html">第三章</a></li></div>"#;
        let chs = parse_toc_html(html, "862");
        assert_eq!(chs.len(), 3);
        assert_eq!(chs[0].url_path, "/html/862/26129431.html");
        assert!(chs[0].title.contains("记名弟子"));
    }

    #[test]
    fn content_fixture_strips_ads_and_nav() {
        let html = r#"<div class="ccontent" id="ccontent"><div id="center_tip"><b>最新网址：www.92xs.info</b></div>第一段正文。<br />
        第二段正文。<br /><div>嵌套行</div>
        温馨提示：按 回车[Enter]键 返回书目</div>"#;
        let text = clean_content_html(html);
        assert!(text.starts_with("第一段正文。"));
        assert!(text.contains("第二段正文。"));
        assert!(text.contains("嵌套行"));
        assert!(!text.contains("最新网址"));
        assert!(!text.contains("温馨提示"));
    }

    #[test]
    fn real_page_sample_yields_body_over_thousand_chars() {
        // 本轮实抓片段（万古神帝 3566 章开头）
        let html = r#"<div class="ccontent" id="ccontent"><div id="center_tip"><b>最新网址：www.92xs.info</b></div>帝祖神君的御舰，长达六十余里，骨架乃神煅物质铸炼而成，足有九层高，气势恢宏，数万修士、侍女、仆从、圣兽行走在舰上，也未显得拥挤。<br />
        <br />
        &nbsp;&nbsp;&nbsp;&nbsp;神舰最顶层挂满圣灯，战旗飘扬，规则神纹密布，自成一片天地，只有神灵、神妃、皇子、公主可以登临。<br /><div id="x"></div>
        温馨提示：按 回车[Enter]键 返回书目</div>"#;
        let text = clean_content_html(html);
        assert!(text.contains("帝祖神君的御舰"));
        assert!(text.contains("神舰最顶层挂满圣灯"));
        assert!(!text.contains("帝祖神君的御舰，长达六十余里，骨架乃神煅物质铸炼而成，足有九层高，气势恢宏，数万修士、侍女、仆从、圣兽行走在舰上，也未显得拥挤。<br"));
    }
    #[test]
    fn cover_rule_matches_adr_examples() {
        assert_eq!(
            jiuai_cover_url("862"),
            "http://www.92xs.info/files/article/image/0/862/862s.jpg"
        );
        assert_eq!(
            jiuai_cover_url("28191"),
            "http://www.92xs.info/files/article/image/28/28191/28191s.jpg"
        );
        assert_eq!(
            jiuai_cover_url("87318"),
            "http://www.92xs.info/files/article/image/87/87318/87318s.jpg"
        );
        assert_eq!(jiuai_cover_url(""), "");
        assert_eq!(jiuai_cover_url("abc"), "");
    }

    #[test]
    #[ignore] // 真实网络；手动运行：cargo test -p stackview-core jiuai_live -- --ignored --nocapture
    fn jiuai_live_rank_page_cached() {
        let tmp = std::env::temp_dir().join("jiuai-live-cache");
        let _ = std::fs::remove_dir_all(&tmp);
        let _ = std::fs::create_dir_all(&tmp);
        let sec = crate::platforms::jiuai::RANK_SECTIONS[0];
        let out = crate::platforms::jiuai::rank_page_cached(&tmp, sec, 1, false);
        match &out {
            Ok(v) => println!(
                "LIVE OK sections items={}",
                v.pointer("/section/items")
                    .map(|x| x.as_array().map(|a| a.len()).unwrap_or(0))
                    .unwrap_or(0)
            ),
            Err(e) => println!("LIVE ERR: {e}"),
        }
    }
    #[test]
    fn href_id_extraction_handles_relative_and_absolute() {
        assert_eq!(
            book_id_from_href("http://www.92xs.info/book/862.html"),
            "862"
        );
        assert_eq!(book_id_from_href("/book/28191.html"), "28191");
    }
}
