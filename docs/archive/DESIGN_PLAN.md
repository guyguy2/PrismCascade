# Prism Cascade - 16-Bit Marble Madness Spiritual Successor Design & Implementation Plan

## 1. Research Summary & Mobile Adaptation (*Marble Madness*, 1984 Atari Games)

### 1.1 Historical Overview & Core Design Pillars
*Marble Madness* (1984), designed by **Mark Cerny** at age 18 and published by **Atari Games**, broke technical and mechanical ground as Atari's first title on **Atari System 1**, the first Atari arcade game programmed in **C**, and an early pioneer of stereo FM arcade audio (YM2151):
- **Escher-Inspired Isometric Heightmap Engine:** Rather than hand-drawing every pixel of its surreal floating arenas, Cerny defined each course as a continuous **2D elevation heightmap array**. A bespoke ray-tracing/shading pass computed directional shadows, bevel lighting, and crisp spatial anti-aliasing directly from elevation gradients.
- **Tactile Trackball Momentum:** Deliberately paired with an arcade **trackball** instead of an 8-way joystick, the game rewarded fluid analog spin-ups and punished over-commitment. Gentle nudges feathered along razor-thin catwalks; frantic spins flung the marble off high embankments.
- **Six Sequential Courses Against an Aggregate Time Bank:** Players raced sequentially through six escalating obstacle courses (**Practice**, **Beginner**, **Intermediate**, **Aerial**, **Silly**, and **Ultimate**), banking unused seconds from earlier finishes into the tight clocks of later gauntlets.
- **Signature Obstacles & Hostile Entities:**
  1. **Surface Physics & Elevation Hazards:** Steep chutes, banked wave-crests, low-traction ice plains, high-drag mud basins, vacuum/funnel chutes, disappearing tiles, spring launchers/catapults, and lethal **drop-shatter** falls onto flat stone.
  2. **Distinct Antagonists:** The bouncing rival **Steelie** marble, slithering **Marble Muncher** predators, corrosive **Acid Pools**, oscillating **Hammers/Pistons**, and the harassing **Black Marble**.

### 1.2 Mobile Touch UX Friction Points & Concrete Solutions

| Mobile UX Friction Point | Classic Failure Mode on Touchscreens | Prism Cascade Mobile Solution |
|---|---|---|
| **Emulating a Physical Trackball on Glass** | Virtual D-pads flatten analog inertia into 8-way stiffness, while raw position-mapped dragging snaps the ball unpredictably when thumbs lift and reset. | **Relative Touch Trackball (Primary):** Dragging anywhere in the steering zone converts finger velocity `(dx, dy)` into continuous trackball spin impulse with a `2.5 u` micro-jitter deadzone, tunable `0.6x..1.8x` sensitivity, and natural momentum preservation on finger lift. |
| **Finger Occlusion Over Narrow Bridges** | Pushing directly on top of the marble hides slopes, slimes, and ledges underneath the player's thumb. | **Portrait Orientation (`540 x 960`) + Lower Steering Zone:** The marble stays in the upper `60%` of the screen with velocity-biased forward lookahead while the player steers comfortably in the lower third (`y = 0..340`) without ever touching the avatar. |
| **Blind Isometric Depth & Jump Landings** | Pure 2D isometric art makes airborne height and edge alignment ambiguous, causing unfair abyss falls and accidental drop-shatters. | **Directional Bevel Shading + Live Plumb-Line Shadow:** Every isometric tile computes top/left/right directional light values, and airborne spheres project a scaled **ground-contact shadow + thin vertical plumb tick** onto the exact tile surface `(wx, wy, surfaceZ)` directly underneath. |
| **Posture-Locked Tilt Controls** | Raw accelerometer steering forces players to hold the phone perfectly flat and drifts whenever they shift posture. | **Optional Tilt Mode + 1-Tap `RECALIBRATE`:** Tilt steering reads device pitch/roll relative to a stored neutral quaternion/vector, applies a `6 deg` deadzone and `26 deg` full-scale clamp, and exposes an instant `>= 48 u` **`RECALIBRATE`** pill directly in the HUD/pause bar. |
| **Quarter-Muncher Restarts** | Classic 90-second arcade runs end abruptly on one tough jump in Course 4 or 5 before players can learn the line. | **3 Offline Modes:** **Arcade Gauntlet** (classic 6-course time-bank run), **Course Time-Trial** (practice any unlocked course for Par medals & personal best splits), and **Practice Mode** (no timer, instant checkpoint replay). |

---

## 2. Project Identity, Original Twists & Toolchain

### 2.1 Finalized Project Identity
- **Title:** **Prism Cascade**
- **Repository Directory:** `/Users/guy/dev/android/games/prism-cascade/`
- **Package ID / Bundle ID:** `com.happypuppy.prismcascade` (`cicd/apps.json` alias: `prismcascade`; zero underscores for Apple `CFBundleIdentifier` compliance)
- **Engine & Language:** libGDX `1.14.2` (Kotlin)
- **Cross-Platform Target:** Android (`:app`) + iOS Universal (`:ios`, MobiVM `3.0.2`) sharing `:core` (`libGDX` + pure-Kotlin `sim/`).
- **Orientation:** Portrait (`portrait` on phones, `portrait` / `portraitUpsideDown` on iPad) using `ExtendViewport(540f, 960f)` (Y-up virtual units).
  - *Why Portrait:* Isometric courses cascade diagonally top-to-bottom (`wx + wy` increasing). A `540 x 960` portrait frame maximizes **forward vertical lookahead** down steep plunges and gives thumbs a spacious unobstructed steering pad at the bottom of the screen.

