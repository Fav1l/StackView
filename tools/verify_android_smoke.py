#!/usr/bin/env python3
"""StackView Android runtime smoke gate (repeatable).

Verification-environment policy: docs/process/android-emulator-policy.md

  - Primary environment is the Android Studio Emulator (AVD). The script
    auto-selects an AVD when --serial is omitted, and refuses to run when no
    AVD is present unless --allow-thirdparty is passed explicitly.
  - Third-party emulators (MuMu / Nox / LDPlayer / BlueStacks / MEmu) are
    auxiliary evidence only: conclusion_scope becomes "auxiliary" and the
    result must never be quoted as a real-device or official-emulator result.
  - The user physical phone is never an allowed target.

Verifies, in order:
  0. Verification environment classified and recorded
  1. Reference reader app stopped (never disturb com.chaozh.iReaderFree)
  2. Debug APK installs
  3. Cold start reaches first frame; TotalTime recorded
  4. Shelf focused and renders (screenshot > 20 KB)
  5. A deterministic CBZ is seeded when the library is empty (debug harness)
  6. Continue-read opens the real reader and logs its restore line
  7. Predictive back: reader -> shelf -> launcher
  8. No FATAL EXCEPTION for the package
  9. Every packaged .so reports 0x4000 (16 KB) LOAD alignment

Usage:
  python tools/verify_android_smoke.py
  python tools/verify_android_smoke.py --serial emulator-5556 --out E:/tools/scratch/android-smoke
  python tools/verify_android_smoke.py --allow-thirdparty --serial 127.0.0.1:16384 --no-seed

Exit code 0 only when every required check passes.
"""

import argparse
import json
import os
import re
import struct
import subprocess
import sys
import time
import zipfile
import zlib
from pathlib import Path

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import android_env  # noqa: E402

PKG = "app.stackview.reader"
ACTIVITY = PKG + "/.MainActivity"
HOST_ACTIVITY = PKG + "/.feature.FeatureHostActivity"
LAUNCHER_HINTS = ("launcher", "nexuslauncher", "lawnchair")
ADB = android_env.ADB
REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
FIXTURE_TITLE = "stackview_smoke_fixture"


def run(args, timeout=90, binary=False):
    cp = subprocess.run(args, capture_output=True, timeout=timeout)
    if binary:
        return cp.returncode, cp.stdout
    return (cp.returncode,
            cp.stdout.decode("utf-8", "replace"),
            cp.stderr.decode("utf-8", "replace"))


def adb(serial, *args, timeout=90, binary=False):
    return run([ADB, "-s", serial] + list(args), timeout=timeout, binary=binary)


def total_time_ms(out):
    for line in out.splitlines():
        s = line.strip()
        if s.startswith("TotalTime:"):
            try:
                return int(s.split(":", 1)[1].strip())
            except ValueError:
                return -1
    return -1


def current_focus(serial):
    _rc, out, _err = adb(serial, "shell", "dumpsys", "window")
    for line in out.splitlines():
        if "mCurrentFocus" in line:
            return line.strip()
    return ""


def screen_size(serial):
    _rc, out, _err = adb(serial, "shell", "wm", "size")
    for line in out.splitlines():
        t = line.strip().lower()
        if t.startswith("physical size:"):
            try:
                w_s, h_s = t.split(":", 1)[1].strip().split("x")
                return int(w_s), int(h_s)
            except ValueError:
                return 0, 0
    return 0, 0


def screenshot(serial, path):
    _rc, png = adb(serial, "exec-out", "screencap", "-p", binary=True, timeout=60)
    with open(path, "wb") as f:
        f.write(png)
    return len(png)


def _png_chunk(tag, data):
    return (struct.pack(">I", len(data)) + tag + data
            + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF))


def write_test_png(path, w, h, seed):
    """Deterministic page: alternating bands plus a dark border."""
    raw = bytearray()
    for y in range(h):
        raw.append(0)
        border = y < 6 or y >= h - 6
        band = ((y // 120) + seed) % 2
        if border:
            raw.extend(bytes((70, 72, 76)) * w)
        else:
            base = 250 if band == 0 else 232
            raw.extend(bytes((base, base, base - 6)) * w)
    png = (b"\x89PNG\r\n\x1a\n"
           + _png_chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0))
           + _png_chunk(b"IDAT", zlib.compress(bytes(raw), 3))
           + _png_chunk(b"IEND", b""))
    Path(path).write_bytes(png)


