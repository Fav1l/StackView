#!/usr/bin/env python3
"""StackView Android runtime smoke gate (repeatable; MuMu emulator only).

Verifies, in order:
  0. Reference reader app stopped (never disturb com.chaozh.iReaderFree)
  1. Debug APK installs on the emulator
  2. Cold start reaches first frame; TotalTime recorded as baseline
  3. Shelf is focused and renders (screenshot > 20 KB)
  4. Continue-read opens a reader and the reader logs its restore line
  5. Predictive back: reader -> shelf (1st back), shelf -> launcher (2nd back)
  6. No FATAL EXCEPTION for the package
  7. Every packaged .so reports 0x4000 (16 KB) LOAD alignment

Usage:
  python tools/verify_android_smoke.py
  python tools/verify_android_smoke.py --serial emulator-5554 --out E:/tools/scratch/android-smoke

Exit code 0 only when every check passes. The user physical phone is never an
allowed serial.
"""

import argparse
import json
import os
import subprocess
import sys
import time

DEFAULT_SERIAL = "127.0.0.1:16384"
ALLOWED_SERIALS = {"127.0.0.1:16384", "emulator-5554"}
PKG = "app.stackview.reader"
ACTIVITY = PKG + "/.MainActivity"
LAUNCHER_HINTS = ("lawnchair", "launcher", "nexuslauncher")
SDK_ROOT = os.environ.get("ANDROID_HOME") or "E:/tools/android-sdk"
ADB = os.path.join(SDK_ROOT, "platform-tools", "adb.exe")
REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def run(args, timeout=90, binary=False):
    cp = subprocess.run(args, capture_output=True, timeout=timeout)
    if binary:
        return cp.returncode, cp.stdout
    return cp.returncode, cp.stdout.decode("utf-8", "replace"), cp.stderr.decode("utf-8", "replace")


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


def screenshot(serial, path):
    _rc, png = adb(serial, "exec-out", "screencap", "-p", binary=True, timeout=60)
    with open(path, "wb") as f:
        f.write(png)
    return len(png)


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
    for abi, aligns in samples.items():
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


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--serial", default=DEFAULT_SERIAL)
    ap.add_argument("--apk", default=os.path.join(REPO, "apps", "android", "app", "build", "outputs", "apk", "debug", "app-debug.apk"))
    ap.add_argument("--out", default="E:/tools/scratch/android-smoke")
    args = ap.parse_args()

    if args.serial not in ALLOWED_SERIALS:
        print(json.dumps({"ok": False, "error": "refused serial " + args.serial}))
        return 2
    for path, label in ((ADB, "adb"), (args.apk, "apk")):
        if not os.path.exists(path):
            print(json.dumps({"ok": False, "error": label + " not found: " + path}))
            return 2
    os.makedirs(args.out, exist_ok=True)

    report = {"ok": False, "serial": args.serial, "checks": {}, "details": {}}
    checks = report["checks"]
    details = report["details"]

    adb(args.serial, "connect", args.serial)
    adb(args.serial, "shell", "am", "force-stop", "com.chaozh.iReaderFree")

    rc, out, err = adb(args.serial, "install", "-r", args.apk, timeout=240)
    checks["install"] = rc == 0 and "Success" in out
    details["install"] = (out or err).strip().splitlines()[-1] if (out or err).strip() else ""

    adb(args.serial, "shell", "am", "force-stop", PKG)
    adb(args.serial, "logcat", "-c")
    rc, out, err = adb(args.serial, "shell", "am", "start", "-W", "-n", ACTIVITY)
    cold_ms = total_time_ms(out)
    checks["launch"] = ("Status: ok" in out) and cold_ms > 0
    details["cold_start_ms"] = cold_ms

    time.sleep(4)
    focus = current_focus(args.serial)
    checks["shelf_focus"] = PKG in focus
    details["focus_shelf"] = focus

    shelf_png = os.path.join(args.out, "smoke-1-shelf.png")
    shelf_bytes = screenshot(args.serial, shelf_png)
    checks["shelf_png"] = shelf_bytes > 20000
    details["shelf_png"] = shelf_png
    details["shelf_png_bytes"] = shelf_bytes

    adb(args.serial, "shell", "input", "tap", "540", "540")
    time.sleep(3)
    reader_png = os.path.join(args.out, "smoke-2-reader.png")
    reader_bytes = screenshot(args.serial, reader_png)
    checks["reader_png"] = reader_bytes > 20000
    details["reader_png"] = reader_png

    _rc, log, _err = adb(args.serial, "logcat", "-d", "-t", "600")
    checks["reader_opened"] = ("ComicReader: restored" in log) or ("TextReader: restored" in log)
    details["restore_log"] = [x.strip() for x in log.splitlines() if "restored" in x][:3]
    checks["no_fatal_so_far"] = "FATAL EXCEPTION" not in log
    checks["predictive_back_registered"] = ("OnBackInvokedCallback" in log) or ("CoreBackPreview" in log)

    adb(args.serial, "shell", "input", "keyevent", "4")
    time.sleep(2)
    focus1 = current_focus(args.serial)
    checks["back_to_shelf"] = (PKG in focus1) and ("MainActivity" in focus1)
    details["focus_after_back1"] = focus1

    adb(args.serial, "shell", "input", "keyevent", "4")
    time.sleep(2)
    focus2 = current_focus(args.serial)
    left_app = (PKG not in focus2) or any(h in focus2.lower() for h in LAUNCHER_HINTS)
    checks["back_to_launcher"] = left_app
    details["focus_after_back2"] = focus2

    _rc, log2, _err = adb(args.serial, "logcat", "-d", "-t", "900")
    crash = [x.strip() for x in log2.splitlines() if "FATAL EXCEPTION" in x]
    checks["no_fatal_exception"] = not crash
    details["crash_lines"] = crash[:5]

    ok_align, samples = so_alignment()
    checks["so_16kb_aligned"] = bool(ok_align)
    details["so_align"] = samples

    report["ok"] = all(checks.values())
    with open(os.path.join(args.out, "smoke-summary.json"), "w", encoding="utf-8") as f:
        json.dump(report, f, ensure_ascii=False, indent=2)
    print(json.dumps(report, ensure_ascii=False, indent=2))
    return 0 if report["ok"] else 1


if __name__ == "__main__":
    sys.exit(main())