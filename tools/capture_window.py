"""Developer-only window capture for the MangaStack shell.

Launches our own executable, locates its top-level window and captures it via
PrintWindow/GDI.  This is not used to interact with the app or the user's
desktop.  Output goes to docs/assets/m0-windows.png.
"""
from __future__ import annotations

import ctypes
import ctypes.wintypes as wt
import subprocess
import sys
import time
from pathlib import Path

from PIL import Image

user32 = ctypes.WinDLL("user32", use_last_error=True)
gdi32 = ctypes.WinDLL("gdi32", use_last_error=True)

# Python/ctypes starts DPI-unaware.  Without this the window rectangle and
# bitmap would be virtualised (1200x800) for a 1800x1200 physical window on a
# 150% display, making the capture look cropped.
user32.SetProcessDpiAwarenessContext.argtypes = [ctypes.c_void_p]
user32.SetProcessDpiAwarenessContext.restype = wt.BOOL
if not user32.SetProcessDpiAwarenessContext(ctypes.c_void_p(-4)):
    print("warning: could not enable per-monitor DPI awareness", file=sys.stderr)

user32.GetWindowThreadProcessId.argtypes = [wt.HWND, ctypes.POINTER(wt.DWORD)]
user32.GetWindowThreadProcessId.restype = wt.DWORD
user32.IsWindowVisible.argtypes = [wt.HWND]
user32.IsWindowVisible.restype = wt.BOOL
user32.GetWindowTextW.argtypes = [wt.HWND, wt.LPWSTR, ctypes.c_int]
user32.GetWindowTextW.restype = ctypes.c_int
user32.GetWindowRect.argtypes = [wt.HWND, ctypes.POINTER(wt.RECT)]
user32.GetWindowRect.restype = wt.BOOL
user32.GetWindowDC.argtypes = [wt.HWND]
user32.GetWindowDC.restype = wt.HDC
user32.PrintWindow.argtypes = [wt.HWND, wt.HDC, wt.UINT]
user32.PrintWindow.restype = wt.BOOL
user32.ReleaseDC.argtypes = [wt.HWND, wt.HDC]
user32.PostMessageW.argtypes = [wt.HWND, wt.UINT, wt.WPARAM, wt.LPARAM]
gdi32.CreateCompatibleDC.argtypes = [wt.HDC]
gdi32.CreateCompatibleDC.restype = wt.HDC
gdi32.CreateCompatibleBitmap.argtypes = [wt.HDC, ctypes.c_int, ctypes.c_int]
gdi32.CreateCompatibleBitmap.restype = wt.HBITMAP
gdi32.SelectObject.argtypes = [wt.HDC, wt.HGDIOBJ]
gdi32.SelectObject.restype = wt.HGDIOBJ
gdi32.BitBlt.argtypes = [wt.HDC, ctypes.c_int, ctypes.c_int, ctypes.c_int, ctypes.c_int, wt.HDC, ctypes.c_int, ctypes.c_int, wt.DWORD]
gdi32.BitBlt.restype = wt.BOOL
gdi32.GetDIBits.argtypes = [wt.HDC, wt.HBITMAP, wt.UINT, wt.UINT, wt.LPVOID, wt.LPVOID, wt.UINT]
gdi32.GetDIBits.restype = ctypes.c_int
gdi32.DeleteObject.argtypes = [wt.HGDIOBJ]
gdi32.DeleteDC.argtypes = [wt.HDC]

class BITMAPINFOHEADER(ctypes.Structure):
    _fields_ = [
        ("biSize", wt.DWORD), ("biWidth", wt.LONG), ("biHeight", wt.LONG),
        ("biPlanes", wt.WORD), ("biBitCount", wt.WORD), ("biCompression", wt.DWORD),
        ("biSizeImage", wt.DWORD), ("biXPelsPerMeter", wt.LONG),
        ("biYPelsPerMeter", wt.LONG), ("biClrUsed", wt.DWORD), ("biClrImportant", wt.DWORD),
    ]

