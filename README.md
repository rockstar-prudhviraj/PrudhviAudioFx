# PrudhviAudioFx

Universal Android audio effects & equalizer app built with Kotlin and Jetpack Compose. Works across **all playing apps** via Global Mix (Session 0), per-app audio effect session hooks, and experimental playback-capture DSP (Slowed + Reverb, Pitch Shift, Studio Comb Reverb, and 8D Orbit).

## What's New in v1.2 (Final Hardened Release)

- **Production Stability & Crash-Proofing**
  - Thread-safe DSP locking (`dspLock` & `captureLock`) and dead `AudioEffect` auto-recovery after Bluetooth handoffs or `audioserver` restarts.
  - Full `MediaProjection` / `AudioRecord` / `AudioTrack` exception handling, proper `max(AudioRecord, AudioTrack)` buffer sizing, and CPU busy-wait protection.
  - `CoroutineExceptionHandler` on the service scope, bounded session queues (max 32), and zero unnecessary background foreground-service starts.
  - Debounced `SharedPreferences` saves (prevents `QueuedWork` ANRs), plus type-safe and `NaN`/`Infinity`-proof loading & state sanitization.
  - Explicit R8 keep rules for entry points and enums, safe `ActivityNotFoundException` handling, and dynamic app version display.
  - Custom monochrome equalizer status-bar icon (`ic_stat_audiofx`).

## Included from v1.1

- **14 Curated Audio Modes across 4 Categories** (`All`, `Vibes`, `Spatial`, `Genre`, `Essentials`):
  - **Vibes:** Slowed + Reverb (`0.84x`), Ultra Slowed (`0.74x`), Nightcore (`1.22x`), Lo-Fi Chill (`0.94x`), Late Night (`0.98x`)
  - **Spatial:** Deep Reverb, 8D Orbit, 3D Theater
  - **Genre:** Bass Boost, Club Bass, Electronic, Acoustic
  - **Essentials:** Flat, Vocal Clear
- **Native Reverb + Real-Time Slowed / Speed Engine:**
  - Native `PresetReverb` (`Room`, `Hall`, `Cathedral`, `Plate`) works across all apps via Session `0` / app sessions.
  - Real-time Hann-windowed pitch/speed shifter (`0.65x–1.35x`) and damped 4-comb stereo reverb inside System Capture (Android 10+).
- **All-New Obsidian Studio UI (4 Tabs):**
  - **Modes** — Animated spectrum visualizer hero card, ambient theme glow, glowing master power button, category pills, and 2-column preset cards.
  - **Mixer** — Live Bezier frequency-response EQ curve, Bass/Mid/Treble/Loudness sliders, Reverb Room + Mix controls, and Speed/Pitch presets.
  - **Spatial** — Animated 3D/8D radar soundstage visualizer, stereo width & orbit speed sliders, and System Capture Engine controls.
  - **System** — Routing mode selector, 5 dual-stop gradient accent themes (`Violet`, `Cyan`, `Emerald`, `Sunset`, `Titanium`), and Sleep Timer with live countdown.

## Features

- **All-App Audio FX (3 Routing Modes)**
  - **All Apps (Global)** *(default)* — Applies effects to all apps via Session `0` without double-processing, and automatically falls back to per-app sessions if a device rejects Session `0`.
  - **Per-App Auto** — Hooks each app's broadcast audio session (`OPEN_AUDIO_EFFECT_CONTROL_SESSION`) and falls back to Session `0` when idle.
  - **Global + Apps** — Attaches both Session `0` and individual app sessions for ROMs where specific players bypass Session `0`.
- **Persistent Settings** — Saves and restores enabled state, preset, EQ/bass/loudness, reverb room & mix, speed/pitch, 3D/8D settings, theme, and routing mode via `SharedPreferences`.
- **Notification Quick Controls & Audio Device Re-Sync** — Bypass/Enable and Stop actions directly in the persistent notification, live active preset name, plus `AudioDeviceCallback` auto-reconciliation when headphones/Bluetooth/USB outputs change.
- **System Equalizer Panel Integration** — Supports `DISPLAY_AUDIO_EFFECT_CONTROL_PANEL` so music apps can launch **PrudhviAudioFx** directly as their equalizer.

## How to Install

Download `PrudhviAudioFx-v1.2.apk` from the [Releases](../../releases) page on your Android phone (**Android 7.0 / API 24+**) and tap to install (allow *"Install unknown apps"* if prompted).

## Permissions & Android Notes

- `MODIFY_AUDIO_SETTINGS` — Attach audio effects (EQ, Bass Boost, Virtualizer, Loudness, PresetReverb).
- `FOREGROUND_SERVICE` (`mediaPlayback`, `mediaProjection`) — Keep the audio FX engine alive while other apps play.
- `POST_NOTIFICATIONS` — Show the persistent notification with Bypass/Stop controls (Android 13+).
- `RECORD_AUDIO` — Requested only when you enable Experimental System Capture.

> **Note:** On Android, `AudioPlaybackCapture` copies playback alongside the original stream (non-system apps cannot mute or slow another app's original audio stream directly) and may be blocked by apps with DRM or `ALLOW_CAPTURE_BY_NONE`. Native EQ, Bass Boost, Loudness, 3D Surround, and `PresetReverb` work directly via Session `0` / app sessions.

## Building from Source

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

- Requires Android Studio / JDK 11+ and Android SDK API 37 (`minSdk = 24`, `targetSdk = 37`).
