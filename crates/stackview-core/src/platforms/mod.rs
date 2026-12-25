//! Platform direct-connect adapters (M2.4 home discovery).
//!
//! Sits beside `sources.rs` (rule-pack parser) and never calls it: platform
//! adapters are OUR OWN Rust clients talking to platform APIs directly
//! (AGENTS §3.2 three-way separation).
//!
//! Networking rules (ADR-0004 §5):
//!   * plain HTTP endpoints, explicit no-proxy agent so domestic direct
//!     connections stay low-latency (trust_env disabled by construction),
//!   * serialized requests with a global 280ms spacing (worker threads only),
//!   * 2.5s connect / 8s total timeout with up to 4 attempts on the primary
//!     lizi gateway before falling back to the official endpoint.
use std::io::Read;
use std::sync::Mutex;
use std::time::{Duration, Instant};

pub mod cache;
pub mod jiuai;
pub mod lizi;

/// Serialized global pacing: at least 280ms between outbound platform calls.
static LAST_REQUEST: Mutex<Option<Instant>> = Mutex::new(None);

pub const USER_AGENT_LIZI: &str = "Dart/3.5 (dart:io)";
pub const CONNECT_TIMEOUT: Duration = Duration::from_millis(2500);
pub const TOTAL_TIMEOUT: Duration = Duration::from_millis(8000);
pub const MIN_SPACING_MS: u64 = 280;

/// Normalized discovery item both home tracks render from.
#[derive(Debug, Clone, serde::Serialize)]
pub struct PlatformItem {
    pub id: String,
    pub title: String,
    pub cover_url: String,
    /// Lizi: 话数. Jiuai: formatted 字数 string. Empty when platform lacks it.
    pub badge: String,
    /// Lizi: relative updated text; Jiuai: YYYY-MM-DD.
    pub updated_text: String,
    /// Platform-specific extra line (score/hits for lizi, 分类+作者 for jiuai).
    pub extra: String,
}

/// A named group of items exactly as the platform structures its home page.
#[derive(Debug, Clone, serde::Serialize)]
pub struct PlatformSection {
    pub title: String,
    pub items: Vec<PlatformItem>,
}

/// Block until the global spacing window allows the next request.
pub fn pace() {
    let mut g = LAST_REQUEST.lock().unwrap_or_else(|e| e.into_inner());
    if let Some(t) = *g {
        let elapsed = t.elapsed().as_millis() as u64;
        if elapsed < MIN_SPACING_MS {
            std::thread::sleep(Duration::from_millis(MIN_SPACING_MS - elapsed));
        }
    }
    *g = Some(Instant::now());
}

/// One HTTP GET with no-env-proxy agent and fixed timeouts. Returns body bytes.
/// 预解析 URL host 的 DNS；空结果直接 Err（拦截 ureq 0-IP panic，AVD 实测触发）。
fn precheck_dns(url: &str) -> Result<(), String> {
    use std::net::ToSocketAddrs;
    let rest = url
        .strip_prefix("http://")
        .or_else(|| url.strip_prefix("https://"))
        .ok_or_else(|| format!("非 http(s) URL: {url}"))?;
    let host_part = match rest.find('/') {
        Some(i) => &rest[..i],
        None => rest,
    };
    let host = host_part.split(':').next().unwrap_or(host_part);
    let port: u16 = host_part
        .rsplit(':')
        .next()
        .and_then(|p| p.parse().ok())
        .unwrap_or(80);
    match (host, port).to_socket_addrs() {
        Ok(iter) => {
            let n = iter.count();
            if n == 0 {
                Err(format!("DNS 解析 0 个地址：{host}"))
            } else {
                Ok(())
            }
        }
        Err(e) => Err(format!("DNS 解析失败：{host} -> {e}")),
    }
}

pub fn http_get(url: &str, ua: &str, referer: Option<&str>) -> Result<Vec<u8>, String> {
    // ureq 在 DNS 解析出 0 个 IP 时会 panic（stream.rs connect 循环）——预解析拦截：
    // 解析失败/空结果直接 Err，不让请求进入 ureq。（AVD/部分网络环境实测触发。）
    precheck_dns(url)?;
    pace();
    let agent = ureq::AgentBuilder::new()
        .timeout_connect(CONNECT_TIMEOUT)
        .timeout(TOTAL_TIMEOUT)
        .user_agent(ua)
        .build();
    let mut req = agent.get(url);
    if let Some(r) = referer {
        req = req.set("Referer", r);
    }
    let res = req.call().map_err(|e| format!("{url} -> {e}"))?;
    let mut buf = Vec::new();
    res.into_reader()
        .take(20 * 1024 * 1024)
        .read_to_end(&mut buf)
        .map_err(|e| format!("{url} read -> {e}"))?;
    Ok(buf)
}

