<div align="center">

<img src="app/src/main/res/drawable/shooter_official_icon.png" alt="Shooter App Icon" width="128" height="128" />

# 🎥 Shooter — Pro DSLR & Cinema Camera for Android

**Blackmagic-inspired manual camera controls, real-time LUT color grading, low-light dark optimization, AI portrait bokeh video processing, dual-camera recording, and wireless PC webcam streaming — built with Kotlin, Jetpack Compose & CameraX.**

<p>
  <a href="https://github.com/<OWNER>/shooter/actions/workflows/build-and-release.yml">
    <img src="https://github.com/<OWNER>/shooter/actions/workflows/build-and-release.yml/badge.svg" alt="Android CI Build & Release" />
  </a>
  <a href="https://github.com/<OWNER>/shooter/releases/latest">
    <img src="https://img.shields.io/github/v/release/<OWNER>/shooter?include_prereleases&style=flat-square&color=FF5722&label=release" alt="Latest Release" />
  </a>
  <a href="https://github.com/<OWNER>/shooter/stargazers">
    <img src="https://img.shields.io/github/stars/<OWNER>/shooter?style=flat-square&color=FFC107" alt="GitHub Stars" />
  </a>
  <a href="https://github.com/<OWNER>/shooter/network/members">
    <img src="https://img.shields.io/github/forks/<OWNER>/shooter?style=flat-square&color=00BCD4" alt="GitHub Forks" />
  </a>
  <a href="https://github.com/<OWNER>/shooter/issues">
    <img src="https://img.shields.io/github/issues/<OWNER>/shooter?style=flat-square&color=EF5350" alt="Open Issues" />
  </a>
  <img src="https://img.shields.io/github/last-commit/<OWNER>/shooter?style=flat-square&color=4CAF50" alt="Last Commit" />
</p>

<p>
  <img src="https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/CameraX-1.5.0-3DDC84?style=flat-square&logo=android&logoColor=white" alt="CameraX" />
  <img src="https://img.shields.io/badge/ML%20Kit-Face%20%26%20Segmentation-FF6F00?style=flat-square&logo=google&logoColor=white" alt="ML Kit" />
  <img src="https://img.shields.io/badge/Gradle-9.3.1-02303A?style=flat-square&logo=gradle&logoColor=white" alt="Gradle" />
  <img src="https://img.shields.io/badge/Android-API%2024–36-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android API" />
</p>

> **Tip:** Replace `<OWNER>` in the badge, clone, and Star History URLs below with your GitHub username so every live badge and chart connects to your repository.

</div>

---

## ✨ Features

| Category | Capabilities |
| :--- | :--- |
| 🎛️ **Manual DSLR Controls** | Real Camera2 manual **ISO**, **Shutter Speed / Cinema Angle** (`90°`, `180°`, `270°`, `360°`), **EV Compensation**, **White Balance (Kelvin & Tint)**, **AE-L**, **AF-S / AF-C / MF** with circular toggle & precision focus ruler, live luminance **histogram**, **focus peaking**, **zebra clipping alerts**, **rule-of-thirds grid**, and **artificial horizon spirit level**. |
| 🎨 **Color Grading & LUTs** | Real-time GPU `RenderEffect` preview & baked bitmap grading for **Rec.709**, **Shooter Log**, **Teal & Orange**, **Film 2383**, **Noir B&W**, and **Night Vision** — with sliders for Contrast, Saturation, Warmth, and Shadow Lift. |
| 🌙 **Low-Light Optimization** | Hardware **Low-Light Boost** detection, extended shutter (`360°`), adaptive AE FPS range, and shadow-lifted **Night Vision** LUT for dark shooting environments. |
| 🌫️ **AI Bokeh & Portrait Video** | Non-blocking async **ML Kit Selfie Segmentation** for people + **Optical Radial Depth-of-Field** fallback for objects, centered on your tap-to-focus reticle. Automatically renders a smooth, temporally stabilized `_PORTRAIT.mp4` copy with **lossless audio passthrough** right after recording stops (keeping your original master intact). Also available on-demand from **Shooter Vault**. |
| 🎬 **Fast Cinema Recording** | Tuned default `1080p FHD @ 30 FPS` (`28 Mbps` adaptive bitrate) with selectable `4K UHD` / `720p HD`, `23.98 / 30 / 60 FPS`, up to `120 Mbps` Cinema Max, hardware/EIS video stabilization, `10-bit HLG HDR` (when supported), timeline clip markers, and pause/resume recording. |
| 📐 **YouTube Portrait-Hold** | Shoot **16:9 YouTube** framing comfortably while holding the phone vertically, plus top-bar aspect ratio dropdown (`FULL`, `16:9`, `9:16`, `4:3`, `1:1`, `2.39:1`, and custom `W:H`). |
| 📸 **Multi-Camera & Dual Recording** | Dynamic discovery of all physical/logical lenses (`0.5x UW`, `1x WIDE`, `TELE`, `FRONT`) and concurrent **Dual-Camera** layouts: **PiP**, **Podcast (50/50)**, **Grid**, and **Director (70/30)**. |
| 🎙️ **Pro Audio & Storage** | Live microphone selector (internal, wired, USB, Bluetooth), real-time dual-channel **VU meters**, and **SAF folder / SD card** custom save destinations with zero broad storage permissions. |
| 💻 **Wireless PC Webcam Link** | Built-in local MJPEG/HTTP stream server on **port `8080`** with remote camera controls (`record`, `photo`, `torch`, `AI blur`, `next LUT`) and seamless viewfinder restoration. |
| 📱 **Adaptive Cinema UI** | Edge-to-edge full-screen viewfinder with frosted transparent HUD overlays, auto-rotating **Portrait & Landscape** layouts, and a hold-to-switch unified quick-control hub (`LLB`, `LUT`, `SS`, `BLUR`, `FACE`). |
| 🗂️ **Shooter Vault** | Built-in media gallery with video thumbnail previews, filters (`All`, `Cinema Video`, `Photos & RAW`), native playback, export/share, delete, and one-tap **Portrait Blur** post-processing for existing clips. |

