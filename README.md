<p align="center">
  <img src="docs/banner.svg" alt="PrudhviAudioFx Banner" width="100%" />
</p>

<p align="center">
  <a href="https://github.com/rockstar-prudhviraj/PrudhviAudioFx/releases/latest">
    <img src="https://img.shields.io/badge/Release-v1.2%20(Final)-7C3AED?style=for-the-badge" alt="Latest Release v1.2" />
  </a>
  <img src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024--37)-059669?style=for-the-badge&logo=android&logoColor=white" alt="Android 7.0+" />
  <img src="https://img.shields.io/badge/Kotlin-2.2-6366F1?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-0284C7?style=for-the-badge" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Tests-11%2F11%20Passed-22C55E?style=for-the-badge" alt="11/11 Tests Passed" />
</p>

<p align="center">
  Universal Android audio effects &amp; equalizer app built with Kotlin and Jetpack Compose.<br/>
  Works across <strong>all playing apps</strong> with Global Mix (Session 0), per-app session hooks, native <code>PresetReverb</code>, and real-time playback-capture DSP (<strong>Slowed + Reverb</strong>, <strong>Nightcore</strong>, <strong>8D Orbit</strong>).
</p>

<p align="center">
  <a href="https://github.com/rockstar-prudhviraj/PrudhviAudioFx/releases/download/v1.2.0/PrudhviAudioFx-v1.2.apk"><strong>⬇ Download PrudhviAudioFx-v1.2.apk</strong></a>
  &nbsp;•&nbsp;
  <a href="#screenshots">Screenshots</a>
  &nbsp;•&nbsp;
  <a href="#sound-modes">14 Sound Modes</a>
  &nbsp;•&nbsp;
  <a href="#whats-new-in-v12-final">What's New in v1.2</a>
  &nbsp;•&nbsp;
  <a href="#building-from-source">Build</a>
</p>

---

## Screenshots

<p align="center">
  <table>
    <tr>
      <th align="center">Modes</th>
      <th align="center">Mixer &amp; Reverb</th>
      <th align="center">Spatial 3D / 8D</th>
      <th align="center">System &amp; Themes</th>
    </tr>
    <tr>
      <td align="center"><img src="docs/screenshots/01-modes.png" alt="Modes Tab" width="210" /></td>
      <td align="center"><img src="docs/screenshots/02-mixer.png" alt="Mixer Tab" width="210" /></td>
      <td align="center"><img src="docs/screenshots/03-spatial.png" alt="Spatial Tab" width="210" /></td>
      <td align="center"><img src="docs/screenshots/04-system.png" alt="System Tab" width="210" /></td>
    </tr>
  </table>
</p>

---

## What's New in v1.2 (Final)

- **Production Stability & Crash-Proofing**
  - Thread-safe DSP locking (`dspLock` & `captureLock`) and dead `AudioEffect` auto-recovery (1.5s cooldown) after Bluetooth handoffs or `audioserver` restarts.
  - Full `try/catch/finally` guards around `MediaProjection`, `AudioRecord`, and `AudioTrack`, proper `maxOf(AudioRecord, AudioTrack)` buffer sizing, and CPU busy-wait protection.
  - `CoroutineExceptionHandler` on the service scope, bounded session queues (max 32), and zero unnecessary background foreground-service starts (prevents Android 12+ `ForegroundServiceStartNotAllowedException` & 5s ANR risks).
  - Debounced `SharedPreferences` saves (prevents `QueuedWork` ANRs), plus type-safe and `NaN`/`Infinity`-proof persistence and state sanitization.
  - Explicit R8 keep rules (`app/src/main/keepRules/rules.keep`) for entry points and persisted enums, guarded permission/capture intents, and dynamic version display.
  - Custom monochrome equalizer status-bar icon (`ic_stat_audiofx`) with `ONLY_ALERT_ONCE` notification updates.

## Sound Modes

14 curated modes organized across 4 categories (`All`, `Vibes`, `Spatial`, `Genre`, `Essentials`):

| Category | Modes |
| --- | --- |
| **Vibes** | `Slowed + Reverb` (`0.84x`), `Ultra Slowed` (`0.74x`), `Nightcore` (`1.22x`), `Lo-Fi Chill` (`0.94x`), `Late Night` (`0.98x`) |
| **Spatial** | `Deep Reverb`, `8D Orbit`, `3D Theater` |
| **Genre** | `Bass Boost`, `Club Bass`, `Electronic`, `Acoustic` |
| **Essentials** | `Flat`, `Vocal Clear` |

