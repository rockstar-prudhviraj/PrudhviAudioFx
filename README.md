<p align="center">
  <img src="docs/banner.svg" alt="PrudhviAudioFx Banner" width="100%" />
</p>

<p align="center">
  <a href="https://github.com/rockstar-prudhviraj/PrudhviAudioFx/releases/latest">
    <img src="https://img.shields.io/badge/Release-v1.3.1%20(Latest)-7C3AED?style=for-the-badge" alt="Latest Release v1.3.1" />
  </a>
  <img src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024--37)-059669?style=for-the-badge&logo=android&logoColor=white" alt="Android 7.0+" />
  <img src="https://img.shields.io/badge/Kotlin-2.2-6366F1?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-0284C7?style=for-the-badge" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Tests-22%2F22%20Passed-22C55E?style=for-the-badge" alt="22/22 Tests Passed" />
</p>

<p align="center">
  Universal Android audio effects, stem separation &amp; studio player built with Kotlin and Jetpack Compose.<br/>
  Works across <strong>all playing apps</strong> with Global Mix (Session 0), per-app hooks, <strong>Audio Focus</strong> (Music / Instruments / Voice), on-device <strong>UVR-MDX-NET AI Stems</strong>, <strong>Zero-Echo Studio Player</strong>, atomic <strong>WAV Export</strong>, and <strong>Anti-Crash Safe Mode</strong>.
</p>

<p align="center">
  <a href="https://github.com/rockstar-prudhviraj/PrudhviAudioFx/releases/download/v1.3.1/PrudhviAudioFx-v1.3.1-arm64-v8a.apk"><strong>⬇ Download v1.3.1 (arm64-v8a • 14.24 MB, Recommended)</strong></a>
  &nbsp;•&nbsp;
  <a href="https://github.com/rockstar-prudhviraj/PrudhviAudioFx/releases/latest">All Downloads (32-bit / Universal)</a>
  &nbsp;•&nbsp;
  <a href="#screenshots">Screenshots</a>
  &nbsp;•&nbsp;
  <a href="#whats-new-in-v131">What's New</a>
</p>

---

## Screenshots

<p align="center">
  <table>
    <tr>
      <th align="center">Modes &amp; Audio Focus</th>
      <th align="center">Mixer &amp; Reverb</th>
      <th align="center">Studio Player &amp; AI</th>
      <th align="center">Spatial 3D / 8D</th>
      <th align="center">System &amp; Watchdog</th>
    </tr>
    <tr>
      <td align="center"><img src="docs/screenshots/01-modes.png" alt="Modes Tab" width="170" /></td>
      <td align="center"><img src="docs/screenshots/02-mixer.png" alt="Mixer Tab" width="170" /></td>
      <td align="center"><img src="docs/screenshots/05-studio.png" alt="Studio Player Tab" width="170" /></td>
      <td align="center"><img src="docs/screenshots/03-spatial.png" alt="Spatial Tab" width="170" /></td>
      <td align="center"><img src="docs/screenshots/04-system.png" alt="System Tab" width="170" /></td>
    </tr>
  </table>
</p>

---

## What's New in v1.3.1

- **Hardened Stability & Anti-Crash Protection**
  - **Zero Telemetry & Faster Startup:** Removed ONNX Runtime's auto-merged `ai.onnxruntime.TelemetryInitializer` ContentProvider via `tools:node="remove"`, eliminating its startup `UnsatisfiedLinkError` warning and reducing cold launch time (`3.63s` → `2.05s` on emulator).
  - **Re-Entrancy-Safe Watchdog & Memory Trimming:** Added an `AtomicBoolean` re-entrancy guard in `CrashWatchdog` so secondary errors during crash cleanup can never loop; added `onTrimMemory(TRIM_MEMORY_BACKGROUND)` / `onLowMemory()` hooks in `OmniApplication` to automatically release idle AI sessions under RAM pressure.
  - **OOM, Disk-Space & Thermal Guards:** Lazy `isOrtAvailable()` check (no native ORT load on main thread), RAM headroom check before loading models, `OutOfMemoryError` recovery calling `releaseSession()`, free disk-space checks before downloading models (`120 MB`) or exporting WAVs (`needed + 4 MB`), and Android 10+ `PowerManager` thermal throttling (`THERMAL_STATUS_SEVERE` → `20s` cooldown fallback to STFT).
  - **True RMS Silence Fast-Path & Track-Switch Race Fix:** `LiveAiSeparator` skips buffering/inferring silence when audio is idle, and `StudioAudioPlayer` guards against stale `aiReady` flags when switching tracks during AI separation.
- **Audio Focus (Zero-Alloc Pure Kotlin STFT)**
  - Instant 4-mode switching: **Full Mix**, **Only Music** (softens vocals, widens music), **Only Instruments** (strong center vocal suppression, bass kept), and **Only Voice** (isolates center vocals, cuts sub-bass & side music).
  - Pure Kotlin 2048-pt Hann 75%-overlap STFT — no NDK/JNI crash risks, works across all Android ABIs (API 24+).
  - Accessible directly on the **Modes**, **Mixer**, and **Studio** tabs.
- **On-Device AI Stem Separation (UVR-MDX-NET)**
  - On-demand **66.8 MB** model download to private app storage (`filesDir/models/`) with SHA-256 verification and atomic rename (never bloated into the APK).
  - Pure Kotlin mixed-radix `6144`-pt FFT (`3 × 2048`) + ONNX Runtime (`1.32.0`) for offline track separation with **0 ms stem switching**.
  - Optional **Live AI Stems (Experimental)** toggle in **System** for live System Capture, porting all 5 Windows v1.2 streaming fixes (`0.74s` overlap-add, pre-buffer cushion, 4-ch locked zero-drift resampler, `2.0s` silence auto-flush, and silence fast-path + 3-strike `15s` cooldown fallback to STFT).
