#!/usr/bin/env python3
"""Check every relative Markdown link in the repo resolves to a real path.

Skips: .git / target / build / node_modules / .gradle / dist, fenced code blocks,
inline code spans, absolute URLs and pure anchors. Exit 0 only when 0 broken.

Usage: python tools/check_docs_links.py [--root .]
"""

import argparse
import os
import re
import sys

# `docs/archive` keeps superseded material byte-for-byte; its historical links
# are not part of the live documentation graph.
SKIP_DIRS = {".git", "target", "build", "node_modules", ".gradle", "dist", ".idea", "archive"}
LINK_RE = re.compile(r"\]\(([^)]+)\)")
FENCE_RE = re.compile(r"^\s*(```|~~~)")


def iter_md(root):
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = [d for d in dirnames if d not in SKIP_DIRS]
        for name in filenames:
            if name.endswith(".md"):
                yield os.path.join(dirpath, name)


def strip_code(text):
    out = []
    in_fence = False
    for line in text.splitlines():
        if FENCE_RE.match(line):
            in_fence = not in_fence
            out.append("")
            continue
        out.append("" if in_fence else line)
    joined = "\n".join(out)
    return re.sub(r"`[^`\n]*`", "", joined)


def check(root):
    broken = []
    scanned = 0
    for path in iter_md(root):
        scanned += 1
        with open(path, "r", encoding="utf-8") as f:
            text = strip_code(f.read())
        for m in LINK_RE.finditer(text):
            raw = m.group(1).strip()
            if raw.startswith("<") and raw.endswith(">"):
                raw = raw[1:-1].strip()
            if not raw or raw.startswith("#"):
                continue
            if re.match(r"^[a-zA-Z][a-zA-Z0-9+.-]*:", raw):
                continue
            target = raw.split("#", 1)[0].strip()
            if not target:
                continue
            if " " in target:
                continue
            resolved = os.path.normpath(os.path.join(os.path.dirname(path), target))
            if not os.path.exists(resolved):
                rel = os.path.relpath(path, root)
                broken.append(f"{rel} -> {raw}")
    return scanned, broken


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    args = ap.parse_args()
    scanned, broken = check(args.root)
    print(f"scanned {scanned} markdown files; broken links: {len(broken)}")
    for b in broken:
        print("  BROKEN " + b)
    return 1 if broken else 0


if __name__ == "__main__":
    sys.exit(main())