/// GET with retries on the primary URL, then one attempt on the fallback.
pub fn http_get_with_fallback(
    primary: &str,
    fallback: &str,
    ua: &str,
) -> Result<(Vec<u8>, String), String> {
    let mut last_err = String::new();
    for _ in 0..4 {
        match http_get(primary, ua, None) {
            Ok(b) => return Ok((b, primary.to_string())),
            Err(e) => last_err = e,
        }
    }
    match http_get(fallback, ua, None) {
        Ok(b) => Ok((b, fallback.to_string())),
        Err(e) => Err(format!("{last_err}; fallback {e}")),
    }
}

/// Lizi request signature: lzsign = md5hex(SECRET ++ path ++ t), t = epoch seconds (lizi-reader 协议).
pub const LIZI_SECRET: &str = "q2sIObYXCp2uBZgCNBlY93J3z67hK0wS";

pub fn lizi_sign(path: &str, t: i64) -> String {
    use md5::{Digest, Md5};
    let mut hasher = Md5::new();
    hasher.update(format!("{LIZI_SECRET}{path}{t}").as_bytes());
    let out = hasher.finalize();
    out.iter().map(|b| format!("{b:02x}")).collect()
}

pub fn epoch_secs() -> i64 {
    std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_secs() as i64)
        .unwrap_or(0)
}

/// Strip the $jp$ / $jpcf$ prefix from a lizi pic path (正文图目录推导).
pub fn lizi_strip_prefix(p: &str) -> String {
    let s = p.trim();
    let s = s
        .strip_prefix("$jpcf$")
        .or_else(|| s.strip_prefix("$jp$"))
        .unwrap_or(s);
    s.to_string()
}

/// Lizi cover: picY joined onto the domestic image host (ADR-0004 §3.1 实测).
pub fn lizi_cover_url(pic_y: &str) -> String {
    if pic_y.is_empty() {
        return String::new();
    }
    if pic_y.starts_with("http") {
        return pic_y.to_string();
    }
    format!("http://img.xn--49sp21ev1t.com{pic_y}")
}

/// Jiuai cover rule (ADR-0004 §4.3 实测三例核对):
/// prefix = id[..len-3] when len>3 else "0";
/// files/article/image/{prefix}/{id}/{id}s.jpg
pub fn jiuai_cover_url(book_id: &str) -> String {
    let id = book_id.trim();
    if id.is_empty() || !id.chars().all(|c| c.is_ascii_digit()) {
        return String::new();
    }
    let chars: Vec<char> = id.chars().collect();
    let prefix: String = if chars.len() > 3 {
        chars[..chars.len() - 3].iter().collect()
    } else {
        "0".to_string()
    };
    format!("http://www.92xs.info/files/article/image/{prefix}/{id}/{id}s.jpg")
}

/// Human "x.x万" formatting for lizi hits counters.
pub fn format_hits_wan(hits: i64) -> String {
    let w = hits as f64 / 10000.0;
    format!("{w:.1}万")
}

/// epoch seconds -> "MM-DD HH:mm" local (UTC+8) short text for lizi updatedAt.
pub fn lizi_updated_text(epoch_secs: i64) -> String {
    // Civil-from-days algorithm (Howard Hinnant) to avoid a chrono dependency.
    let days = epoch_secs.div_euclid(86400);
    let secs = epoch_secs.rem_euclid(86400);
    let z = days + 719468;
    let era = z.div_euclid(146097);
    let doe = z.rem_euclid(146097);
    let yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365;
    let y = yoe + era * 400;
    let doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
    let mp = (5 * doy + 2) / 153;
    let d = doy - (153 * mp + 2) / 5 + 1;
    let m = if mp < 10 { mp + 3 } else { mp - 9 };
    let y = if m <= 2 { y + 1 } else { y };
    // shift to UTC+8
    let (days2, secs2) = if secs + 8 * 3600 >= 86400 {
        (days + 1, secs + 8 * 3600 - 86400)
    } else {
        (days, secs + 8 * 3600)
    };
    let _ = (days2, secs2);
    let hh = secs2 / 3600;
    let mm = (secs2 % 3600) / 60;
    format!("{:04}-{:02}-{:02} {:02}:{:02}", y, m, d, hh, mm)
}
