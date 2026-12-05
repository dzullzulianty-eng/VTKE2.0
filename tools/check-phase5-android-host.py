#!/usr/bin/env python3
"""Static guard for Phase 5 Android SDL/Vulkan surface hand-off."""
from pathlib import Path
import sys
root=Path(__file__).resolve().parents[1]
cpp=(root/'vita3k/renderer/src/vulkan/screen_renderer.cpp').read_text()
java=(root/'android/src/main/java/org/vita3k/emulator/EmuSurface.java').read_text()
checks={
    'atomic included': '#include <atomic>' in cpp,
    'Android surface flag atomic': 'static std::atomic_bool has_surface{ false };' in cpp,
    'desktop surface flag atomic': 'static std::atomic_bool has_surface{ true };' in cpp,
    'JNI publishes with release ordering': 'has_surface.store(surface_present == JNI_TRUE, std::memory_order_release);' in cpp,
    'renderer reads with acquire ordering': 'has_surface.load(std::memory_order_acquire)' in cpp,
    'surfaceCreated does not advertise readiness': 'setSurfaceStatus(true)' not in java and 'setSurfaceStatus(mIsSurfaceReady)' in java,
    'surfaceChanged calls SDL before publishing': java.index('super.surfaceChanged(holder, format, width, height);') < java.index('setSurfaceStatus(mIsSurfaceReady);'),
    'surfaceDestroyed clears flag before SDL teardown': java.index('setSurfaceStatus(false);') < java.index('super.surfaceDestroyed(holder);'),
    'SDL remains SurfaceView owner': 'extends SDLSurface' in java,
}
failed=[]
for name,ok in checks.items():
    print(('PASS' if ok else 'FAIL')+': '+name)
    if not ok: failed.append(name)
print(f'{len(checks)-len(failed)}/{len(checks)} checks passed')
sys.exit(1 if failed else 0)