def make_cbz_fixture(out_dir):
    pages = Path(out_dir) / "fixture_pages"
    pages.mkdir(parents=True, exist_ok=True)
    cbz = Path(out_dir) / (FIXTURE_TITLE + ".cbz")
    with zipfile.ZipFile(cbz, "w", zipfile.ZIP_DEFLATED) as z:
        for i in range(1, 5):
            p = pages / ("p%02d.png" % i)
            write_test_png(p, 480, 720, i)
            z.write(p, "p%02d.png" % i)
    return cbz


def seed_library(serial, cbz):
    """Import the fixture through the debug harness, then leave the app closed.

    The harness (FeatureHostActivity) is exported only in the debug manifest,
    which is why seeding is a debug-only capability and the report records it.

    The fixture is written into the app's INTERNAL files dir, never /sdcard:
    directories created on external storage by "adb shell" belong to
    shell/ext_data_rw and the app uid cannot even enter them (Permission
    denied), so File.isFile() would be false. /data/local/tmp is readable by
    the shell user, which pipes the bytes into "run-as <pkg>".
    """
    name = os.path.basename(str(cbz))
    tmp = "/data/local/tmp/" + name
    remote = "/data/data/%s/files/%s" % (PKG, name)
    rc, out, err = adb(serial, "push", str(cbz), tmp, timeout=120)
    pushed = rc == 0 and "pushed" in (out + err).lower()
    if pushed:
        adb(serial, "shell",
            "cat " + tmp + " | run-as " + PKG + " sh -c 'cat > " + remote + "'",
            timeout=120)
    # Cold start is required: a warm FeatureHostActivity already ran onCreate,
    # so a second "am start" only delivers onNewIntent and never imports.
    adb(serial, "shell", "am", "force-stop", PKG)
    time.sleep(1)
    adb(serial, "logcat", "-c")
    rc2, out2, _err2 = adb(serial, "shell", "am", "start", "-W", "-n", HOST_ACTIVITY,
                           "--es", "seed_comic_zip", remote,
                           "--es", "mode", "PAGED")
    started = "Status: ok" in out2
    imported = False
    for _ in range(30):
        time.sleep(1)
        _rc, log, _e = adb(serial, "logcat", "-d", "-t", "400")
        if "FeatureHost: seed import bookId=" in log:
            imported = True
            break
    adb(serial, "shell", "am", "force-stop", PKG)
    time.sleep(1)
    return {"remote": remote, "pushed": pushed, "started": started, "imported": imported}


_NODE_RE = re.compile(r'text="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"')


def dump_ui(serial):
    adb(serial, "shell", "uiautomator", "dump", "/sdcard/stackview-ui.xml", timeout=60)
    _rc, xml, _err = adb(serial, "shell", "cat", "/sdcard/stackview-ui.xml", timeout=60)
    return xml


def tap_shelf_entry(serial, screen):
    """Open the continue-read entry by semantics, not by hardcoded pixels."""
    xml = dump_ui(serial)
    for needle in (FIXTURE_TITLE, "继续读", "读至"):
        for m in _NODE_RE.finditer(xml):
            if needle in m.group(1):
                x1, y1, x2, y2 = (int(m.group(i)) for i in range(2, 6))
                x, y = (x1 + x2) // 2, (y1 + y2) // 2
                adb(serial, "shell", "input", "tap", str(x), str(y))
                return {"how": "uiautomator", "matched": m.group(1), "tap": [x, y]}
    w_px, h_px = screen
    x = w_px // 2 if w_px else 540
    y = int(h_px * 0.27) if h_px else 540
    adb(serial, "shell", "input", "tap", str(x), str(y))
    return {"how": "ratio-fallback", "matched": "", "tap": [x, y]}


