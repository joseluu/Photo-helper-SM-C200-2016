# Photo Helper for Samsung Gear 360 SM-C200 (2016)

Android application to control the Samsung Gear 360 SM-C200 (2016) dual fisheye camera, capture stitched 360° photos, and automatically add them to the device gallery for Google Photos backup.

## Features

- **WiFi connection** to the camera's built-in access point (SSID `Gear 360(XXXX)`) with clear connection status indicator
- **Take stitched 360° photos** via the camera's OSC API V1 — the camera handles stitching internally
- **GPS tagging** — stamps the phone's GPS coordinates into each photo's EXIF metadata
- **360° metadata injection** — injects GPano XMP so that Google Photos, Facebook, and other viewers display the photo as an interactive sphere
- **Local photo library** — thumbnail grid of all captured photos
- **Google Photos integration** — photos are inserted into Android MediaStore, so the Google Photos app (if installed) backs them up automatically with no extra authentication

## Architecture

Single-activity Android app (Java, minSdk 29) with Navigation Component and two screens:

```
com.gear360.controller/
  camera/       — WiFi connection (WifiNetworkSpecifier), OSC API V1 HTTP client (OkHttp)
  capture/      — Take-photo UI, connection status, shutter button
  library/      — RecyclerView thumbnail grid backed by Room database
  metadata/     — GPS EXIF stamping (ExifInterface) + XMP GPano injection (byte-level JPEG)
  model/        — Room database (PhotoEntry entity)
  sync/         — MediaStore insertion for Google Photos auto-backup
```

### Camera communication

The SM-C200 exposes a WiFi access point. The app connects via `WifiNetworkSpecifier` and binds all HTTP traffic to that network (otherwise Android routes it over mobile data). The camera speaks a subset of OSC API V1 at `http://192.168.107.1/osc/` — **it crashes on unexpected arguments**, so only exact minimal payloads are sent.

Capture sequence: `camera.startSession` → `camera.takePicture` → poll `/osc/commands/status` → `camera.getImage` → stream JPEG to storage.

### Metadata pipeline

After download, each photo goes through:
1. **GPS stamp** — `ExifInterface.setLatLong()` with the phone's last known location
2. **XMP injection** — byte-level insertion of a GPano APP1 segment into the JPEG (equirectangular projection type + image dimensions)
3. **MediaStore insert** — copied to `Pictures/Gear360/` so gallery apps and Google Photos can see it

## Build

Requires JDK 17 and Android SDK.

```bash
JAVA_HOME="/path/to/jdk-17" ./gradlew assembleDebug
```

## References

- [OSC API V1 specification](https://developers.google.com/streetview/open-spherical-camera)
- [Working Python OSC client for SM-C200](https://github.com/baardove/osc/)
- [Mapillary forum thread on SM-C200](https://forum.mapillary.com/t/using-the-samsung-gear-360-sm-c200-2016-model-with-mapillary/1030/17)
