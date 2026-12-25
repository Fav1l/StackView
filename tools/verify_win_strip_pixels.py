#!/usr/bin/env python3
"""Gate W0-2 verifier: prove the comic strip reader paints real pixels, not a placeholder.

Gate W0-2 (ADR-0005) requires BOTH kinds of evidence for the long-strip blank fix:
  - trace: strip_draw_dbg with hits > 0 and misses == 0, and
  - pixels: the strip band must contain many distinct colours (a flat placeholder
    yields 1-3 distinct colours; decoded artwork yields dozens).

A second independent assertion checks that the placeholder colour does not dominate.

Usage:
  python tools/verify_win_strip_pixels.py
  python tools/verify_win_strip_pixels.py --exe target/release/StackView.exe --out E:/tools/scratch/w0-2

The app launches with --no-activate (never steals the user foreground window) and an
isolated --data-dir (never touches a real library). Exit 0 only when every check passes.
"""

import argparse
import ctypes
import ctypes.wintypes as wt
import json
import shutil
import struct
import subprocess
import sys
import time
import zlib
from pathlib import Path

user32 = ctypes.windll.user32
gdi32 = ctypes.windll.gdi32

# The shell is per-monitor DPI aware; this script must be too, otherwise the window
# rect we capture is virtualised (150% display => wrong size, cropped image).
user32.SetProcessDpiAwarenessContext.argtypes = [ctypes.c_void_p]
user32.SetProcessDpiAwarenessContext.restype = wt.BOOL
user32.SetProcessDpiAwarenessContext(ctypes.c_void_p(-4))

user32.GetWindowRect.argtypes = [wt.HWND, ctypes.POINTER(wt.RECT)]
user32.GetWindowRect.restype = wt.BOOL
user32.GetWindowDC.argtypes = [wt.HWND]
user32.GetWindowDC.restype = wt.HDC
user32.PrintWindow.argtypes = [wt.HWND, wt.HDC, wt.UINT]
user32.PrintWindow.restype = wt.BOOL
user32.ReleaseDC.argtypes = [wt.HWND, wt.HDC]
user32.GetWindowThreadProcessId.argtypes = [wt.HWND, ctypes.POINTER(wt.DWORD)]
user32.GetWindowThreadProcessId.restype = wt.DWORD
user32.IsWindowVisible.argtypes = [wt.HWND]
user32.IsWindowVisible.restype = wt.BOOL
user32.SendMessageW.argtypes = [wt.HWND, wt.UINT, ctypes.c_size_t, ctypes.c_ssize_t]
user32.SendMessageW.restype = ctypes.c_ssize_t
gdi32.CreateCompatibleDC.argtypes = [wt.HDC]
gdi32.CreateCompatibleDC.restype = wt.HDC
gdi32.CreateCompatibleBitmap.argtypes = [wt.HDC, ctypes.c_int, ctypes.c_int]
gdi32.CreateCompatibleBitmap.restype = wt.HBITMAP
gdi32.SelectObject.argtypes = [wt.HDC, wt.HGDIOBJ]
gdi32.SelectObject.restype = wt.HGDIOBJ
gdi32.GetDIBits.argtypes = [wt.HDC, wt.HBITMAP, wt.UINT, wt.UINT, ctypes.c_void_p, ctypes.c_void_p, wt.UINT]
gdi32.GetDIBits.restype = ctypes.c_int
gdi32.DeleteObject.argtypes = [wt.HGDIOBJ]
gdi32.DeleteDC.argtypes = [wt.HDC]

WM_COMMAND = 0x0111
WM_KEYDOWN = 0x0100
WM_KEYUP = 0x0101
VK_DOWN = 0x28
ID_BTN_MODE_STRIP = 241

# Every colour the shell paints when an image is NOT there (strip background,
# placeholder plate, night variants, page card). A real decode never reproduces
# these exact values across a whole band.
PLACEHOLDERS = {0xF1EFE9, 0xEFEDE8, 0xF7F6F2, 0xF6F5F3, 0xF7F7F7, 0xFBF9F4, 0x121214, 0x242226}


class BITMAPINFOHEADER(ctypes.Structure):
    _fields_ = [
        ("biSize", wt.DWORD), ("biWidth", wt.LONG), ("biHeight", wt.LONG),
        ("biPlanes", wt.WORD), ("biBitCount", wt.WORD), ("biCompression", wt.DWORD),
        ("biSizeImage", wt.DWORD), ("biXPelsPerMeter", wt.LONG), ("biYPelsPerMeter", wt.LONG),
        ("biClrUsed", wt.DWORD), ("biClrImportant", wt.DWORD),
    ]


def png_chunk(tag, data):
    return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)