def so_alignment():
    ndk = os.environ.get("ANDROID_NDK_HOME") or "E:/tools/android-sdk/ndk/30.0.16248370"
    readelf = os.path.join(ndk, "toolchains", "llvm", "prebuilt", "windows-x86_64", "bin", "llvm-readelf.exe")
    if not os.path.exists(readelf):
        return None, {}
    samples = {}
    for abi in ("arm64-v8a", "x86_64"):
        so = os.path.join(REPO, "apps", "android", "app", "src", "main", "jniLibs", abi, "libstackview_core.so")
        if not os.path.exists(so):
            continue
        _rc, info, _err = run([readelf, "-lW", so])
        aligns = []
        for line in info.splitlines():
            parts = line.split()
            if len(parts) > 2 and parts[0] == "LOAD":
                aligns.append(parts[-1])
        samples[abi] = aligns
    ok = bool(samples)
    for _abi, aligns in samples.items():
        if not aligns:
            ok = False
            continue
        for a in aligns:
            try:
                if int(a, 16) < 0x4000:
                    ok = False
            except ValueError:
                ok = False
    return ok, samples


BASE_CHECKS = (
    "environment_allowed",
    "install",
    "launch",
    "shelf_focus",
    "shelf_png",
    "reader_opened",
    "no_fatal_so_far",
    "predictive_back_registered",
    "back_to_shelf",
    "back_to_launcher",
    "no_fatal_exception",
    "so_16kb_aligned",
)