- **Zero-Echo Studio Player & Atomic WAV Export**
  - Play any local audio file (MP3, WAV, FLAC, M4A, OGG, OPUS) via Android SAF or audition immediately with the built-in **Demo Loop**.
  - Memory-bounded decoding (~64 MB PCM cap) and thread-safe playback lock prevent OOMs and audio glitches on low-RAM phones.
  - Export processed **16-bit stereo PCM WAV** files atomically to `Music/PrudhviAudioFx` (`MediaStore IS_PENDING` on Android 10+, temp-rename on Android 7–9).
- **90% Smaller Phone APKs (ABI Splits + Compression)**
  - Enabled `useLegacyPackaging = true` and ABI splits, cutting the recommended phone APK from `145 MB` down to **`14.24 MB`** (`arm64-v8a`) and **`13.01 MB`** (`armeabi-v7a`).

## Which APK Should I Download?

| APK | Size | Best For |
| --- | --- | --- |
| **`PrudhviAudioFx-v1.3.1-arm64-v8a.apk`** | **14.24 MB** | **Recommended** — almost all modern Android phones (64-bit ARM) |
| **`PrudhviAudioFx-v1.3.1-armeabi-v7a.apk`** | **13.01 MB** | Older 32-bit ARM Android phones |
| **`PrudhviAudioFx-v1.3.1-universal.apk`** | **57.34 MB** | Universal build (includes `x86_64` / `x86` for emulators & Chromebooks) |

Upgrades seamlessly in-place over `PrudhviAudioFx v1.0`, `v1.1`, `v1.2`, and `v1.3.0` (same signing certificate).

## Sound Modes (14 Presets)

| Category | Modes |
| --- | --- |
| **Vibes** | `Slowed + Reverb` (`0.84x`), `Ultra Slowed` (`0.74x`), `Nightcore` (`1.22x`), `Lo-Fi Chill` (`0.94x`), `Late Night` (`0.98x`) |
| **Spatial** | `Deep Reverb`, `8D Orbit`, `3D Theater` |
| **Genre** | `Bass Boost`, `Club Bass`, `Electronic`, `Acoustic` |
| **Essentials** | `Flat`, `Vocal Clear` |

## Permissions & Honest Android Notes

- `MODIFY_AUDIO_SETTINGS` — Attach EQ, Bass Boost, Virtualizer, Loudness, and `PresetReverb`.
- `FOREGROUND_SERVICE` (`mediaPlayback`, `mediaProjection`) — Keep the audio FX engine alive during playback.
- `POST_NOTIFICATIONS` — Persistent notification with Bypass/Stop controls (Android 13+).
- `RECORD_AUDIO` — Requested only when enabling System Capture (Android 10+).
- `INTERNET` — Used only if you tap **AI Separate** or enable **Live AI** to download the optional `66.8 MB` UVR-MDX-NET model once.

> **Honest Android Platform Notes:**
> - **DRM apps:** Third-party streaming apps that set `ALLOW_CAPTURE_BY_NONE` cannot be captured by any non-system Android app for Slowed/Pitch/8D/Audio Focus; native EQ, Bass, Loudness, 3D, and `PresetReverb` still run via Session `0` / app sessions.
> - **Live AI (`OFF` by default):** Live AI uses a `~11s` studio buffer and higher CPU/battery. Leave it off for instant low-latency STFT focus, or use **Studio Player → AI Separate** for highest offline stem quality.
> - **Optional AI model:** The `66.8 MB` UVR-MDX-NET model is downloaded on demand to keep the phone APK around `14 MB`.
> - **Physical device benchmarking:** Emulator tests verified launch, upgrades, WAV export, and Monkey stress stability, while real-device ONNX inference speed/thermal load and DRM app capture vary by physical phone hardware.

## Verification (v1.3.1)

- `:app:testDebugUnitTest` — **22 passed, 0 failed, 0 skipped** (STFT separation, odd/`NaN`/extreme-SR stress, 0-sample resampler drift, ring-buffer wraparound, `fft6144` exact bin & roundtrip, STFT/iSTFT chunk roundtrip, 7s RMS silence fast-path + fallback, WAV header/output, watchdog crash-loop recovery)
- `:app:lintDebug` — **0 errors, 0 fatal** (6 non-blocking warnings: 4 newer-version hints + 2 `UsableSpace` hints)
- `:app:assembleRelease` — **Succeeded** (R8 optimization + explicit keep rules + ABI splits; `TelemetryInitializer` confirmed absent from merged manifests)
- `apksigner verify` — **v2 = true, v3 = true** on all 3 signed APKs
- Live Emulator Smoke Test (**Android 17 / API 37**, signed R8 release APK): `2.05s` launch, seamless upgrade install, **300-event Monkey stress test** — **0 crashes, 0 ANRs, 0 `ORTTelemetry`, 0 `UnsatisfiedLinkError`, 0 `*:E` logs**

## Building from Source

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
```

- Requires Android Studio / JDK 11+ and Android SDK API 37 (`minSdk = 24`, `targetSdk = 37`).
- Note: GitHub releases are currently signed with a consistent local dev keystore for seamless in-place upgrades; for Google Play publishing, sign with a dedicated private release keystore.

---

<p align="center">
  Built with Kotlin &amp; Jetpack Compose by <a href="https://github.com/rockstar-prudhviraj">rockstar-prudhviraj</a>
</p>