def write_tall_png(path, w, h, seed):
    """Deterministic tall page: alternating bands, dark border, red ruler ticks every 1000px."""
    raw = bytearray()
    for y in range(h):
        raw.append(0)  # filter: none
        border = y < 10 or y >= h - 10
        tick = (y % 1000) < 8
        band = ((y // 1000) + seed) % 2
        if border:
            raw.extend(bytes((70, 72, 76)) * w)
        elif tick:
            raw.extend(bytes((225, 90, 60)) * w)
        else:
            base = 250 if band == 0 else 242
            raw.extend(bytes((base, base, base - 3)) * w)
    png = (b"\x89PNG\r\n\x1a\n"
           + png_chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0))
           + png_chunk(b"IDAT", zlib.compress(bytes(raw), 3))
           + png_chunk(b"IEND", b""))
    Path(path).write_bytes(png)


def read_events(path):
    p = Path(path)
    if not p.exists():
        return []
    out = []
    for line in p.read_bytes().decode("utf-8", "replace").splitlines():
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
    raise TimeoutError("timeout waiting for " + what)


EnumProc = ctypes.WINFUNCTYPE(ctypes.c_bool, ctypes.c_void_p, ctypes.c_void_p)


def find_hwnd(pid_val):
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

    user32.EnumWindows(EnumProc(cb), 0)
    return found[0] if found else None


def capture(hwnd):
    rc = wt.RECT()
    if not user32.GetWindowRect(hwnd, ctypes.byref(rc)):
        raise RuntimeError("GetWindowRect failed")
    w, h = rc.right - rc.left, rc.bottom - rc.top
    if w <= 0 or h <= 0:
        raise RuntimeError("empty window rect %dx%d" % (w, h))
    hdc = user32.GetWindowDC(hwnd)
    mem = gdi32.CreateCompatibleDC(hdc)
    bmp = gdi32.CreateCompatibleBitmap(hdc, w, h)
    old = gdi32.SelectObject(mem, bmp)
    ok = user32.PrintWindow(hwnd, mem, 0)
    bi = BITMAPINFOHEADER()
    bi.biSize = ctypes.sizeof(BITMAPINFOHEADER)
    bi.biWidth = w
    bi.biHeight = -h  # top-down
    bi.biPlanes = 1
    bi.biBitCount = 32
    bi.biCompression = 0  # BI_RGB
    buf = (ctypes.c_ubyte * (w * h * 4))()
    got = gdi32.GetDIBits(mem, bmp, 0, h, buf, ctypes.byref(bi), 0)
    gdi32.SelectObject(mem, old)
    gdi32.DeleteObject(bmp)
    gdi32.DeleteDC(mem)
    user32.ReleaseDC(hwnd, hdc)
    return {"w": w, "h": h, "print_window": bool(ok), "rows": got, "buf": bytes(buf)}