### 2.2 Original Spiritual-Successor Twists (Beyond a Clone)
1. **Four Selectable Kinetic Spheres (Unlockable via Campaign Stars, Zero Monetization):**
   Each sphere features a distinct 16-bit sprite, color + specular pattern, and physics tuning profile:
   - **Cobalt Core** *(Starter - Balanced)*: `1.00x` accel, `1.00x` grip, `12.5 wu/s` shatter ceiling, `1.4 s` Pulse cooldown.
   - **Quartz Glider** *(Unlock: 4 Stars - Agile)*: `1.15x` accel & air steer, `14.4 wu/s` shatter ceiling, lighter `0.85x` knockback resistance against Steel Rams.
   - **Magnetite Heavy** *(Unlock: 8 Stars - Bruiser)*: `1.25x` knockback vs Steel Rams & Chasers, `1.30x` ice traction, `0.90x` top speed on uphill ramps.
   - **Aero Brass** *(Unlock: 12 Stars - Precision)*: `1.25x` cornering brake damping, `1.0 s` Pulse cooldown, ideal for Course Time-Trial golds.
2. **Active `PULSE` Ability (Mag-Brake + Micro-Hop):**
   - Dedicated `>= 64 u` **`PULSE`** button (bottom-right by default, swappable to bottom-left via **"Left-Handed HUD"** in Settings).
   - **Grounded Tap:** Triggers a `0.25 s` **Electromagnetic Edge-Grip & Brake Pulse** (doubles ground damping and resists gust wind) to stick razor-thin bridge turns.
   - **Moving / Timed Tap (or Ramp Lip):** Adds a crisp **Micro-Hop (`vz = +5.8 wu/s`)** capped by a `1.4 s` cooldown (shown via a radial progress ring), letting skilled players hop thin Slime ribbons or clear low conveyor curbs without bypassing major course architecture.
3. **In-Course Tactical Pickups (Risk-Reward Side Ledges):**
   - **Chrono Shard:** Adds **`+3.0 s`** directly to the live Time Bank (placed on high-risk outer ledges and bypass catwalks).
   - **Shield Prism:** Absorbs **1** Slime contact or Steel Ram hit (grants `0.8 s` invulnerability shimmer + knockback bounce instead of shattering).
   - **Overdrive Ring:** Grants **`1.8 s`** of magnetic slope-lock + `+25%` boost acceleration for dramatic shortcut runs.
4. **Three Distinct Offline Modes (Zero `INTERNET` Permission):**
   - **Arcade Gauntlet:** Sequential 6-course run with carrying Time Bank, 1-3 Star ratings per course, and final Time-to-Score bonus (`250 pts / remaining sec`).
   - **Course Time-Trial:** Replay any unlocked course individually against Gold / Silver / Bronze **Par Times** and your **Personal Best Split Delta** (`-0.42 s` green / `+0.65 s` rose).
   - **Practice Mode:** Infinite clock, instant 1-tap reset to current checkpoint, ideal for mastering Aerial catwalks and Citadel switchbacks.

### 2.3 Cross-Platform Toolchain & Workspace Contracts (`:core`, `:app`, `:ios`)
Follow `/Users/guy/dev/android/games/AGENTS.md`, `/Users/guy/dev/android/games/common_ui/STANDARDS.md`, `/Users/guy/dev/android/games/common_ui/libgdx/LIBGDX_GUIDE.md`, and `/Users/guy/dev/android/android-hub/docs/IOS_STRATEGY.md` (Section 3.2):
- **`:core` (`java-library` + `org.jetbrains.kotlin.jvm`, JVM 11 bytecode target for RoboVM AOT safety):**
  - `sim/` package contains **zero `android.*`, zero `androidx.*`, and zero `com.badlogic.gdx.*` imports** so `./gradlew :core:test` runs deterministically in `< 1 s`.
  - Rendering, input, audio, and Option A UI layers in `:core` contain zero `android.*` or `BuildConfig` references and receive device capabilities through `PlatformBridge` injected into `PrismCascadeGdxGame`.
- **`:app` (`com.android.application`, JVM 17, Gradle `9.9.2`, AGP `9.5.2`):**
  - `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`, `abiFilters += listOf("arm64-v8a", "x86_64")`, `:app:copyAndroidNatives` + `useLegacyPackaging = false` for 16 KB ELF page alignment.
  - Minimal JNI-only `proguard-rules.pro` (`isMinifyEnabled = true`, `isShrinkResources = true`, `ndk.debugSymbolLevel = "SYMBOL_TABLE"`, R8 `noOptimizationPercentage < 15%` and `noShrinkingPercentage < 15%`), `values-v35/styles.xml` edge-to-edge, **zero `INTERNET` permission**, and `:app:testDebugUnitTest` wired to depend on `:core:test`.
- **`:ios` (`org.jetbrains.kotlin.jvm` + `com.mobidevelop.robovm:robovm-gradle-plugin:3.0.2`, JVM 11):**
  - Mapped via `pluginManagement.resolutionStrategy` in `settings.gradle.kts`, keeping MobiVM tasks decoupled from `:app:*` and `:core:test`.
  - Applies all verified `games/simple-snake` pilot contracts: `IOSSceneDelegate` + `ObjCClass.getByType(IOSSceneDelegate::class.java)` before `UIApplication.main`, `safeInsetsPxProvider` reading `UIWindow.safeAreaInsets`, `IosPlatformBridge` (`UIImpactFeedbackGenerator`, CoreMotion accelerometer adapter for optional tilt, `SKStoreReviewController`), trimmed `forceLinkClasses`, `../app/src/main/assets` single asset root in `robovm.xml`, and Universal iPhone + iPad (`UIDeviceFamily [1, 2]`).
- **Workspace Compliance:** MIT `LICENSE` (`Copyright (c) 2026 guyguy2`), `AGENTS.md` + `CLAUDE.md -> AGENTS.md` symlink, synced shared skills, `gradle/gradle-daemon-jvm.properties` pinned to JDK 21, and `Pixel_10` verification (`-s emulator-5564`).

---

## 3. Pure-Kotlin Isometric 2.5D Simulation (`core/src/main/kotlin/.../sim/`)

All files in `sim/` MUST contain **zero `android.*` and zero `com.badlogic.gdx.*` imports**.

