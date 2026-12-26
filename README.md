# Sound Studio for Android

Native **Kotlin + Jetpack Compose** companion to **Sound Studio (macOS)** — designed in an **iOS 27 Liquid Glass + Electric Lime** theme with **interactive rotary knobs**, **Spotify / Bluetooth speaker DSP**, and a built-in **8D + Ping-Pong Echo Studio Engine**!

## Features

- **Spotify & System Audio DSP (`AudioEffect` API)**
  - Automatically attaches to **Spotify's audio session** (with global output mix fallback)
  - **5-Band Graphic EQ**, **XBass Boost**, **3D Virtualizer**, **Loudness Enhancer**, and **Reverb / Echo Hall presets** (`Room`, `Club`, `Studio`, `Hall`, `Arena`, `Plate`)
  - Runs in the background via a lightweight **Foreground Service**
- **Bluetooth Speaker Control**
  - Detects paired speakers and highlights **boAt / Stone / Rockerz / Airdopes / PartyPal** devices
  - Media Volume slider, Bluetooth Settings shortcut, and **Play/Pause / Prev / Next** media keys
- **Full Custom 8D & Echo Studio (Local MP3/WAV/M4A + Test Beat)**
  - **Ping-Pong Stereo Echo / Delay** (60–1200 ms, feedback, mix, `L ⇄ R` bounce)
  - **8D Spatial Orbiting Audio** (equal-power 360° orbit + Haas ITD + front/back head-shadow + live **Orbit Radar**)
  - **Air / Harmonic Exciter**, **Karaoke Vocal Cut**, **Sub-Bass Mono Maker**, **Night Mode**, and soft-clip limiter
- **8 Built-in Presets:** `Liquid Lime`, `Bass Extreme`, `Concert Echo`, `8D Audio Orbit`, `Karaoke Mode`, `Night Vibe`, `Vocal Crystal`, `Flat / Pure`

## Download APK (Built Automatically in Cloud!)

No Android Studio needed! Go to the **Actions** tab → open the latest green **`Build Android APK`** run → download **`SoundStudio-Android-v1.0.0-APK`** → unzip & install on your Android phone (enable *Install unknown apps*).

## Note on Spotify DRM
Android's `AudioEffect` API works directly on **Spotify streaming** (`EQ`, `Bass Boost`, `Reverb`, `3D Virtualizer`, `Loudness`). Because Spotify blocks raw PCM capture on Android, custom **Ping-Pong Echo, 8D Orbit, Exciter & Karaoke** run in the built-in **Local Song / Test Beat Studio**.
