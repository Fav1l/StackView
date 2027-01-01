#!/usr/bin/env python3
"""V2 design-token gates.

1. Generated Kotlin/Rust tokens must match design/tokens.json.
2. V2 surfaces (discovery, library, settings, sources, ui/kit) must not add raw
   ARGB literals outside the generated token file; cover art colors live in tokens.
"""

import pathlib
import re
import subprocess
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
V2_SURFACES = [
    ROOT / "apps/android/app/src/main/kotlin/app/stackview/reader/feature/discovery",
    ROOT / "apps/android/app/src/main/kotlin/app/stackview/reader/feature/library",
    ROOT / "apps/android/app/src/main/kotlin/app/stackview/reader/feature/settings",
    ROOT / "apps/android/app/src/main/kotlin/app/stackview/reader/feature/sources",
    ROOT / "apps/android/app/src/main/kotlin/app/stackview/reader/ui/kit",
]
RAW_COLOR = re.compile(r"Color\(0x[0-9A-Fa-f]{6,8}\)")


def main() -> int:
    subprocess.run([sys.executable, str(ROOT / "tools/gen_design_tokens.py"), "--check"], check=True)
    bad = []
    for base in V2_SURFACES:
        for path in base.rglob("*.kt"):
            text = path.read_text(encoding="utf-8")
            for m in RAW_COLOR.finditer(text):
                line = text.count("\n", 0, m.start()) + 1
                bad.append(f"{path.relative_to(ROOT)}:{line}: {m.group(0)}")
    if bad:
        print("raw color literals in V2 surfaces:")
        for b in bad:
            print("  " + b)
        return 1
    print("V2 tokens: generated files in sync; 0 raw color literals in V2 surfaces")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
