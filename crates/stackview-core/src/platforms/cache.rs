//! Platform payload disk cache (M2.4) + DoH fallback + route latency auto-selection.
//!
//! 纪律（ADR-0004 §4.5 / 离线诚实）：
//!   * 首页/榜单响应写 storage_root/cache/platform/（可再生缓存区），
//!   * TTL 内直接吃缓存（用户指令：24h 内不刷新，内部规则不设按钮），
//!   * 过期/强刷时拉新；拉取失败回退旧快照并标 stale=true（绝不冒充在线），
//!   * 域名解析失败回退 DoH（dns.alidns.com/resolve）取 IP + Host 直连（仅 HTTP 明文域）。
use std::path::{Path, PathBuf};
use std::sync::Mutex;
use std::time::{Duration, Instant, SystemTime, UNIX_EPOCH};

pub const HOME_TTL_MS: u64 = 24 * 60 * 60 * 1000; // 用户指令：24h 内不刷新（内部规则）
// 2026-12-25 修复：ureq default-features=false 无 TLS，https DoH 端点秒败 → doh_resolve 恒为 None，
// 回退链路从未生效。改用阿里公共 DNS 的纯 http 端点（IP 直连，连 DoH 服务器自身的解析都省掉）。
pub const DOH_ENDPOINT: &str = "http://223.5.5.5/resolve?name={domain}&type=A";
pub const DOH_TTL_MS: u64 = 10 * 60 * 1000;

fn cache_dir(storage_root: &Path) -> PathBuf {
    storage_root.join("cache").join("platform")
}

fn key_to_filename(key: &str) -> String {
    // key 可能含 : / 等字符，哈希成稳定文件名。
    use std::collections::hash_map::DefaultHasher;
    use std::hash::{Hash, Hasher};
    let mut h = DefaultHasher::new();
    key.hash(&mut h);
    format!("plat-{:016x}.json", h.finish())
}

pub struct CachedPayload {
    pub body: Vec<u8>,
    pub fetched_at_ms: u64,
    pub stale: bool,
}

fn now_ms() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as u64)
        .unwrap_or(0)
}

/// 读缓存（不判 TTL，调用方决定）；无文件返回 None。
pub fn read_cache(storage_root: &Path, key: &str) -> Option<CachedPayload> {
    let path = cache_dir(storage_root).join(key_to_filename(key));
    let raw = std::fs::read(&path).ok()?;
    // 文件格式：JSON {"fetched_at_ms":..,"body_b64":".."}
    let v: serde_json::Value = serde_json::from_slice(&raw).ok()?;
    let fetched = v
        .get("fetched_at_ms")
        .and_then(serde_json::Value::as_u64)
        .unwrap_or(0);
    let body_b64 = v.get("body_b64").and_then(serde_json::Value::as_str)?;
    use base64::Engine as _;
    let body = base64::engine::general_purpose::STANDARD
        .decode(body_b64)
        .ok()?;
    Some(CachedPayload {
        body,
        fetched_at_ms: fetched,
        stale: false,
    })
}

pub fn write_cache(storage_root: &Path, key: &str, body: &[u8]) -> Result<(), String> {
    let dir = cache_dir(storage_root);
    std::fs::create_dir_all(&dir).map_err(|e| e.to_string())?;
    use base64::Engine as _;
    let b64 = base64::engine::general_purpose::STANDARD.encode(body);
    let v = serde_json::json!({ "fetched_at_ms": now_ms(), "body_b64": b64 });
    let tmp = dir.join(".tmp-write");
    std::fs::write(&tmp, serde_json::to_vec(&v).map_err(|e| e.to_string())?)
        .map_err(|e| e.to_string())?;
    std::fs::rename(&tmp, dir.join(key_to_filename(key))).map_err(|e| e.to_string())?;
    Ok(())
}

/// 判断缓存是否过期（TTL 内返回 false）。age = now - fetched_at_ms。
pub fn cache_is_fresh(fetched_at_ms: u64, ttl_ms: u64) -> bool {
    now_ms().saturating_sub(fetched_at_ms) < ttl_ms
}

// ---------------- DoH 解析回退（学漫匣：加密 DNS 固定可用） ----------------

static DOH_CACHE: Mutex<Vec<(String, String, Instant)>> = Mutex::new(Vec::new()); // (domain, ip, expire)

/// DoH 解析域名 -> 首个 A 记录 IP。失败返回 None。结果内存缓存 10 分钟。
pub fn doh_resolve(domain: &str) -> Option<String> {
    {
        let g = DOH_CACHE.lock().unwrap_or_else(|e| e.into_inner());
        for (d, ip, exp) in g.iter() {
            if d == domain && *exp > Instant::now() {
                return Some(ip.clone());
            }
        }
    }
    let url = DOH_ENDPOINT.replace("{domain}", domain);
    let agent = ureq::AgentBuilder::new()
        .timeout_connect(Duration::from_millis(2500))
        .timeout(Duration::from_millis(4000))
        .build();
    let res = agent.get(&url).call().ok()?;
    let mut body = Vec::new();
    use std::io::Read;
    res.into_reader()
        .take(1 << 20)
        .read_to_end(&mut body)
        .ok()?;
    let v: serde_json::Value = serde_json::from_slice(&body).ok()?;
    let answers = v.get("Answer")?.as_array()?.clone();
    for a in &answers {
        let data = a
            .get("data")
            .and_then(serde_json::Value::as_str)
            .unwrap_or_default();
        // A 记录即 IPv4
        if data.split('.').count() == 4 && data.split('.').all(|p| p.parse::<u8>().is_ok()) {
            let exp = Instant::now() + Duration::from_millis(DOH_TTL_MS);
            DOH_CACHE.lock().unwrap_or_else(|e| e.into_inner()).push((
                domain.to_string(),
                data.to_string(),
                exp,
            ));
            return Some(data.to_string());
        }
    }
    None
}

