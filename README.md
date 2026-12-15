# Prism Cascade

A 16-bit isometric kinetic arcade game for Android (and RoboVM iOS ready) built with **libGDX 1.14.2** and **Kotlin**.

## Screenshots

| Gameplay | Title | Sphere Hangar | Course Select | Settings |
|---|---|---|---|---|
| ![Gameplay](docs/store-assets/phone_01_gameplay.png) | ![Title](docs/store-assets/phone_02_title.png) | ![Sphere Hangar](docs/store-assets/phone_03_sphere_hangar.png) | ![Course Select](docs/store-assets/phone_04_course_select.png) | ![Settings](docs/store-assets/phone_05_settings.png) |

## Features

- **Six Isometric Heightmap Courses:** Cascade through **Sunlit Courtyard**, **Cobalt Switchbacks**, **Frostfang Viaduct**, **Skyforge Catwalks**, **Mire & Magnetics**, and **Prism Citadel** with continuous sloped ramps, banked turns, chunk-cached directional shading, and live plumb-line drop shadows.
- **Tactile Touch, Stick & Tilt Controls:** Relative Touch Trackball (primary), Floating Virtual Stick, and optional Tilt mode with 1-tap `RECALIBRATE`, paired with a `PULSE` button (ground electromagnetic brake/edge-grip and moving micro-hop) and Left-Handed HUD support.
- **Three Offline Modes:** **Arcade Gauntlet** (6-course run with carrying Time Bank), **Course Time-Trial** (1-3 Star Par times and Personal Best split deltas), and **Practice Mode** (infinite clock and instant checkpoint reset).
- **Four Unlockable Kinetic Spheres:** **Cobalt Core**, **Quartz Glider**, **Magnetite Heavy**, and **Aero Brass**, each with distinct acceleration, grip, ice traction, shatter ceiling, and Pulse cooldown profiles.
- **Five Hazard Types & Three Pickups:** Patrolling Steel Rams, Corrosive Slimes, Chaser Orbs, Gust Fans, and Crumbling Tiles / Moving Shuttles alongside Chrono Shards (`+3.0 s`), Shield Prisms, and Overdrive Rings.
- **100% Offline-First:** Zero `INTERNET` permission, zero telemetry, zero ads.

## Architecture

```text
prism-cascade/
├── core/        # JVM 11 libGDX core + pure-Kotlin sim/ (zero android.* or gdx.* in sim/)
├── app/         # Android launcher (JVM 17, minSdk 26, compileSdk/targetSdk 36, 16 KB ELF, R8)
└── ios/         # MobiVM / RoboVM 3.0.2 Universal iPhone + iPad launcher (JVM 11)
```

## Build & Verify

Requires JDK 17+ (e.g., Android Studio's bundled JBR) and Android SDK 36.

```bash
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
  ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
```

## License

MIT License - see [MIT](LICENSE) for details.
