#!/usr/bin/env python3
"""Android verification-environment classifier and policy enforcement.

Policy: docs/process/android-emulator-policy.md

Rules encoded here (they are not suggestions):
  1. PRIMARY verification environment = Android Studio Emulator (AVD).
  2. Third-party emulators (MuMu / Nox / LDPlayer / BlueStacks / MEmu) are
     auxiliary only: agent automation, extra device-matrix coverage, x86_64
     scenarios. Never the sole environment, never the final judge of whether
     the app runs on a real Android device.
  3. The user physical phone is never an allowed target.

This module answers one question for every automation script: what am I
talking to, and may I draw conclusions from it?

stdlib only, Windows oriented.
"""
from __future__ import annotations

import os
import subprocess

SDK_ROOT = (os.environ.get("ANDROID_HOME")
            or os.environ.get("ANDROID_SDK_ROOT")
            or r"E:\tools\android-sdk")
ADB = os.path.join(SDK_ROOT, "platform-tools", "adb.exe")

# The user real phone carries private iReader data; it is never a test target.
BANNED_PHYSICAL_SERIALS = {"Z81QAEZ6222KH"}

CLASS_AVD = "android-studio-avd"
CLASS_THIRD_PARTY = "thirdparty-emulator"
CLASS_PHYSICAL = "physical-device"
CLASS_UNKNOWN = "unknown"

_THIRD_PARTY_HINTS = ("mumu", "nemu", "nox", "ldplayer", "bluestacks", "memu", "yok-an10")


def run(args, timeout=60):
    cp = subprocess.run(args, capture_output=True, timeout=timeout)
    out = cp.stdout.decode("utf-8", "replace")
    err = cp.stderr.decode("utf-8", "replace")
    return cp.returncode, out, err


def adb(serial, *args, timeout=60):
    return run([ADB, "-s", serial] + list(args), timeout=timeout)


def list_devices():
    """Serials currently in state `device` (offline/unauthorized are skipped)."""
    _rc, out, _err = run([ADB, "devices"])
    serials = []
    for line in out.splitlines():
        line = line.strip()
        if not line or line.startswith("List of devices") or line.startswith("*"):
            continue
        parts = line.split()
        if len(parts) >= 2 and parts[1] == "device":
            serials.append(parts[0])
    return serials


def prop(serial, name):
    rc, out, _err = adb(serial, "shell", "getprop", name, timeout=30)
    return out.strip() if rc == 0 else ""


def avd_name(serial):
    """Only the official emulator answers `adb emu avd name`."""
    rc, out, _err = adb(serial, "emu", "avd", "name", timeout=20)
    if rc != 0:
        return ""
    for line in out.splitlines():
        s = line.strip()
        if s and s != "OK":
            return s
    return ""


def classify(serial):
    """Return a dict describing what this adb target actually is."""
    info = {
        "serial": serial,
        "class": CLASS_UNKNOWN,
        "avd_name": "",
        "model": "",
        "manufacturer": "",
        "hardware": "",
        "sdk": "",
        "qemu": "",
        "reasons": [],
    }
    if serial in BANNED_PHYSICAL_SERIALS:
        info["class"] = CLASS_PHYSICAL
        info["reasons"].append("serial is the user physical phone (banned)")
        return info

    info["avd_name"] = avd_name(serial)
    for key, pname in (("model", "ro.product.model"),
                       ("manufacturer", "ro.product.manufacturer"),
                       ("hardware", "ro.hardware"),
                       ("sdk", "ro.build.version.sdk"),
                       ("qemu", "ro.kernel.qemu")):
        info[key] = prop(serial, pname)

    blob = " ".join([info["model"], info["manufacturer"], info["hardware"]]).lower()
    if info["avd_name"]:
        info["class"] = CLASS_AVD
        info["reasons"].append("adb emu avd name -> " + info["avd_name"])
        return info

    emulator_like = (
        info["qemu"] == "1"
        or info["hardware"].lower() in ("ranchu", "goldfish", "cuttlefish")
        or any(h in blob for h in _THIRD_PARTY_HINTS)
        or (":" in serial and serial.split(":")[0] in ("127.0.0.1", "localhost"))
    )
    if emulator_like:
        info["class"] = CLASS_THIRD_PARTY
        info["reasons"].append("emulator markers present but no AVD console name")
        return info

    info["class"] = CLASS_PHYSICAL
    info["reasons"].append("no emulator markers detected")
    return info