### 3.1 Fixed-Timestep Loop & Deterministic PRNG (`PrismEngine.kt`)
- **Fixed Step:** `STEP = 1f / 60f` (`60 Hz`), raw `dt` clamped to `<= 0.05f`, max `4` substeps per frame via `FixedTimestepDriver` (aligned with `PureSimLoopContract.kt`).
- **Physics Micro-Stepping:** Each `1/60 s` tick subdivides sphere integration into `2` micro-steps (`120 Hz`, `subDt = 1/120 s`) so high-velocity boost/downhill runs (`maxSpeed ~ 18 wu/s`) advance `<= 0.15 wu` per micro-step, eliminating cliff-edge tunneling.
- **Deterministic PRNG:** Pure-Kotlin `SplitMix64` seeded per course/run for crumble dust particles and ambient enemy phase offsets so time-trial runs are 100% reproducible.

### 3.2 Isometric Projection & Screen-to-World Basis (`IsoProjection.kt`)
World positions `(wx, wy, wz)` use continuous tile units (`1.0 wu` = 1 tile side; `wz` = vertical elevation in height units). Screen coordinates `(sx, sy)` are Y-up virtual units (`540 x 960` viewport):

- **Projection Constants:** `HALF_TILE_W = 24f`, `HALF_TILE_H = 12f` (true `2:1` pixel-art diamond), `ELEV_PX = 14f`.
- **World-to-Screen (Camera-Relative):**
  - `sx = camCenterX + (wx - wy - (camWx - camWy)) * HALF_TILE_W`
  - `sy = camCenterY - (wx + wy - (camWx + camWy)) * HALF_TILE_H + (wz - camWz) * ELEV_PX`
  - *Verification:* Increasing `wx` moves down-right (`+24, -12`); increasing `wy` moves down-left (`-24, -12`); increasing `wz` moves straight up (`+14`). Starting high (`wx=2, wy=2, wz=14`) renders near top-center and cascades smoothly downward toward `(wx=60, wy=60, wz=2)`.
- **Screen Input to Ground-Plane Steering Force:**
  - Given normalized screen-space steering vector `(inX, inY)` where `+inX` = screen right and `+inY` = screen up (Y-up):
  - `worldForceX = (inX - inY) * 0.70710677f`
  - `worldForceY = (-inX - inY) * 0.70710677f`
  - *Verification:* Pushing right (`inX = +1, inY = 0`) produces `(+0.707, -0.707)` -> moves `+sx` purely horizontally right on screen! Pushing down (`inX = 0, inY = -1`) produces `(+0.707, +0.707)` -> rolls straight down the screen toward higher `wx + wy`!

### 3.3 Continuous 2.5D Heightmap & Surface Grid (`CourseGrid.kt`)
- **Grid Dimensions:** Up to `24 x 88` tiles per course (`wx in 0..width`, `wy in 0..length`).
- **Tile Descriptor (`CourseTile`):**
  - `baseHeight: Float` (`0f` = void abyss; `> 0f` = solid column)
  - `slopeX: Float`, `slopeY: Float` (continuous tilt across the `1 x 1` tile so ramps, banked bowls, and wave-crests are silky smooth instead of stair-stepped!)
  - `surface: SurfaceType`: `STONE`, `ICE`, `MUD`, `BOOST_PX`, `BOOST_PY`, `BOOST_NX`, `BOOST_NY`, `CONVEYOR_PX`, `CONVEYOR_PY`, `CONVEYOR_NX`, `CONVEYOR_NY`, `CRUMBLE`, `SLIME`, `CATAPULT`, `CHECKPOINT`, `GOAL_PAD`, `VOID`
  - `platformId: Int` (`-1` if static; `>= 0` if linked to a moving `MovingPlatform` oscillating smoothly along X/Y/Z).
- **Continuous Elevation & Normal Query (`sampleSurface(wx, wy)`):**
  - Looks up tile `(tx = floor(wx), ty = floor(wy))` and fractional offsets `(fx, fy) in [0..1)`.
  - If the tile is a `CRUMBLE` tile whose state is `COLLAPSED`, or a `VOID` tile not currently covered by a `MovingPlatform`, returns `SurfaceSample(solid = false, z = -100f)`.
  - Otherwise computes exact height `z = baseHeight + slopeX * (fx - 0.5f) + slopeY * (fy - 0.5f)` (plus moving platform delta) and unit normal `n = normalize(-slopeX, -slopeY, 1f)`.

### 3.4 3D Sphere Dynamics, Slope Gravity, Collisions & Shatter (`SpherePhysics.kt`)
- **Sphere Constants (`SphereStats`):**
  - Radius `R = 0.34 wu`, `GRAVITY = 28.0 wu/s^2`, `STEP_CLIMB_MAX = 0.32 wu`, `MAX_HORIZ_SPEED = 18.5 wu/s`.
- **Grounded Slope Acceleration & Surface Modifiers:**
  - Tangent slope gravity: `ax += GRAVITY * normal.x * normal.z`, `ay += GRAVITY * normal.y * normal.z`.
  - Player input acceleration: `ax += worldForceX * BASE_ACCEL * sphereStats.accelMult * surface.tractionMult` (where `BASE_ACCEL = 16.5 wu/s^2`).
  - Exponential frame-rate-independent damping (`vel *= exp(-drag * surface.dragMult * subDt)`):
    - `STONE`: `tractionMult = 1.00f`, `dragMult = 2.40f`
    - `ICE`: `tractionMult = 0.24f`, `dragMult = 0.28f` (carries huge glide momentum)
    - `MUD`: `tractionMult = 0.52f`, `dragMult = 6.80f` (heavy slog; dampens speed quickly)
    - `BOOST_*`: adds `18.5 wu/s^2` directional impulse + triggers boost ring FX
    - `CONVEYOR_*`: applies `3.6 wu/s` target drift bias along belt direction
    - `CATAPULT`: triggers spring launch (`vz = 11.8 wu/s` + `2.5 wu/s` forward assist) and locks re-trigger for `0.35 s`
    - `CRUMBLE`: starts `0.65 s` shake countdown on first touch -> turns non-solid for `3.5 s` -> reforms cleanly
    - `SLIME`: triggers `DISSOLVED` shatter unless `shieldTimer > 0` or Shield Prism is active (which consumes shield + bounces `vz = 4.5 wu/s`).