def refuse(report, message):
    report["ok"] = False
    report["error"] = message
    print(json.dumps(report, ensure_ascii=False, indent=2))
    return 2


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--serial", default=None,
                    help="adb serial; omit to auto-select an Android Studio Emulator (AVD)")
    ap.add_argument("--allow-thirdparty", action="store_true",
                    help="permit a third-party emulator as AUXILIARY evidence only")
    ap.add_argument("--no-seed", action="store_true",
                    help="do not seed; require a non-empty library already")
    ap.add_argument("--apk", default=os.path.join(
        REPO, "apps", "android", "app", "build", "outputs", "apk", "debug", "app-debug.apk"))
    ap.add_argument("--out", default="E:/tools/scratch/android-smoke")
    args = ap.parse_args()

    report = {
        "ok": False,
        "policy": "docs/process/android-emulator-policy.md",
        "environment": {},
        "environment_label": "",
        "conclusion_scope": "",
        "checks": {},
        "details": {},
    }

    serial = args.serial or android_env.pick_serial()
    if not serial:
        return refuse(report,
                      "no Android Studio Emulator (AVD) found; create one, or pass "
                      "--allow-thirdparty with --serial <serial> for auxiliary evidence")
    if serial in android_env.BANNED_PHYSICAL_SERIALS:
        return refuse(report, "refused: serial is the user physical phone")

    env = android_env.classify(serial)
    report["environment"] = env
    report["environment_label"] = android_env.describe(env)
    report["serial"] = serial

    if env["class"] == android_env.CLASS_PHYSICAL:
        return refuse(report, "refused: physical device is not an allowed test target")
    if env["class"] == android_env.CLASS_THIRD_PARTY and not args.allow_thirdparty:
        return refuse(report, "third-party emulator requires --allow-thirdparty (auxiliary only)")
    if env["class"] == android_env.CLASS_UNKNOWN and not args.allow_thirdparty:
        return refuse(report, "unknown environment; pass --allow-thirdparty to proceed")

    scope = "primary" if env["class"] == android_env.CLASS_AVD else "auxiliary"
    report["conclusion_scope"] = scope
    if scope == "auxiliary":
        report["third_party_risks"] = android_env.third_party_risks(serial)

    for path, label in ((ADB, "adb"), (args.apk, "apk")):
        if not os.path.exists(path):
            return refuse(report, label + " not found: " + path)
    os.makedirs(args.out, exist_ok=True)

    checks = report["checks"]
    details = report["details"]
    checks["environment_allowed"] = True

    if ":" in serial:
        adb(serial, "connect", serial)
    adb(serial, "shell", "am", "force-stop", "com.chaozh.iReaderFree")

    rc, out, err = adb(serial, "install", "-r", args.apk, timeout=300)
    checks["install"] = rc == 0 and "Success" in out
    details["install"] = (out or err).strip().splitlines()[-1] if (out or err).strip() else ""

    adb(serial, "shell", "am", "force-stop", PKG)
    adb(serial, "logcat", "-c")
    rc, out, _err = adb(serial, "shell", "am", "start", "-W", "-n", ACTIVITY)
    cold_ms = total_time_ms(out)
    checks["launch"] = ("Status: ok" in out) and cold_ms > 0
    details["cold_start_ms"] = cold_ms

    time.sleep(4)
    focus = current_focus(serial)
    checks["shelf_focus"] = PKG in focus
    details["focus_shelf"] = focus

    shelf_png = os.path.join(args.out, "smoke-1-shelf.png")
    shelf_bytes = screenshot(serial, shelf_png)
    checks["shelf_png"] = shelf_bytes > 20000
    details["shelf_png"] = shelf_png
    details["shelf_png_bytes"] = shelf_bytes

    screen = screen_size(serial)
    details["screen_size"] = list(screen)

    if not args.no_seed:
        cbz = make_cbz_fixture(args.out)
        seed = seed_library(serial, cbz)
        details["seed"] = seed
        checks["fixture_seeded"] = bool(seed["pushed"] and seed["started"] and seed["imported"])
        adb(serial, "shell", "am", "force-stop", PKG)
        adb(serial, "logcat", "-c")
        rc, out, _err = adb(serial, "shell", "am", "start", "-W", "-n", ACTIVITY)
        details["cold_start_after_seed_ms"] = total_time_ms(out)
        time.sleep(4)

    tap = tap_shelf_entry(serial, screen)
    details["tap"] = tap
    time.sleep(3)
    reader_png = os.path.join(args.out, "smoke-2-reader.png")
    reader_bytes = screenshot(serial, reader_png)
    checks["reader_png"] = reader_bytes > 20000
    details["reader_png"] = reader_png

    _rc, log, _err = adb(serial, "logcat", "-d", "-t", "800")
    checks["reader_opened"] = ("ComicReader: restored" in log) or ("TextReader: restored" in log)
    details["restore_log"] = [x.strip() for x in log.splitlines() if "restored" in x][:3]
    checks["no_fatal_so_far"] = "FATAL EXCEPTION" not in log
    checks["predictive_back_registered"] = ("OnBackInvokedCallback" in log) or ("CoreBackPreview" in log)

    adb(serial, "shell", "input", "keyevent", "4")
    time.sleep(2)
    focus1 = current_focus(serial)
    checks["back_to_shelf"] = (PKG in focus1) and ("MainActivity" in focus1)
    details["focus_after_back1"] = focus1

    adb(serial, "shell", "input", "keyevent", "4")
    time.sleep(2)
    focus2 = current_focus(serial)
    left_app = (PKG not in focus2) or any(h in focus2.lower() for h in LAUNCHER_HINTS)
    checks["back_to_launcher"] = left_app
    details["focus_after_back2"] = focus2

    _rc, log2, _err = adb(serial, "logcat", "-d", "-t", "900")
    crash = [x.strip() for x in log2.splitlines() if "FATAL EXCEPTION" in x]
    checks["no_fatal_exception"] = not crash
    details["crash_lines"] = crash[:5]

    ok_align, samples = so_alignment()
    checks["so_16kb_aligned"] = bool(ok_align)
    details["so_align"] = samples

    required = list(BASE_CHECKS)
    if not args.no_seed:
        required.append("fixture_seeded")
        required.append("reader_png")
    missing = [k for k in required if k not in checks]
    if missing:
        details["missing_checks"] = missing
    report["ok"] = (not missing) and all(checks.get(k) for k in required)
    with open(os.path.join(args.out, "smoke-summary.json"), "w", encoding="utf-8") as f:
        json.dump(report, f, ensure_ascii=False, indent=2)
    print(json.dumps(report, ensure_ascii=False, indent=2))
    return 0 if report["ok"] else 1


if __name__ == "__main__":
    sys.exit(main())
