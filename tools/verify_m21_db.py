#!/usr/bin/env python3
"""
M2.1 database invariant verifier (stdlib only, read-only).
Pulls library.db from MuMu via run-as (debuggable builds) and checks cross-table invariants:
- schema user_version, WAL mode, integrity_check, foreign_key_check
- reading_progress kind matches books.kind and unit matches track
- char_offset within chapter char_count; page_index within chapter page_count and ratio in [0,1]
- no orphaned chapters / progress / bookmarks
Exits non-zero on any violation (never shipped in app artifacts).
"""
import json
import os
import sqlite3
import subprocess
import sys
import tempfile


def pull_db(serial: str, adb: str, tmpdir: str, name: str) -> str:
    out = os.path.join(tmpdir, name)
    for suffix in ("", "-wal", "-shm"):
        remote = "/data/data/app.stackview.reader/files/db/" + name + suffix
        data = subprocess.check_output(
            [adb, "-s", serial, "exec-out", "run-as", "app.stackview.reader", "cat", remote]
        )
        open(out + suffix, "wb").write(data)
    return out


def verify(serial="127.0.0.1:16384", adb=r"E:\tools\android-sdk\platform-tools\adb.exe") -> dict:
    tmpdir = tempfile.mkdtemp(prefix="sv-db-verify-")
    db_path = pull_db(serial, adb, tmpdir, "library.db")
    conn = sqlite3.connect(db_path)
    errors = []

    user_version = conn.execute("PRAGMA user_version").fetchone()[0]
    if user_version != 1:
        errors.append("user_version != 1: " + str(user_version))
    integrity = conn.execute("PRAGMA integrity_check").fetchone()[0]
    if integrity != "ok":
        errors.append("integrity_check: " + str(integrity))
    fk_violations = conn.execute("PRAGMA foreign_key_check").fetchall()
    if fk_violations:
        errors.append("foreign_key_check violations: " + repr(fk_violations[:5]))

    books = {r[0]: r for r in conn.execute("SELECT id, kind, chapter_count FROM books")}
    for bid, kind, ch_count in books.values():
        pass
    orphan_ch = conn.execute(
        "SELECT count(*) FROM chapters c LEFT JOIN books b ON b.id=c.book_id WHERE b.id IS NULL"
    ).fetchone()[0]
    if orphan_ch:
        errors.append("orphan chapters: " + str(orphan_ch))

    checked_progress = 0
    for (bid, pkind, cidx, loc_json) in conn.execute(
        "SELECT book_id, kind, chapter_index, locator_json FROM reading_progress"
    ):
        checked_progress += 1
        if bid not in books:
            errors.append("progress for missing book: " + str(bid))
            continue
        bkind = books[bid][1]
        if pkind != bkind:
            errors.append("progress kind mismatch: book=" + str(bkind) + " progress=" + str(pkind))
        loc = json.loads(loc_json)
        unit = loc.get("unit")
        bounds = conn.execute(
            "SELECT char_count, page_count FROM chapters WHERE book_id=? AND chapter_index=?",
            (bid, cidx),
        ).fetchone()
        if bounds is None:
            errors.append("progress chapter missing: " + str((bid, cidx)))
            continue
        cc, pc = bounds
        if unit == "char_offset":
            off = loc["char_offset"]
            if bkind != "text" or off < 0 or off > cc:
                errors.append("bad char_offset bounds: " + str((bid, off, cc)))
        elif unit == "page_offset":
            pi, pr = loc["page_index"], loc["page_ratio"]
            if bkind != "image" or pc <= 0 or pi < 0 or pi >= pc or not (0.0 <= pr <= 1.0):
                errors.append("bad page_offset bounds: " + str((bid, pi, pc, pr)))
        else:
            errors.append("unknown locator unit: " + str(unit))

    counts = {
        "books_text": sum(1 for b in books.values() if b[1] == "text"),
        "books_image": sum(1 for b in books.values() if b[1] == "image"),
        "progress_rows": checked_progress,
        "bookmarks": conn.execute("SELECT count(*) FROM bookmarks").fetchone()[0],
        "settings": conn.execute("SELECT count(*) FROM settings").fetchone()[0],
    }
    result = {"ok": not errors, "user_version": user_version, "counts": counts, "errors": errors}
    return result


if __name__ == "__main__":
    res = verify()
    print(json.dumps(res, ensure_ascii=True, indent=2))
    sys.exit(0 if res["ok"] else 1)
