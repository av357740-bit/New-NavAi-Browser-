#!/usr/bin/env bash
# Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
# Proprietary — see LICENSE.
set -euo pipefail

echo "[1/6] Running architectural invariants..."
python3 tools/check_invariants.py

echo "[2/6] Running file size ratchet..."
python3 tools/file_size_ratchet.py

echo "[3/6] Running Room migration safety gate..."
python3 tools/room_migration_gate.py

echo "[4/6] Checking AndroidManifest for restricted Play Protect permissions..."
FORBIDDEN='RECEIVE_SMS|READ_SMS|BIND_NOTIFICATIONS|BIND_NOTIFICATION_LISTENER_SERVICE|ACCESSIBILITY'
if grep -nE "$FORBIDDEN" app/src/main/AndroidManifest.xml; then
  echo "FAIL: Forbidden permission found in AndroidManifest.xml"
  exit 1
fi
echo "OK: no restricted SMS/notification-listener/accessibility permissions declared."

echo "[5/6] Checking proprietary LICENSE and copyright line..."
if [ ! -f LICENSE ]; then
  echo "FAIL: proprietary LICENSE file missing at repo root"
  exit 1
fi
grep -q "All rights reserved." LICENSE || { echo "FAIL: LICENSE missing proprietary clause"; exit 1; }
if grep -qiE "MIT License|Apache License|GNU General Public License" LICENSE; then
  echo "FAIL: OSS license text detected in LICENSE"
  exit 1
fi
echo "OK: proprietary LICENSE verified."

echo "[6/6] Checking for banned imagined types..."
if grep -rnE '\bBrowserTab\b' app/src/main/java app/src/test/java; then
  echo "FAIL: imagined type BrowserTab found"
  exit 1
fi
if grep -rnE 'currentTab\?\.topThemeColor' app/src/main/java app/src/test/java; then
  echo "FAIL: use currentTab?.themeColor instead of topThemeColor"
  exit 1
fi
echo "OK: guardrails passed."
