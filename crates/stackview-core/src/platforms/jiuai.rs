//! 就爱文学（92xs.info）小说平台直连适配器：10 大排行榜（ADR-0004 §4.3 实测口径）。
//!
//! HTML 榜单页按行解析（.rankpage_list 每页 30 行），行内列序固定：
//! list2=分类、list3=书名、list5=字数、list7=作者、list8=更新日期；行内首个 a@href 为书籍链接。
//! 解析用窄正则按 class 名定位，不引入 scraper 全量 HTML 树（榜单页结构稳定，见提交说明）。

use super::{PlatformItem, PlatformSection, http_get, jiuai_cover_url};

pub const BASE: &str = "http://www.92xs.info";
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
pub fn rank_page(
    section: (&'static str, &'static str),
    page: u32,
) -> Result<PlatformSection, String> {
    let path = section.1.replace("{}", &page.to_string());
    let url = format!("{BASE}{path}");
    let bytes = http_get(&url, UA, Some(BASE))?;
    let html = String::from_utf8_lossy(&bytes).into_owned();
    let sec = parse_rank_html(&html, section.0);
    if sec.items.is_empty() {
        return Err(format!("榜单解析为空：{url}"));
    }
    Ok(sec)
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
    let row_div = regex::Regex::new(r#"class="rankpage_list(?:\s|"|>)"#).unwrap();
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

#[cfg(test)]
mod tests {
    use super::*;

    const FIXTURE: &str = r#"<div class="rankpage_list_box">
    <div class="rankpage_list"><div class="rankpage_list2">[玄幻小说]</div>
    <div class="rankpage_list3"><a href="http://www.92xs.info/book/862.html" target="_blank">测试书一</a></div>
    <div class="rankpage_list5">19089580</div>
    <div class="rankpage_list7">作者甲</div>
    <div class="rankpage_list8">2026-12-24</div></div>
    <div class="rankpage_list"><div class="rankpage_list2">[都市小说]</div>
    <div class="rankpage_list3"><a href="/book/28191.html" target="_blank">测试书二</a></div>
    <div class="rankpage_list5">987654</div>
    <div class="rankpage_list7">作者乙</div>
    <div class="rankpage_list8">2026-12-20</div></div>
    </div>"#;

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
        assert_eq!(a.updated_text, "2026-12-24");
        let b = &sec.items[1];
        assert_eq!(
            b.cover_url,
            "http://www.92xs.info/files/article/image/28/28191/28191s.jpg"
        );
        assert_eq!(b.badge, "98.8万字");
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
    fn href_id_extraction_handles_relative_and_absolute() {
        assert_eq!(
            book_id_from_href("http://www.92xs.info/book/862.html"),
            "862"
        );
        assert_eq!(book_id_from_href("/book/28191.html"), "28191");
    }
}