## Key Features

- **All-App Audio FX (3 Routing Modes)**
  - **All Apps (Global)** *(default)* — Applies FX to all apps via Session `0` without double-processing; auto-falls back to per-app sessions if a device rejects Session `0`.
  - **Per-App Auto** — Hooks each app's broadcast audio session (`OPEN_AUDIO_EFFECT_CONTROL_SESSION`) and falls back to Session `0` when idle.
  - **Global + Apps** — Attaches both Session `0` and individual app sessions for ROMs where specific players bypass Session `0`.
- **Obsidian Studio UI (4 Tabs)**
  - **Modes** — Ambient glowing header, circular master power button, live animated spectrum hero card, metric pills (`BASS`, `REVERB`, `SPEED`, `3D`), 1-tap Capture prompt, category chips, and 2-column preset cards.
  - **Mixer** — Live Bezier frequency-response EQ curve, Bass / Mid / Treble / Loudness sliders with Reset, Reverb Room (`Room`, `Hall`, `Cathedral`, `Plate`) & Mix controls, and Speed/Pitch presets (`0.75x`, `0.85x`, `1.0x`, `1.15x`, `1.25x`).
  - **Spatial** — Animated 3D/8D soundstage radar visualizer, stereo width & orbit speed sliders, and System Capture Engine controls.
  - **System** — Routing mode cards, 5 gradient accent themes (`Violet`, `Cyan`, `Emerald`, `Sunset`, `Titanium`), and Sleep Timer with quick chips & live `MM:SS` countdown.
- **Persistent Settings & Quick Controls** — Restores all settings via `SharedPreferences`, shows the active preset with Bypass/Stop actions in the notification, auto-resyncs on headphone/Bluetooth output changes, and registers for `DISPLAY_AUDIO_EFFECT_CONTROL_PANEL`.

## How to Install

1. Download **`PrudhviAudioFx-v1.2.apk`** from the [Releases](https://github.com/rockstar-prudhviraj/PrudhviAudioFx/releases/latest) page on your Android phone (**Android 7.0 / API 24+**).
2. Tap the APK to install (allow *"Install unknown apps"* if prompted).
3. Upgrades cleanly over `PrudhviAudioFx v1.0` and `v1.1`. *(If you had the older `com.omninewaudiofx.app` package installed, uninstall it first.)*

## Permissions & Android Notes

- `MODIFY_AUDIO_SETTINGS` — Attach audio effects (EQ, Bass Boost, Virtualizer, Loudness, `PresetReverb`).
- `FOREGROUND_SERVICE` (`mediaPlayback`, `mediaProjection`) — Keep the audio FX engine alive while other apps play.
- `POST_NOTIFICATIONS` — Show the persistent notification with Bypass/Stop controls (Android 13+).
- `RECORD_AUDIO` — Requested only when you enable Experimental System Capture.

> **Note:** On Android, non-system apps cannot mute or directly slow another app's original audio stream. Native EQ, Bass Boost, Loudness, 3D Surround, and `PresetReverb` work directly across all apps via Session `0` / app sessions. Enable **System Capture** (Android 10+) for real-time **Slowed/Pitch** shifting, lush 4-comb stereo reverb mix, and **8D** orbiting (may be blocked by apps with DRM / `ALLOW_CAPTURE_BY_NONE`).

## Verification (v1.2)

- `:app:testDebugUnitTest` — **11 passed, 0 failed, 0 skipped** (includes `NaN`/`Infinity`, extreme sample-rate, full-scale amplitude, and edge-length stress tests)
- `:app:assembleRelease` — **Succeeded** (R8 enabled with explicit keep rules)
- `:app:lintDebug` — **0 errors**
- `apksigner verify` — **v2 = true, v3 = true** (v1 skipped for `minSdk = 24`)
- Live Emulator Stability Soak Test (**Android 17 / API 37**): upgrade install, malformed/valid external broadcasts, `DISPLAY_AUDIO_EFFECT_CONTROL_PANEL`, **200-event Monkey stress test**, force-stop & relaunch — **0 crashes, 0 ANRs, 0 fatal errors**

## Building from Source

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

- Requires Android Studio / JDK 11+ and Android SDK API 37 (`minSdk = 24`, `targetSdk = 37`).
- For Google Play publishing, sign the release APK/AAB with your own private release keystore.

---

<p align="center">
  Built with Kotlin &amp; Jetpack Compose by <a href="https://github.com/rockstar-prudhviraj">rockstar-prudhviraj</a>
</p>
