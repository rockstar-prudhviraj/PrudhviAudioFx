# prudhviaudiofx

Universal Android audio effects & equalizer app built with Kotlin and Jetpack Compose. Works across **all playing apps** via Global Mix (Session 0), per-app audio effect session hooks, and experimental playback-capture 8D spatial orbit.

## Features

- **All-App Audio FX (3 Routing Modes)**
  - **All Apps (Global)** *(default)* — Applies effects to all apps via Session `0` without double-processing, and automatically falls back to per-app sessions if a device rejects Session `0`.
  - **Per-App Auto** — Hooks each app's broadcast audio session (`OPEN_AUDIO_EFFECT_CONTROL_SESSION`) and falls back to Session `0` when idle.
  - **Global + Apps** — Attaches both Session `0` and individual app sessions for ROMs where specific players bypass Session `0`.
- **Equalizer, Bass Boost & Loudness** — Center-frequency-mapped Bass / Mid / Treble sliders, `BassBoost`, and `LoudnessEnhancer`.
- **3D Surround & Experimental 8D Spatial Orbit** — Native `Virtualizer` 3D Surround across all apps (no screen capture required), plus optional `AudioPlaybackCapture` 8D orbit mode matching `USAGE_MEDIA`, `USAGE_GAME`, and `USAGE_UNKNOWN`.
- **6 Built-in Presets** — Flat, Bass Boost, 8D Orbit, 3D Theater, Vocal, and Loud Club.
- **Persistent Settings** — Automatically saves and restores enabled state, preset, EQ/bass/loudness, 3D/8D settings, theme, and routing mode via `SharedPreferences`.
- **Notification Quick Controls & Audio Device Re-Sync** — Bypass/Enable and Stop actions directly in the persistent notification, plus `AudioDeviceCallback` auto-reconciliation when headphones/Bluetooth/USB outputs change.
- **System Equalizer Panel Integration** — Supports `DISPLAY_AUDIO_EFFECT_CONTROL_PANEL` so music apps can launch **prudhviaudiofx** directly as their equalizer.
- **5 Accent Themes & Sleep Timer** — Purple, Blue, Green, Sunset, and Slate themes, plus a sleep timer with live countdown.

## How to Install

Download `prudhviaudiofx-v1.1.apk` from the [Releases](../../releases) page on your Android phone (**Android 7.0 / API 24+**) and tap to install (allow *"Install unknown apps"* if prompted).

## Permissions & Android Notes

- `MODIFY_AUDIO_SETTINGS` — Attach audio effects (EQ, Bass Boost, Virtualizer, Loudness).
- `FOREGROUND_SERVICE` (`mediaPlayback`, `mediaProjection`) — Keep the audio FX engine alive while other apps play.
- `POST_NOTIFICATIONS` — Show the persistent notification with Bypass/Stop controls (Android 13+).
- `RECORD_AUDIO` — Requested only when you enable Experimental 8D System Capture.

> **Note:** On Android, `AudioPlaybackCapture` copies playback alongside the original stream (non-system apps cannot mute another app's audio) and may be blocked by apps with DRM or `ALLOW_CAPTURE_BY_NONE`. EQ, Bass Boost, Loudness, and native 3D Surround work via Session `0` / app sessions.

## Building from Source

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

- Requires Android Studio / JDK 11+ and Android SDK API 37 (`minSdk = 24`, `targetSdk = 37`).
