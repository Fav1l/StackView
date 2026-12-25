#!/usr/bin/env python3
"""M2.4 live_tested: platform direct-connect re-verification (domestic direct, no proxy).
Writes docs/audit/2026-12-25-stack/evidence/platform-live.json (append-only evidence)."""
import json, time, urllib.request, urllib.error

RESULT = {"tested_at": "", "proxy": "disabled (trust_env=False)", "checks": []}

def get(url, ua=None, referer=None, timeout=8):
    req = urllib.request.Request(url)
    # ADR-0004 实测口径：国内直连，禁用系统/环境代理（trust_env=False 等价实现）
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
    if ua: req.add_header("user-agent", ua)
    if referer: req.add_header("referer", referer)
    t0 = time.perf_counter()
    try:
        with opener.open(req, timeout=timeout) as r:
            body = r.read()
            if body[:2] == b"\x1f\x8b":  # server force-gzip even without Accept-Encoding
                import gzip as _gzip
                body = _gzip.decompress(body)
            return {"ok": True, "status": r.status, "ms": round((time.perf_counter()-t0)*1000, 1), "bytes": len(body), "body": body}
    except Exception as e:
        return {"ok": False, "ms": round((time.perf_counter()-t0)*1000, 1), "error": str(e)}

def main():
    import datetime
    RESULT["tested_at"] = datetime.datetime.now().isoformat(timespec="seconds")
    # 1. lizi home
    r = get("http://api.manshe.top/app/api/home/data", ua="Dart/3.5 (dart:io)")
    check = {"name": "lizi.home", "url": "http://api.manshe.top/app/api/home/data", **{k: r[k] for k in ("ok", "status", "ms", "bytes") if k in r}}
    if r["ok"]:
        try:
            j = json.loads(r["body"])
            secs = j.get("data", {}).get("home_content_list", [])
            check["code"] = j.get("code")
            check["sections"] = [{"title": s.get("title"), "count": len(s.get("comic_list", []))} for s in secs]
            first = secs[0]["comic_list"][0] if secs and secs[0].get("comic_list") else {}
            check["sample_fields"] = {k: first.get(k) for k in ("id", "name", "picY", "nums", "updatedAt", "score", "hits")}
        except Exception as e:
            check["parse_error"] = str(e)
    RESULT["checks"].append(check)
    time.sleep(0.3)
    # 2. lizi rank
    r = get("http://api.manshe.top/app/api/rank/list", ua="Dart/3.5 (dart:io)")
    check = {"name": "lizi.rank", "url": "http://api.manshe.top/app/api/rank/list", **{k: r[k] for k in ("ok", "status", "ms", "bytes") if k in r}}
    if r["ok"]:
        try:
            j = json.loads(r["body"])
            ranks = j.get("data", {}).get("rank_list", [])
            check["code"] = j.get("code")
            check["sections"] = [{"name": s.get("name"), "count": len(s.get("comic_list", []))} for s in ranks]
        except Exception as e:
            check["parse_error"] = str(e)
    RESULT["checks"].append(check)
    time.sleep(0.3)
    # 3. lizi cover via domestic image host
    pic = None
    for c in RESULT["checks"]:
        if c["name"] == "lizi.home" and c.get("sample_fields"):
            pic = c["sample_fields"].get("picY")
    if pic:
        r = get("http://img.xn--49sp21ev1t.com" + pic, ua="Dart/3.5 (dart:io)")
        check = {"name": "lizi.cover", "url": "http://img.xn--49sp21ev1t.com" + pic, **{k: r[k] for k in ("ok", "status", "ms", "bytes") if k in r}}
        if r["ok"]:
            check["jpeg_magic"] = r["body"][:4].hex().upper()
        RESULT["checks"].append(check)
    time.sleep(0.3)
    # 4. jiuai rank page (HTML)
    r = get("http://www.92xs.info/allvisit-1.html", referer="http://www.92xs.info/")
    check = {"name": "jiuai.rank", "url": "http://www.92xs.info/allvisit-1.html", **{k: r[k] for k in ("ok", "status", "ms", "bytes") if k in r}}
    if r["ok"]:
        html = r["body"].decode("utf-8", "replace")
        check["has_rankpage_box"] = "rankpage_list_box" in html
        import re
        rows = re.findall(r"/book/(\d+)\.html", html)
        check["book_id_sample"] = rows[:3]
        check["book_id_count"] = len(set(rows))
    RESULT["checks"].append(check)
    time.sleep(0.3)
    # 5. jiuai cover direct-拼规则
    if RESULT["checks"][-1].get("book_id_sample"):
        bid = RESULT["checks"][-1]["book_id_sample"][0]
        prefix = bid[:-3] if len(bid) > 3 else "0"
        curl = "http://www.92xs.info/files/article/image/%s/%s/%ss.jpg" % (prefix, bid, bid)
        r = get(curl, referer="http://www.92xs.info/")
        check = {"name": "jiuai.cover", "url": curl, "rule_prefix": prefix, **{k: r[k] for k in ("ok", "status", "ms", "bytes") if k in r}}
        if r["ok"]:
            check["jpeg_magic"] = r["body"][:4].hex().upper()
        RESULT["checks"].append(check)
    out = json.dumps(RESULT, ensure_ascii=False, indent=2)
    print(out)

if __name__ == "__main__":
    main()