def is_primary(env):
    return env.get("class") == CLASS_AVD


def describe(env):
    """One-line label that must accompany every reported result."""
    cls = env.get("class", CLASS_UNKNOWN)
    if cls == CLASS_AVD:
        return "Android Studio Emulator (AVD %s)" % (env.get("avd_name") or "?")
    if cls == CLASS_THIRD_PARTY:
        return "third-party emulator (%s, model %s) - auxiliary evidence only" % (
            env.get("serial", "?"), env.get("model") or "?")
    if cls == CLASS_PHYSICAL:
        return "physical device (%s) - NOT an allowed test target" % env.get("serial", "?")
    return "unknown environment (%s)" % env.get("serial", "?")


def port_listener_pid(port=5037):
    rc, out, _err = run(["netstat", "-ano", "-p", "tcp"], timeout=30)
    if rc != 0:
        return None
    for line in out.splitlines():
        parts = line.split()
        if len(parts) >= 5 and parts[0].upper() == "TCP" and parts[3].upper() == "LISTENING":
            if parts[1].endswith(":" + str(port)):
                try:
                    return int(parts[4])
                except ValueError:
                    return None
    return None


def process_path(pid):
    if pid is None:
        return ""
    cmd = "(Get-Process -Id %d -ErrorAction SilentlyContinue).Path" % pid
    rc, out, _err = run(["powershell", "-NoProfile", "-Command", cmd], timeout=30)
    return out.strip() if rc == 0 else ""


def third_party_risks(serial):
    """Risks that must be recorded and excluded before trusting the result.

    adb_server       a bundled old adb can seize port 5037 and kick the SDK
                     server, causing devices to drop mid-run.
    arm_translation  x86 hosts may run arm64-only payloads through houdini;
                     an UnsatisfiedLinkError pointing at AARCH64 is then a
                     translation-layer artifact, not an app bug.
    gms              some third-party images ship without Google Play; never
                     validate Firebase / Maps / push on them.
    consumer_runtime they are game runtimes, not development emulators.
    """
    pid = port_listener_pid(5037)
    path = process_path(pid)
    is_sdk = bool(path) and os.path.normcase(os.path.abspath(path)) == os.path.normcase(os.path.abspath(ADB))
    bridge = prop(serial, "ro.dalvik.vm.native.bridge")
    abilist = prop(serial, "ro.product.cpu.abilist")
    rc, out, _err = adb(serial, "shell", "pm", "list", "packages", "com.google.android.gms", timeout=30)
    gms = ("com.google.android.gms" in out) if rc == 0 else False
    return {
        "adb_server": {"port": 5037, "pid": pid, "path": path, "is_sdk": is_sdk},
        "arm_translation": {
            "native_bridge": bridge,
            "abilist": abilist,
            "active": bool(bridge) and bridge not in ("0", ""),
        },
        "gms": {"present": gms},
        "consumer_runtime": True,
    }


def pick_serial(prefer_avd=True, adb_serial_override=None):
    """Choose a target for automation. Never returns a banned physical serial."""
    if adb_serial_override:
        return adb_serial_override
    candidates = [s for s in list_devices() if s not in BANNED_PHYSICAL_SERIALS]
    for s in candidates:
        if classify(s)["class"] == CLASS_AVD:
            return s
    if prefer_avd:
        return None
    for s in candidates:
        if classify(s)["class"] == CLASS_THIRD_PARTY:
            return s
    return None