class BITMAPINFO(ctypes.Structure):
    _fields_ = [("bmiHeader", BITMAPINFOHEADER), ("bmiColors", wt.DWORD * 3)]

def find_window(pid: int) -> int:
    found: list[int] = []
    @ctypes.WINFUNCTYPE(wt.BOOL, wt.HWND, wt.LPARAM)
    def callback(hwnd, _lparam):
        owner = wt.DWORD()
        user32.GetWindowThreadProcessId(hwnd, ctypes.byref(owner))
        if owner.value == pid and user32.IsWindowVisible(hwnd):
            buf = ctypes.create_unicode_buffer(512)
            user32.GetWindowTextW(hwnd, buf, 512)
            if "MangaStack" in buf.value:
                found.append(hwnd)
                return False
        return True
    user32.EnumWindows(callback, 0)
    return found[0] if found else 0

def capture(hwnd: int, out: Path) -> str:
    rect = wt.RECT()
    user32.GetWindowRect(hwnd, ctypes.byref(rect))
    w, h = rect.right - rect.left, rect.bottom - rect.top
    screen_dc = user32.GetWindowDC(hwnd)
    mem_dc = gdi32.CreateCompatibleDC(screen_dc)
    bitmap = gdi32.CreateCompatibleBitmap(screen_dc, w, h)
    old = gdi32.SelectObject(mem_dc, bitmap)
    try:
        mode = "PrintWindow"
        ok = user32.PrintWindow(hwnd, mem_dc, 2)
        if not ok:
            mode = "BitBlt-fallback"
            gdi32.BitBlt(mem_dc, 0, 0, w, h, screen_dc, 0, 0, 0x00CC0020)
        bmi = BITMAPINFO()
        bmi.bmiHeader.biSize = ctypes.sizeof(BITMAPINFOHEADER)
        bmi.bmiHeader.biWidth = w
        bmi.bmiHeader.biHeight = -h
        bmi.bmiHeader.biPlanes = 1
        bmi.bmiHeader.biBitCount = 32
        bmi.bmiHeader.biCompression = 0
        buf = ctypes.create_string_buffer(w * h * 4)
        rows = gdi32.GetDIBits(mem_dc, bitmap, 0, h, buf, ctypes.byref(bmi), 0)
        image = Image.frombuffer("RGBA", (w, h), buf, "raw", "BGRA", 0, 1).convert("RGB")
        out.parent.mkdir(parents=True, exist_ok=True)
        image.save(out)
        return f"{mode} rows={rows} window={w}x{h}"
    finally:
        gdi32.SelectObject(mem_dc, old)
        gdi32.DeleteObject(bitmap)
        gdi32.DeleteDC(mem_dc)
        user32.ReleaseDC(hwnd, screen_dc)

def main() -> int:
    exe = Path(sys.argv[1] if len(sys.argv) > 1 else r"E:\MangaStack\target\release\MangaStack.exe")
    out = Path(sys.argv[2] if len(sys.argv) > 2 else r"E:\MangaStack\docs\assets\m0-windows.png")
    started = time.perf_counter()
    proc = subprocess.Popen([str(exe)])
    hwnd = 0
    while time.perf_counter() - started < 10 and not hwnd:
        time.sleep(0.05)
        hwnd = find_window(proc.pid)
    if not hwnd:
        proc.kill()
        print("NO_WINDOW")
        return 2
    appeared = time.perf_counter() - started
    time.sleep(1.2)
    print(f"pid={proc.pid} hwnd={hwnd} window_appeared={appeared:.3f}s")
    print("capture:", capture(hwnd, out))
    try:
        import psutil
        info = psutil.Process(proc.pid).memory_info()
        print(f"rss={info.rss / 1048576:.1f}MiB private={info.private / 1048576:.1f}MiB")
    except Exception as exc:
        print("meminfo unavailable:", exc)
    user32.PostMessageW(hwnd, 0x0010, 0, 0)
    try:
        proc.wait(timeout=2)
    except subprocess.TimeoutExpired:
        proc.kill()
    return 0

if __name__ == "__main__":
    raise SystemExit(main())
