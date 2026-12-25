#!/usr/bin/env python3
"""M2.2 Windows reader progress hard-kill restore verifier (stdlib only).
Launches the Release StackView binary with --no-activate and an isolated --data-dir,
sends real Win32 messages (WM_KEYDOWN / WM_COMMAND) without moving mouse or changing
system foreground, verifies SQLite commits via trace + direct DB read, kills the process
forcibly (TerminateProcess via Popen.kill), relaunches it and asserts restored position.
"""
import ctypes
import json
import shutil
import sqlite3
import struct
import subprocess
import sys
import time
import zlib
from pathlib import Path

user32 = ctypes.windll.user32
WM_KEYDOWN = 0x0100
WM_COMMAND = 0x0111
VK_RIGHT = 0x27
VK_DOWN = 0x28
ID_BTN_MODE_STRIP = 241


def png_chunk(tag, data):
    return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)


def write_png(path, w, h, idx):
    raw = bytearray()
    for y in range(h):
        raw.append(0)
        v = 235 if ((y // 70) + idx) % 2 == 0 else 200
        raw.extend(bytes([v, v - 2, v - 6]) * w)
    png = (b"\x89PNG\r\n\x1a\n"
           + png_chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0))
           + png_chunk(b"IDAT", zlib.compress(bytes(raw), 3))
           + png_chunk(b"IEND", b""))
    Path(path).write_bytes(png)


def read_events(trace_path):
    p = Path(trace_path)
    if not p.exists():
        return []
    out = []
    raw = p.read_bytes().decode("utf-8", errors="replace")
    for line in raw.splitlines():
        line = line.strip()
        if not line:
            continue
        try:
            out.append(json.loads(line))
        except Exception:
            pass
    return out


def wait_for(fn, timeout_s, what):
    t0 = time.time()
    while time.time() - t0 < timeout_s:
        r = fn()
        if r:
            return r
        time.sleep(0.2)
    raise TimeoutError("Timeout waiting for " + what)


def find_db(root):
    candidates = list(Path(root).rglob("library.db"))
    if not candidates:
        raise FileNotFoundError("library.db not found under " + str(root))
    return str(candidates[0])


def db_progress(root, book_id):
    db = find_db(root)
    conn = sqlite3.connect(db)
    try:
        row = conn.execute("SELECT chapter_index, locator_json FROM reading_progress WHERE book_id=?", (book_id,)).fetchone()
        return {"chapter_index": row[0], "locator_json": json.loads(row[1])} if row else None
    finally:
        conn.close()


EnumProc = ctypes.WINFUNCTYPE(ctypes.c_bool, ctypes.c_void_p, ctypes.c_void_p)


def find_main_hwnd_of_pid(pid_val):
    found = []
    pid = ctypes.c_ulong()
    def cb(h, l):
        user32.GetWindowThreadProcessId(h, ctypes.byref(pid))
        if pid.value == pid_val and user32.IsWindowVisible(h):
            cls = ctypes.create_unicode_buffer(64)
            user32.GetClassNameW(h, cls, 64)
            if "StackView" in cls.value:
                found.append(h)
                return False
        return True
    cb_ref = EnumProc(cb)
    user32.EnumWindows(cb_ref, 0)
    return found[0] if found else None


