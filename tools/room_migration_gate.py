#!/usr/bin/env python3
# Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
# Proprietary — see LICENSE.
"""Static Room migration safety gate for NavAI Browser.

Checks:
1. AppDatabase enables exportSchema = true and never calls fallbackToDestructiveMigration().
2. AppDatabase.VERSION has a matching exported schema JSON file.
3. ALL_MIGRATIONS forms an unbroken step chain ending at AppDatabase.VERSION.
4. ADD COLUMN ... NOT NULL DEFAULT <val> statements match entity @ColumnInfo(defaultValue = ...).
"""

import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
APP_DB = ROOT / "app/src/main/java/com/jestk/browser/data/local/AppDatabase.kt"
SCHEMA_DIR = ROOT / "app/schemas/com.jestk.browser.data.local.AppDatabase"
ENTITY_DIR = ROOT / "app/src/main/java/com/jestk/browser/data/local/entity"


def main() -> int:
    errors: list[str] = []
    if not APP_DB.exists():
        print(f"FAIL: missing {APP_DB.relative_to(ROOT)}")
        return 1

    text = APP_DB.read_text(encoding="utf-8")

    # 1. exportSchema = true & no destructive upgrade migration
    if not re.search(r"exportSchema\s*=\s*true", text):
        errors.append("AppDatabase must set exportSchema = true")
    if re.search(r"\.fallbackToDestructiveMigration\s*\(\s*\)", text):
        errors.append("AppDatabase must not call fallbackToDestructiveMigration()")

    # 2. VERSION & exported schema file
    ver_match = re.search(r"const\s+val\s+VERSION\s*=\s*(\d+)", text)
    if not ver_match:
        errors.append("Could not find AppDatabase.VERSION constant")
        version = None
    else:
        version = int(ver_match.group(1))
        schema_file = SCHEMA_DIR / f"{version}.json"
        if not schema_file.exists():
            errors.append(f"Missing exported Room schema: {schema_file.relative_to(ROOT)}")
        else:
            try:
                data = json.loads(schema_file.read_text(encoding="utf-8"))
                schema_ver = data.get("database", {}).get("version")
                if schema_ver != version:
                    errors.append(f"Schema file version {schema_ver} != AppDatabase.VERSION {version}")
            except Exception as exc:
                errors.append(f"Invalid JSON in {schema_file.relative_to(ROOT)}: {exc}")

    # 3. Migration chain continuity
    migrations: dict[str, tuple[int, int]] = {}
    for m in re.finditer(r"val\s+(MIGRATION_(\d+)_(\d+))\s*=\s*object\s*:\s*Migration\(\s*(\d+)\s*,\s*(\d+)\s*\)", text):
        name, s1, e1, s2, e2 = m.group(1), int(m.group(2)), int(m.group(3)), int(m.group(4)), int(m.group(5))
        if (s1, e1) != (s2, e2):
            errors.append(f"{name} signature ({s2}, {e2}) mismatches name")
        migrations[name] = (s2, e2)

    all_block = re.search(r"val\s+ALL_MIGRATIONS[^=]*=\s*arrayOf\(([^)]*)\)", text, re.S)
    if not all_block:
        errors.append("Could not find ALL_MIGRATIONS array")
    else:
        listed = re.findall(r"MIGRATION_\d+_\d+", all_block.group(1))
        if not listed:
            errors.append("ALL_MIGRATIONS is empty")
        else:
            pairs = []
            for name in listed:
                if name not in migrations:
                    errors.append(f"ALL_MIGRATIONS references undefined {name}")
                else:
                    pairs.append(migrations[name])
            pairs.sort()
            for idx in range(1, len(pairs)):
                if pairs[idx][0] != pairs[idx - 1][1]:
                    errors.append(f"Gap in ALL_MIGRATIONS between {pairs[idx - 1]} and {pairs[idx]}")
            if version is not None and pairs and pairs[-1][1] != version:
                errors.append(f"Last migration ends at {pairs[-1][1]}, expected AppDatabase.VERSION {version}")

    # 4. Check ADD COLUMN ... NOT NULL DEFAULT ... against entity defaultValue annotations
    entity_text_by_table: dict[str, str] = {}
    for entity_file in ENTITY_DIR.glob("*.kt"):
        src = entity_file.read_text(encoding="utf-8")
        tm = re.search(r'tableName\s*=\s*"([^"]+)"', src)
        if tm:
            entity_text_by_table[tm.group(1)] = src

    for m in re.finditer(
        r"ALTER\s+TABLE\s+`?(\w+)`?\s+ADD\s+COLUMN\s+`?(\w+)`?\s+(INTEGER|TEXT|REAL|BLOB)\s+NOT\s+NULL\s+DEFAULT\s+('[^']*'|\d+)",
        text,
        re.I,
    ):
        table, col, col_type, default_raw = m.group(1), m.group(2), m.group(3).upper(), m.group(4)
        if table not in entity_text_by_table:
            # Dropped tables like recent_tabs no longer have an entity file.
            continue
        ent_src = entity_text_by_table[table]
        col_pat = re.compile(
            rf'(@ColumnInfo\([^)]*defaultValue\s*=\s*"([^"]+)"[^)]*\)\s*)?val\s+{re.escape(col)}\b',
            re.S,
        )
        cm = col_pat.search(ent_src)
        if cm:
            annotated = cm.group(2)
            if annotated is None:
                errors.append(
                    f"Table '{table}' column '{col}' uses NOT NULL DEFAULT {default_raw} "
                    f"but entity lacks @ColumnInfo(defaultValue = ...)"
                )
            elif annotated.strip() != default_raw.strip():
                errors.append(
                    f"Table '{table}' column '{col}' default mismatch: migration={default_raw}, entity={annotated}"
                )

    if errors:
        print("=== Room Migration Gate FAILED ===")
        for err in errors:
            print(f"  FAIL: {err}")
        return 1

    print(f"Room migration gate passed (VERSION={version}, migrations={len(migrations)}, schema verified).")
    return 0


if __name__ == "__main__":
    sys.exit(main())
