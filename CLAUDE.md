# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Android app (Java) to control a Samsung Gear 360 SM-C200 (2016) dual fisheye camera via OSC API V1.
Package: `com.gear360.controller`. Min SDK 29, target SDK 34.

## Build & Deploy

```bash
# Build
JAVA_HOME="/c/Users/josel/softs_portable/jdk-17.0.14" ./gradlew assembleDebug

# Deploy to device
ADB="$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe"
"$ADB" install -r app/build/outputs/apk/debug/app-debug.apk
```

`local.properties` (git-ignored) must contain:
```
sdk.dir=C\:\\Users\\josel\\AppData\\Local\\Android\\Sdk
```

Java source/target compatibility: 1.8. AGP 8.x — use `namespace` in build.gradle, not `package` in manifest.

## Camera Constraints (CRITICAL)

- The camera creates a WiFi AP with SSID prefix `Gear 360`. IP: `192.168.107.1`.
- It speaks a **subset** of OSC API V1. It **crashes** on unexpected arguments or extra JSON fields.
- Send only the exact minimal payloads documented in `PLAN.md` (OSC API V1 Endpoints section).
- Never add optional parameters (e.g. `maxSize` to `camera.getImage`).
- Reference working implementation: https://github.com/baardove/osc/

## Architecture

Single-activity app with Navigation Component. Two main screens:
- **Capture** — WiFi connection to camera, take photo, download stitched JPEG
- **Library** — thumbnail grid of captured photos, Google Photos sync

Key packages under `com.gear360.controller`:
- `camera/` — OkHttp-based OSC client, WiFi connection via `WifiNetworkSpecifier`, bound to camera `Network` to prevent routing over mobile data
- `metadata/` — GPS EXIF stamping (`ExifInterface`) + XMP GPano injection (byte-level JPEG APP1 manipulation)
- `model/` — Room database for photo entries
- `sync/` — Google Photos REST upload via WorkManager

## Reference Materials

- `docs/previous_docs/a_faire.md` — requirements
- `docs/previous_docs/spatial-media/spatialmedia/metadata_utils.py` — Google's spherical metadata reference (video; JPEG uses GPano namespace)
- `docs/previous_docs/Samsung_Gear_360_2016_utilities/appinventor/V1/` — prior AppInventor prototype
- `PLAN.md` — detailed implementation plan with exact OSC payloads and architecture decisions