- **Step/Wall Collision (`resolveWallContacts`):**
  - Samples 8 radial points around `(wx, wy)` at radius `R = 0.34 wu`. If an adjacent tile's elevation `z_adj > sphere.z + STEP_CLIMB_MAX`, pushes the sphere cleanly out along the minimum penetration axis and reflects inward velocity with restitution `0.48f` (emitting `WALL_CLACK` event if `impactSpeed > 1.8 wu/s`).
- **Airborne Flight & Drop-Shatter Threshold:**
  - While `!grounded`: `vz -= GRAVITY * subDt`, air steering reduced to `0.32x` (`0.42x` for Quartz Glider).
  - On landing contact (`vz < 0` crossing `surface.z`):
    - Compute velocity along surface normal: `impactNormal = -(vx * nx + vy * ny + vz * nz)`.
    - **Slope-Cushioning Rule (True to *Marble Madness*):** Landing onto a steep downward slope aligned with your fall yields a much smaller `impactNormal` than pancaking onto flat stone!
    - If `impactNormal > sphereStats.shatterSpeed` (e.g. `12.5 wu/s`, equivalent to a straight drop of `> 3.6` elevation units onto flat stone), trigger `SHATTERED` (`1.1 s` crystal burst + respawn at last passed `CHECKPOINT` or safe ledge).
    - Otherwise, bounce cleanly if `impactNormal > 3.2 wu/s` (`restitution = 0.28f`) or settle smoothly into rolling contact.

### 3.5 Six Original Courses, Five Hazards & Time-Bank Rules (`CourseCatalog.kt`, `HazardSystem.kt`)

#### Five Stage Hazards & AI Enemies (`HazardSystem.kt`)
1. **Patrolling Steel Ram (`STEEL_RAM`):** Metallic spiky sphere patrolling along rail segments or rebounding between raised curbs (`speed = 4.2..5.8 wu/s`). On contact (`dist < 0.68 wu`), exchanges momentum with heavy `knockback = 9.5 wu/s / sphereStats.massMult` and emits `RAM_CLANG`.
2. **Corrosive Slime (`CORROSIVE_SLIME`):** Pulsing emerald acid blob patrolling flat plateaus (`speed = 1.6..2.4 wu/s`). Dissolves player sphere on contact unless Shield Prism absorbs it.
3. **Chaser Orb (`CHASER_ORB`):** Dark obsidian-amber hunter sphere (strictly zero magenta) idling until player enters `6.5 wu` aggro radius; accelerates toward player (`maxSpeed = 6.2 wu/s`) to bump them off aerial catwalks.
4. **Gust Fan (`GUST_FAN`):** Mounted edge blower projecting a `4-6 tile` visible airstream corridor applying continuous lateral acceleration (`6.8 wu/s^2` reduced by Magnetite Heavy mass or active `PULSE` grip).
5. **Crumbling Slabs & Moving Platforms (`CRUMBLE` / `MOVING_PLATFORM`):** `0.65 s` telegraph shake before collapse (`3.5 s` reform), and smooth sinusoidal elevator/shuttle platforms (`cycle = 3.6..5.0 s`).

#### Six Original Isometric Courses (`CourseCatalog.kt`)

| # | Course Title | Signature Theme & Mechanics | Length | Grant | Par |
|---|---|---|---|---|---|
| **1** | **Sunlit Courtyard** | Gentle banked stone chutes, wide bridge, 2 side-ledge Chrono Shards, zero enemies (teaches slope gravity & trackball feathering). | `56` tiles | `+45 s` | `32 s` |
| **2** | **Cobalt Switchbacks** | Steep diagonal hairpins, Boost Pads, Catapult step-ups, and 3 patrolling **Steel Rams** guarding tight corners. | `64` tiles | `+38 s` | `40 s` |
| **3** | **Frostfang Viaduct** | Low-traction **Ice** curves, **Gust Fans** blowing across narrow viaduct bridges, and **Corrosive Slimes** on landing pads. | `70` tiles | `+35 s` | `46 s` |
| **4** | **Skyforge Catwalks** | High-altitude **Moving Platforms**, **Crumbling Tile** bridges, twin Catapult gaps, and **Chaser Orbs** patrolling junction islands. | `76` tiles | `+34 s` | `52 s` |
| **5** | **Mire & Magnetics** | High-drag **Mud** basins below vs narrow **Conveyor** & **Boost** sky-shortcuts with Overdrive Rings and Steel Rams. | `80` tiles | `+32 s` | `56 s` |
| **6** | **Prism Citadel** | Finale combining alternating Ice-to-Boost slaloms, vanishing checkerboard steps, synchronized Gust Fans + Chasers + Rams, and the Citadel Crown Pad. | `86` tiles | `+30 s` | `64 s` |

- **Time-Bank Carry-Over (`Arcade Gauntlet`):**
  - Course 1 starts with `45.0 s`. Reaching the `GOAL_PAD` locks remaining `timeRemaining`, plays a celebratory clear tally (`+1.5 s` brief victory pause), and starts Course `N + 1` with `carriedTime + courseGrant` (capped at `120.0 s` max display bank).
  - Reaching `0.0 s` ends the Gauntlet (`GAME_OVER`), preserving unlocked courses for Time-Trial / Practice and recording high score (`coursesCleared * 5000 + pickups * 250 + timeBonus`).

### 3.6 Canonical `GamePhase` State Machine & Persistence (`PrismSaveCodec.kt`)
```text
INTRO ---> READY ---> MODE_SELECT / SPHERE_HANGAR ---> PLAYING <---> PAUSED
                                                          |             |
                                                          v             v
                                                    COURSE_COMPLETE   READY
                                                          |
                                                          v
                                                    GAUNTLET_OVER
```
- `onPause()` and Android `BACK` cleanly transition `PLAYING -> PAUSED`, silence looping `marble_roll_loop.wav` / `gust_wind_loop.wav`, and flush preferences atomically.
- `PrismSaveCodec` stores best Arcade Gauntlet score, highest course reached (`1..6`), per-course Time-Trial bests + Stars (`1..3`), unlocked spheres, control mode, trackball sensitivity, left-handed HUD toggle, audio/haptics/reduced-motion flags, and safe defaults on missing/corrupt save strings.