/// HTTP GET：先常规连接；连接失败且是 http 明文域时，DoH 取 IP 后以 IP 直连 + Host 头重试一次。
pub fn http_get_doh(url: &str, ua: &str, referer: Option<&str>) -> Result<Vec<u8>, String> {
    match crate::platforms::http_get(url, ua, referer) {
        Ok(b) => Ok(b),
        Err(primary_err) => {
            // 仅 http 明文可做 IP 直连 + Host 头；https 会破坏证书校验。
            let rest = url
                .strip_prefix("http://")
                .ok_or_else(|| primary_err.clone())?;
            let (host_part, path_part) = match rest.find('/') {
                Some(i) => (&rest[..i], &rest[i..]),
                None => (rest, "/"),
            };
            let domain = host_part.split(':').next().unwrap_or(host_part);
            let ip = doh_resolve(domain).ok_or_else(|| primary_err.clone())?;
            let ip_url = format!("http://{ip}{path_part}");
            let agent = ureq::AgentBuilder::new()
                .timeout_connect(Duration::from_millis(2500))
                .timeout(Duration::from_millis(8000))
                .user_agent(ua)
                .build();
            let mut req = agent.get(&ip_url).set("Host", host_part);
            if let Some(r) = referer {
                req = req.set("Referer", r);
            }
            let res = req.call().map_err(|e| format!("{primary_err}; doh {e}"))?;
            let mut buf = Vec::new();
            let reader = res.into_reader();
            use std::io::Read as _;
            reader
                .take(20 * 1024 * 1024)
                .read_to_end(&mut buf)
                .map_err(|e| format!("doh read: {e}"))?;
            Ok(buf)
        }
    }
}

// ---------------- 线路延迟自筛（学包子线路设置） ----------------

static ROUTE_STATE: Mutex<Vec<(String, u64, Instant)>> = Mutex::new(Vec::new()); // (base, ms, expire 10min)

/// 从候选 base 中选延迟最低者（内存缓存 10 分钟探测结果）。probe_path 用于 Range 探测。
pub fn select_route(routes: &[&str], probe_path: &str, ua: &str) -> String {
    {
        let g = ROUTE_STATE.lock().unwrap_or_else(|e| e.into_inner());
        let now = Instant::now();
        let mut best: Option<(String, u64)> = None;
        for (b, ms, exp) in g.iter() {
            if routes.contains(&b.as_str())
                && *exp > now
                && best.as_ref().is_some_and(|(_, m)| *ms < *m)
            {
                best = Some((b.clone(), *ms));
            }
        }
        if let Some((b, _)) = best {
            return b;
        }
    }
    let mut results: Vec<(String, u64)> = Vec::new();
    for b in routes {
        let t0 = Instant::now();
        let ok = crate::platforms::http_get(&format!("{b}{probe_path}"), ua, None).is_ok();
        let ms = t0.elapsed().as_millis() as u64;
        if ok {
            results.push((b.to_string(), ms));
        }
    }
    results.sort_by_key(|(_, ms)| *ms);
    {
        let mut g = ROUTE_STATE.lock().unwrap_or_else(|e| e.into_inner());
        let exp = Instant::now() + Duration::from_millis(10 * 60 * 1000);
        for (b, ms) in &results {
            g.retain(|(eb, _, _)| eb != b);
            g.push((b.clone(), *ms, exp));
        }
    }
    results
        .first()
        .map(|(b, _)| b.clone())
        .unwrap_or_else(|| routes.first().map(|s| s.to_string()).unwrap_or_default())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn cache_is_fresh_respects_ttl() {
        let now = now_ms();
        assert!(cache_is_fresh(now, HOME_TTL_MS));
        assert!(cache_is_fresh(now - HOME_TTL_MS + 1000, HOME_TTL_MS));
        assert!(!cache_is_fresh(now - HOME_TTL_MS - 1, HOME_TTL_MS));
    }

    #[test]
    fn cache_round_trip_and_stale_flag() {
        let tmp = std::env::temp_dir().join(format!("plat-cache-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&tmp);
        let body = b"hello-payload".to_vec();
        write_cache(&tmp, "test-key", &body).unwrap();
        let c = read_cache(&tmp, "test-key").unwrap();
        assert_eq!(c.body, body);
        assert!(!c.stale);
        assert!(cache_is_fresh(c.fetched_at_ms, HOME_TTL_MS));
        let _ = std::fs::remove_dir_all(&tmp);
    }
}

#[cfg(test)]
mod m24_hash_probe {
    #[test]
    fn print_chapter_cache_filename() {
        let f = super::key_to_filename("jiuai:chapter:/html/96458/35407857.html");
        eprintln!("KEYFILE={f}");
        let g = super::key_to_filename("jiuai:chapter:/html/96458/35407858.html");
        eprintln!("KEYFILE2={g}");
        let h = super::key_to_filename("jiuai:toc:96458");
        eprintln!("KEYFILE3={h}");
    }
}
