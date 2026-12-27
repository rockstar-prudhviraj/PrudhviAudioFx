<p align="center">
  <img src="docs/banner.svg" alt="PrudhviAudioFx Banner" width="100%" />
</p>

<p align="center">
  <a href="https://github.com/rockstar-prudhviraj/PrudhviAudioFx/releases/latest">
    <img src="https://img.shields.io/badge/Release-v1.3.3%20(Latest)-7C3AED?style=for-the-badge" alt="Latest Release v1.3.3" />
  </a>
  <img src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024--37)-059669?style=for-the-badge&logo=android&logoColor=white" alt="Android 7.0+" />
  <img src="https://img.shields.io/badge/Kotlin-2.2-6366F1?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-0284C7?style=for-the-badge" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Tests-24%2F24%20Passed-22C55E?style=for-the-badge" alt="24/24 Tests Passed" />
</p>

<p align="center">
  Universal Android audio effects, stem separation &amp; studio player built with Kotlin and Jetpack Compose.<br/>
  Works across <strong>all playing apps</strong> with Global Mix (Session 0), per-app hooks, <strong>Audio Focus</strong> (Music / Instruments / Voice), on-device <strong>UVR-MDX-NET AI Stems</strong>, <strong>Zero-Echo Studio Player</strong>, atomic <strong>WAV Export</strong>, <strong>Minimize / Resize / Close Window Controls</strong>, and <strong>Anti-Crash Safe Mode</strong>.
</p>

<p align="center">
  <a href="https://github.com/rockstar-prudhviraj/PrudhviAudioFx/releases/download/v1.3.3/PrudhviAudioFx-v1.3.3-arm64-v8a.apk"><strong>⬇ Download v1.3.3 (arm64-v8a • 14.25 MB, Recommended)</strong></a>
  &nbsp;•&nbsp;
  <a href="https://github.com/rockstar-prudhviraj/PrudhviAudioFx/releases/latest">All Downloads (32-bit / Universal)</a>
  &nbsp;•&nbsp;
  <a href="#screenshots">Screenshots</a>
  &nbsp;•&nbsp;
  <a href="#whats-new-in-v133">What's New</a>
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

## What's New in v1.3.3

- **Long-Term Stability & Zero-Crash Audit (6 Latent Bugs Fixed)**
  - **Bounded `CrashWatchdog` Tail Rotation:** Replaced full-file `readText()` with a bounded `RandomAccessFile` tail read (`MAX_LOG_BYTES / 2`) so crash logging never spikes RAM even after months of uptime.
  - **Android 14+ `MediaProjection` Foreground Demotion:** Automatically calls `startForegroundCompat(includeMediaProjection = false)` on the main handler whenever capture drops (`!active && projectionPromoted`), preventing `SecurityException` storms after OS projection revocation.
  - **Stereo Frame-Alignment & Lock Safety (`UniversalDspManager`):** Enforced even sample counts (`read and 1.inv()`) on HAL reads so odd reads can never swap Left/Right channels, and guarded `sleepJob` with `sleepLock` across `startSleepTimer` and `releaseAll`.
  - **Live AI Thermal IPC Throttling & Bounds (`LiveAiSeparator`):** Cached `PowerManager` and throttled `currentThermalStatus` Binder calls to every `2s` (eliminating 20–40 IPCs/sec jitter on the real-time audio thread), validated `instL`/`instR` chunk lengths, and reset stale buffers on 3-strike worker cooldown.
  - **Hardened Decoder, ONNX Tensor & OOM Recovery:** Added null/bounds guards in `AiStemSeparator` (`as? OnnxTensor`, `remaining()`), `StudioAudioPlayer` (input/output buffer guards, `ENCODING_PCM_FLOAT` + `ENCODING_PCM_16BIT`, `MAX_DECODE_STALLS = 500`, cancel checks, `OutOfMemoryError` recovery), and idle cache trimming via `OmniApplication` `onTrimMemory(TRIM_MEMORY_BACKGROUND)` / `onLowMemory()`.
- **Window & Layout Controls (Minimize / Resize / Close)**
  - **Header Quick Controls:** Compact **Minimize** (`—`, keeps FX alive in background), **Resize Layout** (cycles **Compact / Standard / Expanded** density live), and **Stop & Close** (`✕`, stops service, frees DSP/AI memory, removes notification, and closes cleanly).
  - **Multi-Window & Freeform Resizing:** `android:resizeableActivity="true"`, `configChanges`, responsive `BoxWithConstraints` layouts, and dedicated **Window & Layout Controls** card in the **System** tab.
- **Audio Focus, AI Stems, Studio Player & Atomic WAV Export**
  - Pure Kotlin 2048-pt Hann STFT (**Full Mix / Only Music / Only Instruments / Only Voice**), on-demand `66.8 MB` UVR-MDX-NET AI model with SHA-256 verification, optional **Live AI Stems (Experimental)**, zero-echo local Studio Player + Demo Loop, and atomic 16-bit WAV export to `Music/PrudhviAudioFx`.
- **90% Smaller Phone APKs (ABI Splits + Compression)**
  - Recommended phone APK is just **`14.25 MB`** (`arm64-v8a`) and **`13.03 MB`** (`armeabi-v7a`), with ONNX `TelemetryInitializer` removed for zero telemetry and faster startup.

## Which APK Should I Download?

| APK | Size | Best For |
| --- | --- | --- |
| **`PrudhviAudioFx-v1.3.3-arm64-v8a.apk`** | **14.25 MB** | **Recommended** — almost all modern Android phones (64-bit ARM) |
| **`PrudhviAudioFx-v1.3.3-armeabi-v7a.apk`** | **13.03 MB** | Older 32-bit ARM Android phones |
| **`PrudhviAudioFx-v1.3.3-universal.apk`** | **57.36 MB** | Universal build (includes `x86_64` / `x86` for emulators & Chromebooks) |

Upgrades seamlessly in-place over `PrudhviAudioFx v1.0` through `v1.3.2` (same signing certificate).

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
> - **Live AI (`OFF` by default):** Uses a `~11s` studio buffer and higher CPU/battery. Leave it off for instant low-latency STFT focus, or use **Studio Player → AI Separate** for highest offline stem quality.
> - **Optional AI model:** The `66.8 MB` UVR-MDX-NET model downloads on demand to keep the phone APK around `14 MB`.
> - **Signing keystore:** GitHub APKs are signed with a consistent local dev keystore for seamless in-place upgrades; for Google Play publishing, sign with a dedicated private release keystore.

## Verification (v1.3.3)

- `:app:testDebugUnitTest` — **24 passed, 0 failed, 0 skipped** (incl. 400-buffer long-term DSP soak with extreme modes, NaN/Inf, odd lengths + `WindowScale` tests)
- `:app:lintDebug` — **0 errors, 0 fatal**
- `:app:assembleRelease` — **Succeeded** (R8 + ABI splits; `TelemetryInitializer` absent from merged manifests)
- `apksigner verify` — **v2 = true, v3 = true** on all 3 signed APKs (same cert SHA-256 `c3937ac6...`)

## Building from Source

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
```

- Requires Android Studio / JDK 11+ and Android SDK API 37 (`minSdk = 24`, `targetSdk = 37`).

---

<p align="center">
  Built with Kotlin &amp; Jetpack Compose by <a href="https://github.com/rockstar-prudhviraj">rockstar-prudhviraj</a>
</p>