---

## 4. 16-Bit Art Direction, Asset Manifest & Synthesized Audio Pipeline

Follow `/Users/guy/dev/android/games/common_ui/ASSET_PIPELINE.md` strictly so every visual and audio asset is cohesive, original, license-safe, and contact-sheet verified.

### 4.1 Visual Asset Direction & Processing (`scripts/process_sprites.py`)
- **Unified Style Prefix (`image-generator` subagents):**
  > `1990s 16-bit SNES/Amiga isometric arcade pixel art, crisp dark outlines, bold geometric shading, strictly NO text, NO letters, NO numbers, NO watermarks, NO UI chrome.`
- **Chroma-Key Rules:** Generate `1:1` isolated sprites on flat solid `#FF00FF` magenta with generous margins, zero floor shadow, and **strictly NO pink or magenta anywhere on spheres, enemies, crystals, or backdrops**.
- **Post-Processing & QA:** `scripts/process_sprites.py` runs via `uv run --no-project --with pillow --with numpy` for corner-seeded 4-neighbor BFS alpha-cut, enclosed interior cutout pass, 2px magenta despill, tight-crop/resize, and dark checkerboard (`#1C1412` / `#2C201C`) contact-sheet QA.

### 4.2 Complete Original Visual Asset Manifest (`app/src/main/assets/`)
- **6 Atmospheric 16-Bit Parallax Backdrops (`sprites/bg_*.png`, `576 x 1024` portrait or `1024 x 576` scaled cover-aspect, `0.68x` brightness + edge vignette, zero magenta):**
  1. `bg_courtyard.png` (crisp morning slate clouds & distant aqueduct arches)
  2. `bg_canyon.png` (deep cobalt & indigo rocky chasm cliffs)
  3. `bg_frostfang.png` (sub-arctic aurora sky & distant glacier spires)
  4. `bg_skyforge.png` (golden-amber high-altitude cloud sea & distant brass towers)
  5. `bg_mire.png` (moody teal cavern vault with glowing mineral veins)
  6. `bg_citadel.png` (deep astral starfield & geometric monolith silhouettes)
- **20 Alpha-Cut 16-Bit Sprites (`sprites/`):**
  - **4 Playable Spheres (`48px` h):** `sphere_cobalt.png`, `sphere_quartz.png`, `sphere_magnetite.png`, `sphere_aero.png`
  - **5 Hazards & Enemies (`48px` h):** `enemy_steel_ram.png`, `enemy_slime_a.png`, `enemy_slime_b.png`, `enemy_chaser.png`, `prop_gust_fan.png`
  - **6 Course Pickups & Props (`36-48px` h):** `prop_chrono_shard.png`, `prop_shield_prism.png`, `prop_overdrive_ring.png`, `prop_goal_beacon.png`, `prop_catapult_plate.png`, `prop_flag_checkpoint.png`
  - **5 FX & Menu Emblems (`48-96px` h):** `fx_shard_burst.png`, `fx_splash_slime.png`, `emblem_title_sphere.png`, `icon_trophy_gauntlet.png`, `icon_stopwatch_trial.png`
- **Procedural Isometric Heightmap Renderer (`IsoCourseRenderer.kt`):**
  - Renders isometric columns in strict painter's order (`(tx + ty)` ascending, then `z` ascending) using pre-baked static `Pixmap` / `Texture` chunk slabs (zero per-frame terrain allocations!) plus dynamic moving platforms, crumbling tile jitter, animated boost chevrons, conveyor stripes, wind streaks, and **live drop-shadow plumb lines** under every sphere (`GL_BLEND` cleanly restored after `SpriteBatch.end()`).
- **Branding, Fonts & System Splash:**
  - `fonts/arcade_ui.fnt` + `fonts/arcade_ui.png` (tabular monospace digits for ticking `000.0 s` clock + clean Option A UI labels)
  - `images/happy_puppy_logo.png` (copied from `/Users/guy/dev/android/common/puppy_logo_w_word.png`)
  - `res/drawable-xxxhdpi/splash_branding_happy_puppy.webp` (`800x320`) + `values/styles.xml` `#0B1020` Android 12+ system splash + adaptive vector isometric-prism-and-sphere launcher icon (`res/mipmap-anydpi-v26/`).

### 4.3 Original Synthesized 16-Bit Music & Sound Effects (`scripts/generate_audio.py`)
Synthesize all audio as original `22050 Hz` 16-bit mono PCM `.wav` files, verified via `ffmpeg -af volumedetect`:
- **4 Upbeat Synth-Arcade Music Tracks (`-6.0 dB` peak, punchy FM bass, arpeggiated Amiga/SNES synth leads, crisp snare/hi-hat):**
  1. `music/title_cascade.wav` - Driving bright synth-arcade theme
  2. `music/course_velocity.wav` - Upbeat melodic groove for Courses 1-3
  3. `music/course_citadel.wav` - High-energy climax synth theme for Courses 4-6
  4. `music/gauntlet_clear.wav` - Celebratory arcade championship fanfare
- **16 Punchy Foley SFX (`-0.7 dB` peak, cooldown-throttled `>= 45 ms`) + 2 Managed Loops (`-4.0 dB` peak):**
  - *Loops (stopped cleanly on `PAUSED`, `GAUNTLET_OVER`, `onPause()`):* `sfx/marble_roll_loop.wav` (volume & pitch scaled dynamically by ground speed `0.75x..1.45x`), `sfx/gust_wind_loop.wav`
  - *Collisions & Surfaces (6):* `wall_clack.wav`, `ram_clang.wav`, `bounce_catapult.wav`, `boost_whoosh.wav`, `crumble_crack.wav`, `slime_dissolve.wav`
  - *Player Actions & Hazards (5):* `pulse_hop.wav`, `brake_hum.wav`, `marble_shatter.wav`, `abyss_fall_whistle.wav`, `shield_absorb.wav`
  - *Progression & UI (5):* `shard_pickup.wav`, `goal_fanfare.wav`, `clock_tick_urgent.wav`, `course_clear_chime.wav`, `ui_tap.wav`

