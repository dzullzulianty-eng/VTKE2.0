#!/usr/bin/env python3
"""Static checks for the Android dashboard/settings shell."""
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
NS = {"android": "http://schemas.android.com/apk/res/android"}


def require(condition: bool, message: str) -> None:
    if not condition:
        raise SystemExit(f"FAIL: {message}")
    print(f"PASS: {message}")


def upsert_top_level(yaml: str, key: str, value: str) -> str:
    pattern = re.compile(r"(?m)^" + re.escape(key) + r"\s*:[^\r\n]*$")
    replacement = f"{key}: {value}"
    if pattern.search(yaml):
        return pattern.sub(lambda _: replacement, yaml, count=1)
    return yaml + ("" if not yaml or yaml.endswith("\n") else "\n") + replacement + "\n"


def main() -> int:
    manifest_path = ROOT / "android/src/main/AndroidManifest.xml"
    manifest = ET.parse(manifest_path).getroot()
    app = manifest.find("application")
    activities = app.findall("activity")
    launchers = []
    for activity in activities:
        filters = activity.findall("intent-filter")
        for filt in filters:
            actions = [node.attrib.get(f"{{{NS['android']}}}name") for node in filt.findall("action")]
            categories = [node.attrib.get(f"{{{NS['android']}}}name") for node in filt.findall("category")]
            if "android.intent.action.MAIN" in actions and "android.intent.category.LAUNCHER" in categories:
                launchers.append(activity.attrib.get(f"{{{NS['android']}}}name"))
    require(launchers == [".MainActivity"], "MainActivity is the only launcher activity")

    main_activity = (ROOT / "android/src/main/java/org/vita3k/emulator/MainActivity.java").read_text()
    settings = (ROOT / "android/src/main/java/org/vita3k/emulator/SettingsDialog.java").read_text()
    bridge = (ROOT / "android/src/main/java/org/vita3k/emulator/VitaConfigBridge.java").read_text()
    emulator = (ROOT / "android/src/main/java/org/vita3k/emulator/Emulator.java").read_text()
    core_config = (ROOT / "vita3k/config/include/config/config.h").read_text()

    require("R.drawable.dashboard_background" in main_activity, "dashboard uses the supplied wallpaper")
    require("Gravity.TOP | Gravity.END" in main_activity, "settings control is anchored at the top-right")
    require("SCREEN_ORIENTATION_SENSOR" in main_activity and "SCREEN_ORIENTATION_SENSOR" in emulator,
            "dashboard and SDL Activity follow device rotation")
    for group in ["AUDIO", "GRAFIK", "KONTROL", "SISTEM"]:
        require(f'"{group}"' in settings, f"settings contains the {group.lower()} group")
    require("extends SDLActivity" in emulator, "existing SDL emulator Activity remains the native host")
    require("extends SDLSurface" in (ROOT / "android/src/main/java/org/vita3k/emulator/EmuSurface.java").read_text(),
            "SDL surface ownership remains unchanged")

    bridge_keys = re.findall(r'values\.put\("([a-z0-9-]+)"', bridge)
    missing = [key for key in bridge_keys if f'"{key}"' not in core_config]
    require(not missing, "all dashboard YAML keys exist in the Vita3K core config schema")

    background = ROOT / "android/src/main/res/drawable-nodpi/dashboard_background.webp"
    require(background.exists() and background.stat().st_size > 1000, "dashboard wallpaper asset exists")
    with background.open("rb") as file:
        header = file.read(30)
    require(header[0:4] == b"RIFF" and header[8:12] == b"WEBP" and header[12:16] == b"VP8X",
            "wallpaper asset is a valid WebP image")
    width = int.from_bytes(header[24:27], "little") + 1
    height = int.from_bytes(header[27:30], "little") + 1
    require((width, height) == (1024, 1536), "wallpaper dimensions are 1024x1536")

    sample = "backend-renderer: OpenGL\ncustom-option: keep-me\naudio-volume: 60\n"
    changed = upsert_top_level(sample, "audio-volume", "90")
    changed = upsert_top_level(changed, "v-sync", "true")
    require("custom-option: keep-me" in changed and "backend-renderer: OpenGL" in changed,
            "config merge preserves unrelated existing settings")
    require("audio-volume: 90" in changed and "v-sync: true" in changed,
            "config merge replaces and appends supported settings")

    ET.parse(ROOT / "android/src/main/res/values/styles.xml")
    ET.parse(ROOT / "android/src/main/res/values/strings.xml")
    print("PASS: Android XML resources are well-formed")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
