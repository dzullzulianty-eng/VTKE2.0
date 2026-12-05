#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
MAIN="$ROOT/android/src/main/java/org/vita3k/emulator/MainActivity.java"
BRIDGE="$ROOT/android/src/main/java/org/vita3k/emulator/VitaConfigBridge.java"
EMULATOR="$ROOT/android/src/main/java/org/vita3k/emulator/Emulator.java"
NATIVE="$ROOT/vita3k/main.cpp"

fail() { echo "[FAIL] $1" >&2; exit 1; }
ok() { echo "[ OK ] $1"; }

[[ -s "$MAIN" ]] || fail "MainActivity.java missing"
[[ -s "$BRIDGE" ]] || fail "VitaConfigBridge.java missing"
[[ -s "$EMULATOR" ]] || fail "Emulator.java missing"
[[ -s "$NATIVE" ]] || fail "vita3k/main.cpp missing"
[[ -s "$ROOT/android/src/main/res/drawable-nodpi/setup_background.webp" ]] || fail "setup background missing"
ok "Wizard source and background assets exist"

for label in Welcome Firmware Settings Finish; do
  grep -q "\\\"$label\\\"" "$MAIN" || fail "missing progress step $label"
done
ok "Four onboarding stages are defined"

grep -q 'dashboard.setup.completed' "$MAIN" || fail "completion preference missing"
grep -q 'buildSetupWizard();' "$MAIN" || fail "wizard render path missing"
grep -q 'buildDashboard();' "$MAIN" || fail "dashboard render path missing"
grep -q 'putBoolean(SETUP_COMPLETED, true)' "$MAIN" || fail "finish does not persist completion"
ok "First-run routing and one-time completion are wired"

grep -q 'REQUEST_FIRMWARE' "$MAIN" || fail "firmware picker request missing"
grep -q '"--firmware"' "$MAIN" || fail "native firmware argument missing"
grep -q 'onNativeInstallerFinished' "$EMULATOR" || fail "Java installer callback missing"
grep -q 'notify_android_installer_result' "$NATIVE" || fail "native installer callback missing"
ok "Firmware picker → native installer → Java result callback is connected"

grep -q 'supportsVulkan' "$BRIDGE" || fail "renderer capability check missing"
grep -q 'KEY_ORIENTATION' "$MAIN" || fail "orientation option missing"
grep -q 'dashboard.controls.overlay' "$MAIN" || fail "touch overlay setting missing"
ok "Initial renderer, orientation, and control preferences are wired"

python3 - "$MAIN" "$ROOT/android/src/main/AndroidManifest.xml" "$ROOT/android/src/main/res/drawable-nodpi/setup_background.webp" <<'PY'
from pathlib import Path
from PIL import Image
import re, sys, xml.etree.ElementTree as ET
main = Path(sys.argv[1]).read_text(encoding='utf-8')
# Remove comments and quoted strings, then check Java delimiter balance.
source = re.sub(r'/\*.*?\*/|//[^\n]*', '', main, flags=re.S)
source = re.sub(r'"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\'', '""', source)
stack=[]
pairs={'}':'{', ')':'(', ']':'['}
for i,ch in enumerate(source):
    if ch in '{([': stack.append((ch,i))
    elif ch in '})]':
        if not stack or stack[-1][0] != pairs[ch]:
            raise SystemExit(f'Java delimiter mismatch at offset {i}: {ch}')
        stack.pop()
if stack: raise SystemExit(f'Unclosed Java delimiter(s): {stack[-3:]}')
ET.parse(sys.argv[2])
im = Image.open(sys.argv[3])
if im.width < 700 or im.height < 1000:
    raise SystemExit('Wizard background resolution is unexpectedly small')
print('[ OK ] Java delimiter balance, AndroidManifest XML, and background image validated')
PY

ok "Phase 8 static validation completed"