---

## 5. Portrait Touch & Tilt Ergonomics, Option A UI & Accessibility

### 5.1 Multi-Mode Precision Controls (`PrismInputController.kt`)
Follow `/Users/guy/dev/android/games/common_ui/STANDARDS.md` (`ExtendViewport(540f, 960f)` Y-up, pointer-ID isolation, all interactive targets `>= 48 u`, `>= 8 u` gaps, `16-24 u` safe edge margin):
1. **Mode A - Relative Touch Trackball *(Default)*:**
   - Active across `y = 0..880` (excluding HUD/action button hitboxes).
   - Converts per-frame pointer delta `(dx, dy)` divided by `dt` into directional spin impulse scaled by `sensitivity` (`0.6x..1.8x`), filtering micro-tremors `< 2.5 u`.
   - Draws a subtle animated directional spin ring around the active thumb contact point (skipped under `reducedMotion`) so players feel immediate trackball responsiveness.
2. **Mode B - Floating Virtual Stick:**
   - Centers anchor at `touchDown` point (`clamped` inside `[64..476, 64..340]`); max radius `64 u`, `12%` deadzone (`7.7 u`), normalized output clamped to `<= 1.0`.
3. **Mode C - Optional Tilt / Accelerometer + Instant `RECALIBRATE`:**
   - Reads normalized device gravity vector via `PlatformBridge.readTiltVector()`, subtracts stored `(neutralX, neutralY)` calibration baseline, applies `6 deg` deadzone and `26 deg` full-tilt clamp.
   - Tapping the `>= 48 u` **`RECALIBRATE`** pill (shown in HUD right edge whenever Tilt is active, plus inside Pause & Settings) immediately captures current orientation as neutral `0,0` with a brief confirmation toast + light haptic tick.
4. **Action Controls & Keyboard/Gamepad Parity:**
   - **`PULSE` Button (`72 x 72 u`):** Bottom-right (`x = 444, y = 36`), or bottom-left (`x = 24, y = 36`) when **"Left-Handed HUD"** is enabled. Shows radial cooldown ring.
   - **Hardware Keyboard / Controller:** Arrow keys / `WASD` steer diagonally in screen space, `Space` triggers `PULSE`, `R` recalibrates tilt or restarts in Practice, `P` / `Esc` / Android `BACK` pauses.

### 5.2 Option A Dark-First HUD, Screens & Modals (`PrismHudAndModals.kt`)
- **Palette Tokens:** `bg_canvas = #0B1020`, `surface_hud = #11182C` (95% alpha), `surface_card_elevated = #18223D`, `border_subtle = #2B3A5C`, `scrim_modal = #070B16` (72% alpha), `text_primary = #F8FAFC`, `text_secondary = #94A3B8`, `accent_primary = #22D3EE`, `accent_warn = #F59E0B`, `accent_danger = #FB7185`, `accent_success = #34D399`.
- **Top HUD Bar (`56 u` tall, offset cleanly below `safeInsets.top`):**
  - Left: Course pill (`C1 COURTYARD`) + active Sphere badge / Shield icon.
  - Center: Large tabular monospace **Time Bank** (`042.8 s`), shifting to pulsing `accent_warn` / `accent_danger` below `10.0 s` (or `"PRACTICE"` pill in Practice mode).
  - Right: Compact Score / Split Delta + `>= 48 u` **`PAUSE`** button.
