<p align="center">
  <img src="docs/banner.svg" alt="PrudhviAudioFx Banner" width="100%" />
</p>

<p align="center">
  <a href="https://github.com/rockstar-prudhviraj/PrudhviAudioFx/releases/latest">
    <img src="https://img.shields.io/badge/Release-v1.3.2%20(Latest)-7C3AED?style=for-the-badge" alt="Latest Release v1.3.2" />
  </a>
  <img src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024--37)-059669?style=for-the-badge&logo=android&logoColor=white" alt="Android 7.0+" />
  <img src="https://img.shields.io/badge/Kotlin-2.2-6366F1?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-0284C7?style=for-the-badge" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Tests-23%2F23%20Passed-22C55E?style=for-the-badge" alt="23/23 Tests Passed" />
</p>

<p align="center">
  Universal Android audio effects, stem separation &amp; studio player built with Kotlin and Jetpack Compose.<br/>
  Works across <strong>all playing apps</strong> with Global Mix (Session 0), per-app hooks, <strong>Audio Focus</strong> (Music / Instruments / Voice), on-device <strong>UVR-MDX-NET AI Stems</strong>, <strong>Zero-Echo Studio Player</strong>, atomic <strong>WAV Export</strong>, <strong>Minimize / Resize / Close Window Controls</strong>, and <strong>Anti-Crash Safe Mode</strong>.
</p>

<p align="center">
  <a href="https://github.com/rockstar-prudhviraj/PrudhviAudioFx/releases/download/v1.3.2/PrudhviAudioFx-v1.3.2-arm64-v8a.apk"><strong>⬇ Download v1.3.2 (arm64-v8a • 14.24 MB, Recommended)</strong></a>
  &nbsp;•&nbsp;
  <a href="https://github.com/rockstar-prudhviraj/PrudhviAudioFx/releases/latest">All Downloads (32-bit / Universal)</a>
  &nbsp;•&nbsp;
  <a href="#screenshots">Screenshots</a>
  &nbsp;•&nbsp;
  <a href="#whats-new-in-v132">What's New</a>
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

## What's New in v1.3.2

- **Window & Layout Controls (Minimize / Resize / Close)**
  - **Header Quick Controls:** Compact **Minimize** (`—`, sends app to background while audio FX keep running), **Resize Layout** (cycles **Compact / Standard / Expanded** density live), and **Stop & Close** (`✕`, cleanly stops the audio service, releases DSP/AI memory, removes notification, and closes the app).
  - **Multi-Window & Freeform Resizing:** Enabled `android:resizeableActivity="true"` and `configChanges` handling so split-screen, freeform desktop windows, foldables, and tablets resize smoothly without recreating the Activity or dropping state.
  - **Adaptive Layout (`BoxWithConstraints`):** Responsive width constraints & spacing across narrow phones, split-screen, tablets, and desktops — saved automatically across restarts.
  - **Dedicated System Controls Card:** Full **Window & Layout Controls** card in the **System** tab.
- **Hardened Stability & Anti-Crash Protection**
  - **Zero Telemetry & Faster Startup:** Removed ONNX Runtime's auto-merged `ai.onnxruntime.TelemetryInitializer` ContentProvider via `tools:node="remove"`, eliminating its startup `UnsatisfiedLinkError` warning (`ORTTelemetry`) and cutting emulator launch time down to **`~1.9s`**.
  - **Re-Entrancy-Safe Watchdog & Memory Trimming:** `AtomicBoolean` re-entrancy guard in `CrashWatchdog` + `onTrimMemory(TRIM_MEMORY_BACKGROUND)` / `onLowMemory()` hooks in `OmniApplication` to automatically release idle AI sessions under RAM pressure.
  - **OOM, Disk-Space & Thermal Guards:** Lazy `isOrtAvailable()`, RAM headroom checks, `OutOfMemoryError` recovery, free disk-space checks before model downloads (`120 MB`) or WAV exports (`needed + 4 MB`), and Android 10+ `PowerManager` thermal throttling (`THERMAL_STATUS_SEVERE` → `20s` cooldown fallback to STFT).
  - **True RMS Silence Fast-Path & Track-Switch Race Fix:** `LiveAiSeparator` skips buffering/inferring silence when idle, and `StudioAudioPlayer` guards against stale `aiReady` flags when switching tracks mid-separation.
- **Audio Focus, AI Stems, Studio Player & Atomic WAV Export**
  - Pure Kotlin 2048-pt Hann STFT (**Full Mix / Only Music / Only Instruments / Only Voice**), on-demand `66.8 MB` UVR-MDX-NET AI model with SHA-256 verification, optional **Live AI Stems (Experimental)**, zero-echo local Studio Player + Demo Loop, and atomic 16-bit WAV export to `Music/PrudhviAudioFx`.
- **90% Smaller Phone APKs (ABI Splits + Compression)**
  - Recommended phone APK is just **`14.24 MB`** (`arm64-v8a`) and **`13.02 MB`** (`armeabi-v7a`).

## Which APK Should I Download?

| APK | Size | Best For |
| --- | --- | --- |
| **`PrudhviAudioFx-v1.3.2-arm64-v8a.apk`** | **14.24 MB** | **Recommended** — almost all modern Android phones (64-bit ARM) |
| **`PrudhviAudioFx-v1.3.2-armeabi-v7a.apk`** | **13.02 MB** | Older 32-bit ARM Android phones |
| **`PrudhviAudioFx-v1.3.2-universal.apk`** | **57.35 MB** | Universal build (includes `x86_64` / `x86` for emulators & Chromebooks) |

Upgrades seamlessly in-place over `PrudhviAudioFx v1.0`, `v1.1`, `v1.2`, `v1.3.0`, and `v1.3.1` (same signing certificate).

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

## Verification (v1.3.2)

- `:app:testDebugUnitTest` — **23 passed, 0 failed, 0 skipped** (incl. `WindowScale` preservation & sanitize tests)
- `:app:lintDebug` — **0 errors, 0 fatal** (6 non-blocking warnings: 4 newer-version hints + 2 `UsableSpace` hints)
- `:app:assembleRelease` — **Succeeded** (R8 + ABI splits; `TelemetryInitializer` absent from merged manifests)
- `apksigner verify` — **v2 = true, v3 = true** on all 3 signed APKs
- Live Emulator Test (**Android 17 / API 37**, signed R8 release APK): **`1.91s` launch**, **Resize (`Standard → Expanded`) verified**, **Minimize verified** (FX service kept alive), **Window Controls card verified**, **Stop & Close verified** (service stopped cleanly), **250-event Monkey stress test** — **0 crashes, 0 ANRs, 0 `ORTTelemetry`, 0 `UnsatisfiedLinkError`, 0 `*:E` logs**

## Building from Source

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
```

- Requires Android Studio / JDK 11+ and Android SDK API 37 (`minSdk = 24`, `targetSdk = 37`).

---

<p align="center">
  Built with Kotlin &amp; Jetpack Compose by <a href="https://github.com/rockstar-prudhviraj">rockstar-prudhviraj</a>
</p>