---

## 🛠️ Tech Stack & Project Structure

- **Language:** Kotlin `2.4.21` (Coroutines & `StateFlow`)
- **UI:** Jetpack Compose (`BOM 2024.09.00`), Material 3, Navigation Compose
- **Camera:** CameraX `1.5.0` (`core`, `camera2`, `lifecycle`, `video`, `view`) + Camera2 Interop
- **Vision & Post-Processing:** ML Kit Face Detection `16.1.7`, ML Kit Selfie Segmentation `16.0.0-beta6`, Android `MediaMetadataRetriever` + `MediaCodec` (H.264) + `MediaExtractor` + `MediaMuxer`
- **Media & Storage:** Coil Compose & Coil Video `2.7.0`, AndroidX DocumentFile (SAF) `1.1.0`, DataStore Preferences `1.1.7`
- **Testing:** JUnit `4.13.2`, Robolectric `4.16.1`, Coroutines Test `1.10.2`
- **Application ID:** `com.aistudio.shooter.dkmpxr`

```text
shooter/
├── .github/
│   └── workflows/
│       └── build-and-release.yml   # Automated CI test, build, signing & GitHub Release workflow
├── app/
│   ├── build.gradle.kts            # App module config, signingConfigs & dependencies
│   └── src/
│       ├── main/
│       │   ├── java/com/example/
│       │   │   ├── camera/         # DslrCameraController, AiVisionProcessor, PortraitVideoProcessor,
│       │   │   │                   # FrameAnalyzer, ColorGradingEngine, AudioInputManager, ShooterViewModel
│       │   │   ├── data/           # MediaLibraryRepository (MediaStore + SAF), PreferencesRepository
│       │   │   ├── network/        # WebcamStreamServer (HTTP/MJPEG bridge on port 8080)
│       │   │   └── ui/             # CameraScreen, MediaLibraryScreen, WebcamStudioScreen, HUD components
│       │   └── res/drawable/       # Official Shooter launcher icon & assets
│       └── test/java/com/example/  # Local JVM & Robolectric unit tests
├── debug.keystore.base64           # Base64-encoded debug keystore for reproducible CI debug signing
├── gradle/libs.versions.toml       # Centralized Version Catalog
└── settings.gradle.kts
```

---

## 🚀 Getting Started Locally

### Prerequisites
- **JDK 21** (Temurin recommended)
- **Android SDK** (API 36 / Build Tools compatible with AGP `9.1.1`)
- **Gradle `9.3.1`** (included via `./gradlew`)

### 1. Clone the repository
```bash
git clone https://github.com/<OWNER>/shooter.git
cd shooter
```

### 2. Restore the debug keystore
`debug.keystore` is excluded in `.gitignore`, while `debug.keystore.base64` is tracked for reproducible debug signing (`debugConfig` in `app/build.gradle.kts`). Decode it before building locally:

```bash
tr -d '\r\n' < debug.keystore.base64 | base64 --decode > debug.keystore
```

*(On Windows PowerShell:)*
```powershell
[IO.File]::WriteAllBytes("debug.keystore", [Convert]::FromBase64String((Get-Content -Raw "debug.keystore.base64").Trim()))
```

### 3. Run tests & build APK
```bash
# Run local unit & Robolectric tests
./gradlew :app:testDebugUnitTest

# Build Debug APK -> app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:assembleDebug
```

---

## ⚙️ GitHub Actions CI/CD Workflow

