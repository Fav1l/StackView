#!/usr/bin/env python3
"""
Stdlib-only ADB helper for M-milestone gate verification (never shipped in APK).
Uses screenshots, logcat and shell commands (MuMu uiautomator binary segfaults).
"""
import subprocess


class AdbUi:
    def __init__(self, serial="127.0.0.1:16384", adb=r"E:\tools\android-sdk\platform-tools\adb.exe"):
        self.serial = serial
        self.adb = adb

    def shell(self, *args, timeout=30):
        return subprocess.check_output(
            [self.adb, "-s", self.serial, "shell", *args],
            stderr=subprocess.STDOUT, timeout=timeout,
        ).decode("utf-8", errors="replace")

    def raw(self, *args, timeout=60):
        return subprocess.check_output(
            [self.adb, "-s", self.serial, *args],
            stderr=subprocess.STDOUT, timeout=timeout,
        )

    def tap(self, x, y):
        self.shell("input", "tap", str(int(x)), str(int(y)))

    def swipe(self, x1, y1, x2, y2, ms=400):
        self.shell("input", "swipe", str(x1), str(y1), str(x2), str(y2), str(ms))

    def back(self):
        self.shell("input", "keyevent", "4")

    def screenshot(self, out_path):
        open(out_path, "wb").write(self.raw("exec-out", "screencap", "-p"))
        return out_path

    def logcat(self, tag_filter=None, lines=2000):
        out = self.shell("logcat", "-d", "-t", str(lines))
        if tag_filter:
            out = "\n".join(l for l in out.splitlines() if tag_filter in l)
        return out
