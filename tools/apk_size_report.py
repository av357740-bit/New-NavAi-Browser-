#!/usr/bin/env python3
"""Reports APK size breakdown by category and largest entries, with an optional MB budget gate."""

from __future__ import annotations

import argparse
import os
import sys
import zipfile
from collections import defaultdict


def categorize(entry_name: str) -> str:
    if entry_name.startswith("lib/"):
        return "lib/*.so"
    if entry_name.startswith("assets/"):
        return "assets/"
    if entry_name.endswith(".dex"):
        return "classes*.dex"
    if entry_name.startswith("res/") or entry_name == "resources.arsc":
        return "res + arsc"
    return "other"


def analyze_apk(apk_path: str, top_n: int) -> tuple[float, dict[str, tuple[int, int]], list[tuple[int, int, str]]]:
    file_mb = os.path.getsize(apk_path) / (1024 * 1024)
    totals: dict[str, list[int]] = defaultdict(lambda: [0, 0])
    entries: list[tuple[int, int, str]] = []
    with zipfile.ZipFile(apk_path, "r") as zf:
        for info in zf.infolist():
            cat = categorize(info.filename)
            totals[cat][0] += info.file_size
            totals[cat][1] += info.compress_size
            entries.append((info.file_size, info.compress_size, info.filename))
    summary = {k: (v[0], v[1]) for k, v in totals.items()}
    entries.sort(reverse=True)
    return file_mb, summary, entries[:top_n]


def main() -> int:
    parser = argparse.ArgumentParser(description="Inspect APK size breakdown.")
    parser.add_argument("apk", help="Path to APK file")
    parser.add_argument("--top", type=int, default=10, help="Number of largest entries to show")
    parser.add_argument("--max-mb", type=float, default=None, help="Fail if APK file size exceeds this MB limit")
    args = parser.parse_args()

    if not os.path.isfile(args.apk):
        print(f"ERROR: APK not found: {args.apk}", file=sys.stderr)
        return 1

    file_mb, summary, top_entries = analyze_apk(args.apk, args.top)
    print(f"APK: {args.apk}")
    print(f"File size: {file_mb:.1f} MB")
    print("\nBreakdown:")
    for cat, (uncomp, comp) in sorted(summary.items(), key=lambda kv: -kv[1][0]):
        print(f"  {cat:15s} uncompressed={uncomp / 1048576:6.1f} MB  compressed={comp / 1048576:6.1f} MB")

    print(f"\nTop {len(top_entries)} entries (uncompressed / compressed):")
    for uncomp, comp, name in top_entries:
        print(f"  {uncomp / 1048576:6.1f} / {comp / 1048576:6.1f} MB  {name}")

    if args.max_mb is not None and file_mb > args.max_mb:
        print(f"\nFAIL: {file_mb:.1f} MB exceeds budget {args.max_mb:.1f} MB", file=sys.stderr)
        return 2
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