The workflow in [`.github/workflows/build-and-release.yml`](.github/workflows/build-and-release.yml) runs automatically on:
- Every push to `main` or `master`
- Every version tag matching `v*.*.*` (e.g., `v1.0.0`)
- Every Pull Request targeting `main` or `master`
- Manual runs via **Actions → Shooter Android Build & Release → Run workflow**

### Why the previous workflow failed (and how it's fixed)
The previous run failed at `:app:validateSigningDebug` with:
```text
Keystore file '/home/runner/work/shooter/shooter/debug.keystore' not found for signing config 'debugConfig'.
```
Because `debug.keystore` is listed in `.gitignore`, the GitHub runner didn't have it on disk. The updated workflow adds a **`Prepare Debug Keystore`** step right before Gradle runs that:
1. Decodes `debug.keystore.base64` from the repository (exact match for `debugConfig`: alias `androiddebugkey`, password `android`, PKCS12),
2. Falls back to the optional `DEBUG_KEYSTORE_BASE64` GitHub Secret if the file isn't present, or
3. Generates a fresh matching `debug.keystore` with `keytool` as a final safety net.

It also adds `permissions: contents: write` for tag-based GitHub Releases, safely passes secrets via `env:` instead of inline shell expansion, removes temporary decoded release keystores in `if: always()`, and cleanly skips signed release builds (with a green debug build + notice) when release secrets aren't configured.

### Optional GitHub Repository Secrets (for Signed Releases & Play Store AAB)
Configure under **Settings → Secrets and variables → Actions**:

| Secret Name | Required For | Description |
| :--- | :--- | :--- |
| `ANDROID_KEYSTORE_BASE64` | Signed Release APK/AAB | Base64-encoded upload keystore (`my-upload-key.jks`, alias `upload`). |
| `STORE_PASSWORD` | Signed Release APK/AAB | Store password for your upload keystore. |
| `KEY_PASSWORD` | Signed Release APK/AAB | Key password for the `upload` alias. |
| `DEBUG_KEYSTORE_BASE64` | Optional Debug CI | Fallback base64 debug keystore if `debug.keystore.base64` is removed. |

### Workflow Reference (`.github/workflows/build-and-release.yml`)
<details>
<summary><strong>Click to expand full workflow YAML</strong></summary>