def run_case(exe, base_dir, mode):
    work = Path(base_dir) / mode
    if work.exists():
        shutil.rmtree(work)
    work.mkdir(parents=True)
    data_dir = work / "data"
    if mode == "text":
        seed = work / "novel.txt"
        lines = []
        for c in range(1, 5):
            lines.append(f"第{c}章 风起栈桥")
            for p in range(45):
                lines.append(f"  这是第 {c} 章第 {p} 段测试正文，用来验证字偏移 char_offset 精确恢复与跨页翻页持久化。")
        seed.write_text("\n".join(lines), encoding="utf-8")
        open_arg = "auto:text"
    else:
        pages_dir = work / "strip_pages"
        pages_dir.mkdir()
        for i in range(1, 31):
            write_png(pages_dir / f"p{i:03d}.png", 400, 900, i)
        seed = pages_dir
        open_arg = "auto:image"

    t1 = work / "trace-pre.jsonl"
    args1 = [exe, "--data-dir", str(data_dir), "--no-activate", "--window-dip", "1100", "820",
             "--trace", str(t1), "--seed-import", str(seed), "--open-book", open_arg]
    p1 = subprocess.Popen(args1)
    summary = {"mode": mode, "data_dir": str(data_dir)}
    try:
        imp = wait_for(lambda: next((e for e in read_events(t1) if e.get("event") == "import_done" and e.get("ok") is True), None), 60, "import_done")
        book_id = imp["book_id"]
        summary["book_id"] = book_id
        summary["import_ms"] = imp.get("took_ms")
        init_rest = wait_for(lambda: next((e for e in read_events(t1) if e.get("event") == "restored" and e.get("book_id") == book_id), None), 30, "initial restored")
        summary["initial_restored"] = init_rest

        hwnd = wait_for(lambda: find_main_hwnd_of_pid(p1.pid), 15, "main hwnd")
        summary["main_hwnd"] = hwnd

        if mode == "text":
            for _ in range(4):
                user32.SendMessageW(ctypes.c_void_p(hwnd), WM_KEYDOWN, ctypes.c_void_p(VK_RIGHT), ctypes.c_void_p(0x014D0001))
                time.sleep(0.22)
        elif mode == "comic_paged":
            for _ in range(5):
                user32.SendMessageW(ctypes.c_void_p(hwnd), WM_KEYDOWN, ctypes.c_void_p(VK_RIGHT), ctypes.c_void_p(0x014D0001))
                time.sleep(0.25)
        else:
            user32.SendMessageW(ctypes.c_void_p(hwnd), WM_COMMAND, ctypes.c_void_p(ID_BTN_MODE_STRIP), ctypes.c_void_p(0))
            time.sleep(0.6)
            for _ in range(3):
                user32.SendMessageW(ctypes.c_void_p(hwnd), WM_KEYDOWN, ctypes.c_void_p(VK_DOWN), ctypes.c_void_p(0x01500001))
                time.sleep(0.5)

        def moved_commit():
            evs = [e for e in read_events(t1) if e.get("event") == "progress_committed" and e.get("ok") and e.get("book_id") == book_id]
            if not evs:
                return None
            last = evs[-1]
            loc = last["locator"]
            ch = last["chapter"]
            if mode == "text":
                off = loc.get("char_offset", 0)
                if (ch, off) > (init_rest["chapter"], init_rest["offset"]):
                    return last
            elif mode == "comic_paged":
                if loc.get("page_index", 0) > 0:
                    return last
            else:
                if loc.get("page_ratio", 0) > 0.01 or loc.get("page_index", 0) > 0:
                    return last
            return None

        commit = wait_for(moved_commit, 25, "moved progress_committed")
        time.sleep(0.6)
        db_row = db_progress(data_dir, book_id)
        summary["db_row_before_kill"] = db_row

        p1.kill()
        p1.wait(timeout=10)
        time.sleep(0.5)

        # Sample the foreground right around the relaunch: what --no-activate must
        # guarantee is that OUR window never takes focus; a 30s+ whole-case window
        # false-alarms on unrelated desktop focus drift (AVD windows, toasts).
        fg_before = user32.GetForegroundWindow()
        t2 = work / "trace-post.jsonl"
        p2 = subprocess.Popen([exe, "--data-dir", str(data_dir), "--no-activate", "--window-dip", "1100", "820",
                               "--trace", str(t2), "--open-book", book_id])
        try:
            wait_for(lambda: [e for e in read_events(t2) if e.get("event") == "restored" and e.get("book_id") == book_id], 30, "post restored")
            time.sleep(1.2)
            evs2 = read_events(t2)
            rest = [e for e in evs2 if e.get("event") == "restored" and e.get("book_id") == book_id][-1]
            fg_after = user32.GetForegroundWindow()

            c_ch = commit["chapter"]
            c_loc = commit["locator"]
            r_ch = rest["chapter"]
            if mode == "text":
                c_off = c_loc["char_offset"]
                r_off = rest["offset"]
                loc_match = (c_off == r_off)
                ratio_match = True
                mode_match = True
            else:
                c_off = c_loc["page_index"]
                r_off = rest["offset"]
                loc_match = (c_off == r_off)
                ratio_match = abs(float(c_loc.get("page_ratio", 0.0)) - float(rest.get("ratio", 0.0))) < 0.01
                mode_match = (rest.get("mode") == "strip") if mode == "comic_strip" else True

            summary.update({
                "killed_with": "Popen.kill (TerminateProcess, no WM_CLOSE)",
                "pre_kill_last_commit": {"chapter": c_ch, "locator": c_loc},
                "post_kill_restored": rest,
                "db_matches_commit": (db_row["chapter_index"] == c_ch and
                                      ((db_row["locator_json"].get("char_offset") == c_loc.get("char_offset")) if mode == "text"
                                       else (db_row["locator_json"].get("page_index") == c_loc.get("page_index")
                                             and abs(db_row["locator_json"].get("page_ratio", 0) - c_loc.get("page_ratio", 0)) < 0.001))),
                "match_chapter": c_ch == r_ch,
                "match_offset": loc_match,
                "match_ratio": ratio_match,
                "match_mode": mode_match,
                "user_foreground_untouched": fg_before == fg_after,
            })
            summary["ok"] = (summary["db_matches_commit"] and summary["match_chapter"] and loc_match and ratio_match and mode_match and summary["user_foreground_untouched"])
        finally:
            p2.kill()
            p2.wait(timeout=10)
    finally:
        if p1.poll() is None:
            p1.kill()
    out_file = work / f"restore-{mode}.json"
    out_file.write_text(json.dumps(summary, ensure_ascii=False, indent=2), encoding="utf-8")
    return summary


if __name__ == "__main__":
    exe = sys.argv[1]
    base = sys.argv[2]
    results = []
    for m in ("text", "comic_paged", "comic_strip"):
        r = run_case(exe, base, m)
        results.append(r)
        print(json.dumps({"mode": m, "ok": r["ok"], "pre": r.get("pre_kill_last_commit"), "post_ch": r.get("post_kill_restored", {}).get("chapter"), "post_off": r.get("post_kill_restored", {}).get("offset"), "post_ratio": r.get("post_kill_restored", {}).get("ratio"), "post_mode": r.get("post_kill_restored", {}).get("mode"), "fg_ok": r.get("user_foreground_untouched")}, ensure_ascii=False), flush=True)
    Path(base).mkdir(parents=True, exist_ok=True)
    Path(base, "restore-summary.json").write_text(json.dumps({"ok": all(r["ok"] for r in results), "results": results}, ensure_ascii=False, indent=2), encoding="utf-8")
    sys.exit(0 if all(r["ok"] for r in results) else 1)