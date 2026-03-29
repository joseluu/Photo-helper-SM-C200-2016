# Plan: Samsung Gear 360 SM-C200 Android Controller App

## Context

Build a greenfield Android app (Java, minSdk 29, targetSdk 34) to control a Samsung Gear 360 SM-C200 (2016) dual fisheye camera. The camera hosts a WiFi AP and speaks a subset of OSC API V1. It crashes on unexpected payloads, so exact API conformance is critical. No app code exists yet -- only reference docs and a prior AppInventor prototype live in `docs/`.

## Project Structure

```
app/src/main/java/com/gear360/controller/
  MainActivity.java              -- Single-activity host with Navigation
  camera/
    OscClient.java               -- HTTP client for OSC API V1 (OkHttp, bound to camera WiFi)
    CameraConnectionManager.java -- WifiNetworkSpecifier-based WiFi AP connection
    CameraController.java        -- Facade: connect -> takePicture -> download flow
  model/
    PhotoEntry.java              -- Room entity (path, thumb, lat/lng, uploaded, hasXmp)
    PhotoDao.java / AppDatabase.java
  metadata/
    GpsStamper.java              -- ExifInterface GPS write
    XmpInjector.java             -- Byte-level JPEG APP1 injection (GPano XMP)
  library/
    LibraryFragment.java         -- RecyclerView grid of thumbnails
    LibraryViewModel.java        -- LiveData from Room
  capture/
    CaptureFragment.java         -- Connection status + shutter button
    CaptureViewModel.java        -- Drives CameraController
  sync/
    GooglePhotosUploader.java    -- REST upload (bytes + batchCreate)
    GoogleSignInHelper.java      -- OAuth 2.0
    SyncWorker.java              -- WorkManager background sync
```

## Build Environment (this system)

- **Shell**: Git Bash only (Unix-style paths, forward slashes, `/dev/null`)
- **JDK 17** (portable): `/c/Users/josel/softs_portable/jdk-17.0.14` — not on PATH, prefix every Gradle command:
  ```bash
  JAVA_HOME="/c/Users/josel/softs_portable/jdk-17.0.14" ./gradlew assembleDebug
  ```
- **Android SDK**: `C:\Users\josel\AppData\Local\Android\Sdk`
  - Set in `local.properties`: `sdk.dir=C\:\\Users\\josel\\AppData\\Local\\Android\\Sdk`
- **adb**: `$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe`
  ```bash
  ADB="$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe"
  "$ADB" install -r app/build/outputs/apk/debug/app-debug.apk
  ```
- **AGP 8.x + Gradle 8.x**: use `namespace` in `build.gradle`, not `package` in manifest
- **Java source compatibility**: 1.8 (convention from other Android projects on this system)
- **Signing**: keystores (`*.jks`) git-ignored, backed up to `~/.ssh/`
- **GitHub**: `gh` CLI authenticated (user: `joseluu`)

## Implementation Steps

### Step 1: Project Skeleton
- Create Gradle project (AGP 8.2, JDK 17), `MainActivity` with bottom nav (Capture / Library)
- `local.properties` with `sdk.dir` (git-ignored)
- Java source/target compatibility 1.8
- Dependencies: AndroidX, OkHttp, Room, WorkManager, Glide, ExifInterface, Play Services Auth + Location
- Verify build: `JAVA_HOME="/c/Users/josel/softs_portable/jdk-17.0.14" ./gradlew assembleDebug`

### Step 2: WiFi Connection
- `CameraConnectionManager` uses `WifiNetworkSpecifier` with SSID prefix `"Gear 360"`
- Bind `OkHttpClient` socket factory to the `Network` from `onAvailable()` callback (prevents traffic routing over mobile data)
- `CaptureFragment` shows red/green connection indicator
- Verify with `GET /osc/info` (camera at `192.168.107.1`)