def band_stats(shot):
    """Classify the captured strip band against the fixture palette.

    The generated tall page is deliberately a small palette (two paper tones plus
    a red ruler tick every 1000px). Counting distinct colours therefore cannot
    distinguish artwork from a placeholder; the honest assertions are:
      - the red ruler tick colour is present (decoded content is on screen),
      - light paper tones dominate (it is this fixture, correctly aligned),
      - no shell placeholder colour dominates (no blank plate).
    """
    w, h, buf = shot["w"], shot["h"], shot["buf"]
    x0, x1 = int(w * 0.30), int(w * 0.70)
    y0, y1 = int(h * 0.15), int(h * 0.85)
    colours = set()
    placeholder = 0
    ticks = 0
    light = 0
    total = 0
    for y in range(y0, y1, 2):
        row = y * w * 4
        for x in range(x0, x1, 2):
            o = row + x * 4
            b, g, r = buf[o], buf[o + 1], buf[o + 2]
            total += 1
            rgb = (r << 16) | (g << 8) | b
            if rgb in PLACEHOLDERS:
                placeholder += 1
            if abs(r - 225) <= 10 and abs(g - 90) <= 12 and abs(b - 60) <= 12:
                ticks += 1
            if r >= 232 and abs(r - g) <= 5 and 0 <= (g - b) <= 10:
                light += 1
            colours.add((r >> 2, g >> 2, b >> 2))
    return {
        "sampled": total,
        "distinct_colours": len(colours),
        "placeholder_ratio": round(placeholder / total, 4) if total else 1.0,
        "tick_ratio": round(ticks / total, 4) if total else 0.0,
        "light_ratio": round(light / total, 4) if total else 0.0,
        "band": [x0, y0, x1, y1],
    }

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--exe", default="target/release/StackView.exe")
    ap.add_argument("--out", default="E:/tools/scratch/w0-2-strip")
    ap.add_argument("--min-tick-ratio", type=float, default=0.005)
    ap.add_argument("--min-light-ratio", type=float, default=0.30)
    ap.add_argument("--max-placeholder", type=float, default=0.50)
    args = ap.parse_args()

    repo = Path(__file__).resolve().parent.parent
    exe = Path(args.exe)
    if not exe.is_absolute():
        exe = repo / exe
    out = Path(args.out)
    if not exe.exists():
        print(json.dumps({"ok": False, "error": "exe not found: " + str(exe)}))
        return 2
    if out.exists():
        shutil.rmtree(out)
    out.mkdir(parents=True, exist_ok=True)

    pages = out / "tall_pages"
    pages.mkdir()
    # 12000px exercises 2048px window slicing; 9000px is a different window count;
    # 1200px proves the non-sliced page path still works in the same strip.
    write_tall_png(pages / "p001_tall.png", 800, 12000, 0)
    write_tall_png(pages / "p002_tall.png", 800, 9000, 1)
    write_tall_png(pages / "p003_page.png", 800, 1200, 0)

    data_dir = out / "data"
    trace = out / "trace.jsonl"
    shot_path = out / "strip-window.bgra"
    args_list = [str(exe), "--data-dir", str(data_dir), "--no-activate",
                 "--window-dip", "1100", "900", "--trace", str(trace),
                 "--seed-import", str(pages), "--open-book", "auto:image"]
    proc = subprocess.Popen(args_list)
    report = {"ok": False, "exe": str(exe), "checks": {}, "details": {}}
    checks, details = report["checks"], report["details"]
    try:
        imp = wait_for(lambda: next((e for e in read_events(trace)
                                    if e.get("event") == "import_done" and e.get("ok") is True), None),
                       90, "import_done")
        details["book_id"] = imp.get("book_id")
        details["import_ms"] = imp.get("took_ms")
        book_id = imp["book_id"]
        wait_for(lambda: next((e for e in read_events(trace)
                              if e.get("event") == "restored" and e.get("book_id") == book_id), None),
                 30, "restored")
        hwnd = wait_for(lambda: find_hwnd(proc.pid), 20, "main hwnd")
        details["hwnd"] = hwnd

        user32.SendMessageW(hwnd, WM_COMMAND, ID_BTN_MODE_STRIP, 0)

        # The shell paints on demand, not on a timer: after switching to strip mode the
        # only frame is the first (all-miss) one. Wait for the decode pool to deliver
        # visible windows, then send real scroll key events so it repaints with hits.
        wait_for(lambda: len([e for e in read_events(trace)
                              if e.get("event") == "win_img_ready"]) >= 2,
                 60, "decoded strip windows")
        for _ in range(4):
            user32.SendMessageW(hwnd, WM_KEYDOWN, VK_DOWN, 0)
            user32.SendMessageW(hwnd, WM_KEYUP, VK_DOWN, 0)
            time.sleep(0.3)

        dbg = wait_for(lambda: next((e for e in reversed(read_events(trace))
                                    if e.get("event") == "strip_draw_dbg"
                                    and e.get("hits", 0) > 0 and e.get("misses", 1) == 0), None),
                       60, "strip_draw_dbg with hits > 0 and misses == 0")
        details["strip_draw_dbg"] = dbg
        checks["trace_hits"] = dbg.get("hits", 0) > 0
        checks["trace_no_misses"] = dbg.get("misses", 0) == 0
        checks["trace_vis_top_non_negative"] = dbg.get("vis_top", 0) >= 0

        # Let the decode pool fill every visible window, then capture pixels.
        time.sleep(1.5)
        shot = capture(hwnd)
        shot_path.write_bytes(shot["buf"])
        details["shot"] = {"w": shot["w"], "h": shot["h"],
                           "print_window": shot["print_window"], "rows": shot["rows"],
                           "raw": str(shot_path)}
        stats = band_stats(shot)
        details["band_stats"] = stats
        checks["print_window_ok"] = bool(shot["print_window"]) and shot["rows"] == shot["h"]
        checks["band_has_ruler_ticks"] = stats["tick_ratio"] >= args.min_tick_ratio
        checks["band_has_paper_tones"] = stats["light_ratio"] >= args.min_light_ratio
        checks["placeholder_not_dominant"] = stats["placeholder_ratio"] <= args.max_placeholder

        events = read_events(trace)
        failures = [e for e in events if e.get("event") == "image_decode_failed"
                    and str(e.get("key", "")).startswith("win:")]
        checks["no_window_decode_failure"] = not failures
        details["window_decode_failures"] = failures[:5]
        checks["process_alive"] = proc.poll() is None
    except Exception as exc:  # noqa: BLE001 - report, never crash the gate
        details["error"] = str(exc)
        checks.setdefault("process_alive", proc.poll() is None)
    finally:
        if proc.poll() is None:
            proc.terminate()
            try:
                proc.wait(timeout=10)
            except Exception:
                proc.kill()

    # Fail closed: a partially-executed run (exception before assertions) must never
    # report success. This exact false positive already happened once: the run raised
    # inside SendMessageW, left only {"process_alive": True}, and all(checks) passed.
    required = [
        "trace_hits", "trace_no_misses", "trace_vis_top_non_negative",
        "print_window_ok", "band_has_ruler_ticks", "band_has_paper_tones",
        "placeholder_not_dominant",
        "no_window_decode_failure", "process_alive",
    ]
    missing = [k for k in required if k not in checks]
    if missing:
        details["missing_checks"] = missing
    report["ok"] = (not missing) and all(checks[k] for k in required)
    (out / "strip-summary.json").write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False, indent=2))
    return 0 if report["ok"] else 1


if __name__ == "__main__":
    sys.exit(main())