```yaml
name: Shooter Android Build & Release

on:
  push:
    branches: [ main, master ]
    tags: [ 'v*.*.*' ]
  pull_request:
    branches: [ main, master ]
  workflow_dispatch:
    inputs:
      release_version:
        description: 'Optional release tag (e.g. v1.0.0) when triggering manually'
        required: false
        default: ''

permissions:
  contents: write

jobs:
  verify-and-build:
    name: Build, Test & Package APK/AAB
    runs-on: ubuntu-latest

    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Set up JDK 21
        uses: actions/setup-java@v4
        with:
          java-version: '21'
          distribution: 'temurin'

      - name: Setup Gradle cache
        uses: gradle/actions/setup-gradle@v4

      - name: Grant execute permission for gradlew
        run: chmod +x ./gradlew

      - name: Prepare Debug Keystore (fixes validateSigningDebug)
        env:
          DEBUG_KEYSTORE_BASE64: ${{ secrets.DEBUG_KEYSTORE_BASE64 }}
        run: |
          if [ -s debug.keystore ]; then
            echo "debug.keystore already exists."
          elif [ -s debug.keystore.base64 ]; then
            tr -d '\r\n' < debug.keystore.base64 | base64 --decode > debug.keystore
            echo "Decoded debug.keystore from repository debug.keystore.base64."
          elif [ -n "$DEBUG_KEYSTORE_BASE64" ]; then
            printf '%s' "$DEBUG_KEYSTORE_BASE64" | tr -d '\r\n' | base64 --decode > debug.keystore
            echo "Decoded debug.keystore from DEBUG_KEYSTORE_BASE64 secret."
          else
            keytool -genkeypair -v \
              -keystore debug.keystore \
              -storetype PKCS12 \
              -storepass android \
              -alias androiddebugkey \
              -keypass android \
              -keyalg RSA \
              -keysize 2048 \
              -validity 10000 \
              -dname "CN=Android Debug,O=Android,C=US"
            echo "Generated fresh debug.keystore matching debugConfig."
          fi
          test -s debug.keystore
          ls -lh debug.keystore

      - name: Run Unit & Robolectric Tests
        run: ./gradlew :app:testDebugUnitTest --stacktrace

      - name: Build Debug APK
        run: ./gradlew :app:assembleDebug --stacktrace

      - name: Check signing credentials for Release
        id: check_signing
        env:
          ANDROID_KEYSTORE_BASE64: ${{ secrets.ANDROID_KEYSTORE_BASE64 }}
          STORE_PASSWORD: ${{ secrets.STORE_PASSWORD }}
          KEY_PASSWORD: ${{ secrets.KEY_PASSWORD }}
        run: |
          if [ -n "$ANDROID_KEYSTORE_BASE64" ] && [ -n "$STORE_PASSWORD" ] && [ -n "$KEY_PASSWORD" ]; then
            echo "has_signing=true" >> "$GITHUB_OUTPUT"
          else
            echo "has_signing=false" >> "$GITHUB_OUTPUT"
            echo "::notice title=Signed release skipped::Add ANDROID_KEYSTORE_BASE64, STORE_PASSWORD, and KEY_PASSWORD secrets in GitHub Settings to build and publish signed release APK/AAB files. Debug APK build succeeded."
          fi

      - name: Decode Release Keystore
        if: steps.check_signing.outputs.has_signing == 'true'
        env:
          ANDROID_KEYSTORE_BASE64: ${{ secrets.ANDROID_KEYSTORE_BASE64 }}
        run: |
          printf '%s' "$ANDROID_KEYSTORE_BASE64" | tr -d '\r\n' | base64 --decode > my-upload-key.jks
          test -s my-upload-key.jks

      - name: Build Signed Release APK & AAB
        if: steps.check_signing.outputs.has_signing == 'true'
        env:
          KEYSTORE_PATH: ${{ github.workspace }}/my-upload-key.jks
          STORE_PASSWORD: ${{ secrets.STORE_PASSWORD }}
          KEY_PASSWORD: ${{ secrets.KEY_PASSWORD }}
        run: ./gradlew :app:assembleRelease :app:bundleRelease --stacktrace

      - name: Clean up decoded keystores
        if: always()
        run: rm -f my-upload-key.jks

      - name: Upload Debug APK Artifact
        uses: actions/upload-artifact@v4
        with:
          name: shooter-debug-apk
          path: app/build/outputs/apk/debug/*.apk
          if-no-files-found: error

      - name: Upload Release Artifacts
        if: steps.check_signing.outputs.has_signing == 'true'
        uses: actions/upload-artifact@v4
        with:
          name: shooter-release-artifacts
          path: |
            app/build/outputs/apk/release/*.apk
            app/build/outputs/bundle/release/*.aab
          if-no-files-found: error

      - name: Publish GitHub Release on Version Tag
        if: startsWith(github.ref, 'refs/tags/v') && steps.check_signing.outputs.has_signing == 'true'
        uses: softprops/action-gh-release@v2
        with:
          generate_release_notes: true
          files: |
            app/build/outputs/apk/release/*.apk
            app/build/outputs/bundle/release/*.aab
```

</details>

### Publishing a Versioned Release
```bash
git tag v1.0.0
git push origin v1.0.0
```

---

## 📊 Repository Info, Contributors & Star History

### Git Quick Stats
<p>
  <img src="https://img.shields.io/github/repo-size/<OWNER>/shooter?style=flat-square&color=607D8B" alt="Repo Size" />
  <img src="https://img.shields.io/github/languages/top/<OWNER>/shooter?style=flat-square&color=7F52FF" alt="Top Language" />
  <img src="https://img.shields.io/github/commit-activity/m/<OWNER>/shooter?style=flat-square&color=26A69A" alt="Commit Activity" />
  <img src="https://img.shields.io/github/downloads/<OWNER>/shooter/total?style=flat-square&color=FF7043" alt="Total Downloads" />
  <img src="https://img.shields.io/github/watchers/<OWNER>/shooter?style=flat-square&color=42A5F5" alt="Watchers" />
</p>

### Contributors
<a href="https://github.com/<OWNER>/shooter/graphs/contributors">
  <img src="https://contrib.rocks/image?repo=<OWNER>/shooter" alt="Contributors" />
</a>

### ⭐ Star History Over Time
<a href="https://star-history.com/#<OWNER>/shooter&Date">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/svg?repos=<OWNER>/shooter&type=Date&theme=dark" />
    <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/svg?repos=<OWNER>/shooter&type=Date" />
    <img alt="Shooter Star History Chart" src="https://api.star-history.com/svg?repos=<OWNER>/shooter&type=Date" width="100%" />
  </picture>
</a>

---

## 🤝 Contributing

1. Fork the repository and create a feature branch: `git checkout -b feat/my-feature`
2. Restore `debug.keystore` from `debug.keystore.base64`
3. Make your changes and run `./gradlew :app:testDebugUnitTest :app:assembleDebug`
4. Open a Pull Request — GitHub Actions will automatically verify tests and build the Debug APK.

---

<div align="center">
  <sub>Built with ❤️ for mobile filmmakers, streamers & DSLR enthusiasts.</sub>
</div>