### Step 3: Take Photo + Download
- OSC sequence: `camera.startSession` -> `camera.takePicture` -> poll `/osc/commands/status` -> `camera.getImage`
- Stream JPEG to app-private storage (`getExternalFilesDir(PICTURES)`)
- **Critical**: send only exact minimal JSON -- no extra fields. Reference: `baardove/osc` Python repo

### Step 4: GPS EXIF Stamping
- `FusedLocationProviderClient` with cached last-known location
- `ExifInterface.setLatLong()` after download
- Permission: `ACCESS_FINE_LOCATION` (also needed for WiFi specifier on API 29+)

### Step 5: XMP Spherical Metadata
- Inject GPano XMP into JPEG APP1 segment (byte-level: `FF E1` + namespace `http://ns.adobe.com/xap/1.0/\0` + XML)
- XML declares `ProjectionType=equirectangular` with actual pixel dimensions (7776x3888)
- Insert after SOI (`FF D8`), coexists with EXIF APP1

### Step 6: Local Library
- Room DB tracks `PhotoEntry` with LiveData
- `LibraryFragment`: RecyclerView grid (3 columns), Glide for thumbnails
- Thumbnails generated at download time (~300px)

### Step 7: Google Photos Sync
- OAuth via Google Identity Services, scope `photoslibrary.appendonly`
- Two-step REST upload: raw bytes -> `batchCreate` with upload token
- `SyncWorker` (WorkManager) syncs un-uploaded photos, marks as done

### Step 8: Polish
- Handle camera disconnect/timeout, session re-creation
- Error feedback (toasts/snackbars), battery display, empty states

## Key Decisions

| Decision | Choice | Rationale |
|----------|--------|-----------|
| WiFi binding | `WifiNetworkSpecifier` + bind OkHttp to Network | minSdk 29, prevents HTTP over mobile data |
| Camera HTTP | OkHttp with exact OSC V1 payloads | Camera crashes on unexpected params |
| XMP injection | Custom byte-level JPEG manipulation | No Android XMP library needed; ~80 lines |
| Photo storage | App-private `getExternalFilesDir` | No storage permissions needed on API 29+ |
| Google Photos | REST API (not SDK) | No maintained Android SDK exists |
| Background sync | WorkManager | Survives app kill, respects battery |

## OSC API V1 Endpoints (exact payloads for SM-C200)

All calls to `http://192.168.107.1/osc/`.

1. **`GET /osc/info`** -- verify camera reachable, get model/firmware
2. **`POST /osc/state`** (empty body) -- battery level
3. **`POST /osc/commands/execute`** `{"name":"camera.startSession","parameters":{}}` -- get `sessionId`
4. **`POST /osc/commands/execute`** `{"name":"camera.takePicture","parameters":{"sessionId":"SID_0001"}}` -- get command `id`
5. **`POST /osc/commands/status`** `{"id":"CMD_ID"}` -- poll until `state=="done"`, get `fileUri`
6. **`POST /osc/commands/execute`** `{"name":"camera.getImage","parameters":{"fileUri":"100SAMSUNG/SAM_0001.JPG"}}` -- binary JPEG response

**Do NOT** add optional params (e.g. `maxSize`) -- camera may crash.

## Android Permissions

```xml
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
<uses-permission android:name="android.permission.CHANGE_NETWORK_STATE" />
<uses-permission android:name="android.permission.ACCESS_WIFI_STATE" />
<uses-permission android:name="android.permission.CHANGE_WIFI_STATE" />
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
```

## Verification

- **Unit tests**: XmpInjector on sample JPEG (verify APP1 present, EXIF preserved), GpsStamper round-trip, OscClient JSON parsing
- **Integration**: real camera WiFi connect -> /osc/info, full capture cycle
- **Manual**: photo renders as 360 in Google Photos web, GPS matches phone location, sync uploads successfully
- **Safety**: log all HTTP to camera in debug; never send unconfirmed optional params