- **Core Screens & Modals:**
  1. **Splash & Studio Intro (`StartupSplashController.kt`):** `#0B1020` Android 12+ system splash (`splash_branding_happy_puppy.webp`) handing off to `~1.1 s` tap-to-skip Happy Puppy Presents + Prism Cascade intro.
  2. **Title (`READY`):** Animated live isometric demo sphere preview behind Option A card with **`ARCADE GAUNTLET`**, **`COURSE TIME-TRIAL`**, **`PRACTICE`**, **`SPHERE HANGAR`**, **`SETTINGS`**, and **`ABOUT`**.
  3. **Sphere Hangar:** 4 sphere cards showing distinct sprite, Speed / Grip / Toughness bars, unlock requirement (`Stars`), and active selection.
  4. **Course Select (Time-Trial / Practice):** 6 course cards displaying thumbnail palette accent, Par time, best clear time, and `0..3` Star icons.
  5. **`PAUSED` Modal:** `RESUME`, `RESTART COURSE`, `RECALIBRATE TILT` (when Tilt active), `SETTINGS`, `MAIN MENU`.
  6. **`COURSE_COMPLETE` / `GAUNTLET_OVER`:** Course clear breakdown (Time Carried Over, Chrono Shards, Par Medal, `NEW BEST!` badge) -> `NEXT COURSE` / `PLAY AGAIN` / `MAIN MENU`.
  7. **Settings (Option A Grouped Cards - Every Toggle Wired):**
     - *Audio & Feedback:* Music (`On/Off`), Sound Effects (`On/Off`), Haptics (`On/Off`).
     - *Controls:* Steering Mode (`Trackball` / `Virtual Stick` / `Tilt`), Trackball Sensitivity (`0.6x` - `1.8x` slider/stepper), Left-Handed HUD (`Off/On`), `Recalibrate Tilt`.
     - *Accessibility:* Reduced Motion (`Off/On`, OR'd with system `ANIMATOR_DURATION_SCALE`), High-Contrast Course Edges (`Off/On`).
     - *Data & About:* Reset Records (safe `Cancel` default) and **About Prism Cascade** (`versionName (versionCode)`, Happy Puppy badge, `"Offline-first - No data collected"`, Privacy Policy link, Rate link via `PlatformBridge`, MIT License).

---

## 6. Cross-Platform Module Architecture & Exact File Layout

```text
/Users/guy/dev/android/games/prism-cascade/
├── AGENTS.md
├── CLAUDE.md -> AGENTS.md
├── LICENSE                                  # MIT License (Copyright (c) 2026 guyguy2)
├── README.md
├── build.gradle.kts
├── settings.gradle.kts                      # include(":core", ":app", ":ios") + robovm resolutionStrategy
├── gradle.properties
├── gradle/
│   ├── libs.versions.toml
│   └── gradle-daemon-jvm.properties         # Toolchain pinned to JDK 21
├── screenshots/                             # Verified Pixel_10 & iOS Simulator captures
├── docs/store-assets/                       # Gameplay & menu screenshots for Play/App Store
├── scripts/
│   ├── process_sprites.py                   # Alpha-cut, interior cutout, 2px despill, contact sheet
│   └── generate_audio.py                    # 4 synth tracks + 16 SFX + 2 loops (volumedetect verified)
├── core/                                    # JVM 11 library (zero android.* / androidx.* imports)
│   ├── build.gradle.kts                     # java-library + kotlin.jvm (JVM 11) + gdx + junit
│   └── src/
│       ├── main/kotlin/com/happypuppy/prismcascade/
│       │   ├── PlatformBridge.kt            # Haptics, tilt sensor vector, safeInsetsPxProvider, reducedMotion, storeReview, prefs
│       │   ├── PrismCascadeGdxGame.kt       # Thin ApplicationAdapter, ExtendViewport(540, 960), lifecycle
│       │   ├── sim/                         # 100% PURE KOTLIN (zero android.* / com.badlogic.gdx.* imports)
│       │   │   ├── PrismModels.kt           # GameMode, GamePhase, SphereType, SurfaceType, ControlMode, Events
│       │   │   ├── IsoProjection.kt         # 2:1 isometric world<->screen math + ground steering basis
│       │   │   ├── CourseGrid.kt            # Heightmap elevation, slope normals, moving platforms, crumbling state
│       │   │   ├── SpherePhysics.kt         # 120 Hz micro-stepped 3D ball physics, surface drag, drop-shatter, wall clack
│       │   │   ├── HazardSystem.kt          # Steel Rams, Corrosive Slimes, Chaser Orbs, Gust Fans, Pickups
│       │   │   ├── CourseCatalog.kt         # 6 original courses, checkpoints, par times, time-bank grants
│       │   │   ├── PrismEngine.kt           # 60 Hz accumulator, Gauntlet/Time-Trial/Practice, checkpoints, scoring
│       │   │   └── PrismSaveCodec.kt        # Corruption-safe stars, best times, spheres & settings persistence
│       │   ├── render/
│       │   │   ├── PrismSprites.kt          # Texture loader & centralized dispose()
│       │   │   ├── IsoCourseRenderer.kt     # Painter's-order heightmap chunk cache, slopes, hazards, drop-shadow plumb
│       │   │   └── ParticleAndFxRenderer.kt # Pooled shard bursts, boost streaks, gust lines, GL_BLEND hygiene
│       │   ├── input/
│       │   │   └── PrismInputController.kt  # Relative Trackball, Floating Stick, Tilt + Recalibrate, PULSE button, keys
│       │   ├── audio/
│       │   │   └── PrismAudioController.kt  # Speed-modulated roll loop, gust loop, cooldown SFX, 4 synth tracks, haptics
│       │   └── ui/
│       │       ├── GameUiPrimitives.kt      # Option A dark-first HUD bar, modal cards, buttons, hit-testing
│       │       ├── StartupSplashController.kt # Tap-to-skip Happy Puppy intro controller
│       │       └── PrismHudAndModals.kt     # HUD, Title, Sphere Hangar, Course Select, Pause, Clear/Over, Settings, About
│       └── test/kotlin/com/happypuppy/prismcascade/sim/
│           ├── IsoProjectionAndGridTest.kt
│           ├── SpherePhysicsTest.kt
│           ├── InputControlModelsTest.kt
│           ├── HazardsAndPickupsTest.kt
│           ├── CourseValidationTest.kt
│           ├── GauntletAndTimeBankTest.kt
│           └── SaveCodecAndContrastTest.kt
├── app/                                     # Thin Android launcher (JVM 17, targetSdk = 36)
│   ├── build.gradle.kts                     # depends on :core, copyAndroidNatives, R8, testDebugUnitTest -> :core:test
│   ├── proguard-rules.pro                   # Minimal JNI-only R8 rules (no blanket gdx keeps)
│   └── src/main/
│       ├── AndroidManifest.xml              # portrait, zero INTERNET permission
│       ├── assets/                          # Single shared asset root (fonts, images, music, sfx, sprites)
│       ├── res/                             # Adaptive prism-sphere icon, #0B1020 splash, values-v35 edge-to-edge, strings.xml
│       └── java/com/happypuppy/prismcascade/
│           ├── AndroidLauncher.kt           # Splash hold, edge-to-edge, safeInsets, SharedPreferences bridge
│           └── AndroidPlatformBridge.kt     # Accelerometer rotation-adjusted tilt, VibrationEffect, ANIMATOR_DURATION_SCALE, Play link
└── ios/                                     # MobiVM / RoboVM 3.0.2 Universal iPhone + iPad launcher (JVM 11)
    ├── build.gradle.kts                     # robovm plugin, depends on :core + gdx-backend-robovm
    ├── Info.plist.xml                       # UIApplicationSceneManifest, UIDeviceFamily [1,2], Portrait
    ├── robovm.properties
    ├── robovm.xml                           # ../app/src/main/assets, trimmed forceLinkClasses (IOSSceneDelegate)
    ├── data/Assets.xcassets                 # AppIcon + launch color
    └── src/main/kotlin/com/happypuppy/prismcascade/
        ├── IOSLauncher.kt                   # ObjCClass.getByType(IOSSceneDelegate) before UIApplication.main
        ├── IOSSceneDelegate.kt              # UIScene lifecycle for iOS 27+
        └── IosPlatformBridge.kt             # UIWindow.safeAreaInsets, CoreMotion/UIKit haptics, SKStoreReview
```

---

## 7. Phased Implementation & Deterministic Verification Plan

### Phase 1: Multi-Module Scaffold, Pure-Kotlin `sim/` & JVM Verification (`:core:test`)
1. Scaffold `/Users/guy/dev/android/games/prism-cascade/` with `:core` (JVM 11), `:app` (JVM 17, `compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`, `copyAndroidNatives`, `useLegacyPackaging = false`, minimal R8 rules, zero `INTERNET` permission), `:ios` module contract per `IOS_STRATEGY.md`, `MIT LICENSE`, `AGENTS.md`, `CLAUDE.md -> AGENTS.md`, and synced shared skills.
2. Implement all `sim/` modules with zero `android.*` or `com.badlogic.gdx.*` imports.
3. Implement `>= 55` deterministic JVM unit tests across the 7 test suites in `core/src/test/`:
   - **IsoProjection & Grid (`IsoProjectionAndGridTest`):** `2:1` isometric projection signs (higher `wz` maps up, higher `wx+wy` maps down), screen-to-world steering orthogonality, continuous ramp slope interpolation, and moving platform elevation offsets.
   - **Sphere Physics (`SpherePhysicsTest`):** Downhill slope acceleration, Stone vs Ice vs Mud friction ratios, Boost & Conveyor velocity impulses, Catapult vertical launch, step/wall collision bounce without tunneling, normal-adjusted drop-shatter threshold (flat drop shatters while steep downward ramp absorbs safely), and `PULSE` brake/micro-hop cooldown.
   - **Input Control Models (`InputControlModelsTest`):** Relative trackball velocity impulse + deadzone + sensitivity scaling, floating stick deadzone + unit-circle clamping, and tilt recalibration zeroing + `6..26 deg` clamping.
   - **Hazards & Pickups (`HazardsAndPickupsTest`):** Steel Ram patrol bounce & knockback scaling (Magnetite Heavy reduces knockback), Corrosive Slime dissolve vs Shield Prism protection, Chaser Orb aggro radius activation, Gust Fan lateral force, Crumbling tile `0.65 s` collapse & `3.5 s` reform, and Chrono Shard `+3.0 s` time addition.
   - **Course Validation (`CourseValidationTest`):** All 6 courses have valid start/goal pads, continuous non-void spawn & checkpoint tiles, bounded coordinates, `parSeconds < grantSeconds` (or valid with carry-over), and zero unrecoverable geometry traps.
   - **Gauntlet & Time-Bank (`GauntletAndTimeBankTest`):** Sequential Course 1->6 progression, exact time-bank carry-over, `0.0 s` game-over transition, Time-Trial personal-best tracking, Practice infinite-clock behavior, and star-based sphere unlocks.
   - **Save Codec & WCAG Contrast (`SaveCodecAndContrastTest`):** Round-trip save/load, corrupt payload recovery, and `>= 4.5:1` text / `>= 3.0:1` accent contrast verification on Option A tokens.

### Phase 2: Custom 16-Bit Art, Contact-Sheet QA & Synthesized Audio
1. Launch parallel `image-generator` subagents using the shared 16-bit isometric arcade prefix to generate the `6` atmospheric backdrops and `20` sprites on flat `#FF00FF` magenta (strictly zero magenta/pink on subjects).
2. Run `scripts/process_sprites.py` via `uv` for BFS alpha-cut, enclosed interior cutout pass, 2px despill, tight-crop/resize, and dark checkerboard contact-sheet QA; visually inspect and fix any artifacts.
3. Copy `/Users/guy/dev/android/common/puppy_logo_w_word.png` to `app/src/main/assets/images/happy_puppy_logo.png` and wire `arcade_ui.fnt/.png`, `#0B1020` system splash (`splash_branding_happy_puppy.webp`), and adaptive vector launcher icon.
4. Run `scripts/generate_audio.py` to synthesize all `4` music tracks (`-6.0 dB` peak), `16` SFX (`-0.7 dB` peak), and `2` managed loops (`-4.0 dB` peak), verifying every `.wav` with `ffmpeg -af volumedetect`.

### Phase 3: Isometric Rendering, Touch/Tilt Controls, Audio & Option A UI
1. Implement `PrismSprites.kt`, `IsoCourseRenderer.kt` (chunk-cached isometric blocks in strict back-to-front painter's order, animated surfaces, hazards, live plumb-line drop shadows), and `ParticleAndFxRenderer.kt` (`GL_BLEND` restored cleanly after `SpriteBatch.end()`, zero per-frame heap allocations).
2. Implement `PrismInputController.kt` (Relative Trackball, Floating Stick, Tilt + 1-tap `RECALIBRATE`, `>= 64 u` `PULSE` button, left-handed mirror support, keyboard parity) and `PrismAudioController.kt` (speed-modulated roll loop, cooldown SFX pool, clean loop stop on pause).
3. Implement `GameUiPrimitives.kt`, `StartupSplashController.kt`, `PrismHudAndModals.kt`, `PrismCascadeGdxGame.kt`, and Android `:app` launcher + bridge.

### Phase 4: Android Verification Gate & iOS Readiness Handoff
1. Run full Gradle verification:
   ```bash
   JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
     ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
   ```
2. Verify `16 KB` ELF alignment (`align 2**14` or `2**16`) on all `arm64-v8a` and `x86_64` `.so` libraries inside `app-release.apk` and verify R8 metadata (`noOptimizationPercentage < 15%`, `noShrinkingPercentage < 15%`).
3. Smoke-test `app-release.apk` on `Pixel_10` (`-s emulator-5564`) across Title, Arcade Gauntlet Courses 1-6, Course Time-Trial, Practice, Sphere Hangar, Trackball/Virtual Stick/Tilt Recalibrate controls, `PULSE` edge-grip/hop, Pause/Resume + `HOME` auto-pause, Settings, and About, saving gameplay + menu screenshots to `docs/store-assets/` and `screenshots/`.
4. Write `README.md` with `[MIT](LICENSE)` link, run `local-ci.sh`, and commit locally on `main` (never push or publish without approval) before unlocking downstream iOS Port ticket `#155`.
