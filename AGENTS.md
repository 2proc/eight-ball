# Agent notes

Android fortune ball: a GLES 3 fragment shader ray-traces the ball, a rigid-body simulation drives
the die from the phone's motion sensors, Compose + Material 3 for the UI. `README.md` is for
people installing the app; keep it short (demo, badges, install steps) and put technical notes here.

## Build and test

Everything comes from the Nix flake (JDK 21, Android SDK 37.2, build tools 37.0.0, emulator):

```sh
nix develop --command ./gradlew assembleDebug        # app/build/outputs/apk/debug
nix develop --command ./gradlew assembleRelease      # R8-minified, ~3 MB
nix develop --command ./gradlew testDebugUnitTest
```

Release builds are signed with the release key when `EIGHTBALL_KEYSTORE`,
`EIGHTBALL_KEYSTORE_PASSWORD`, `EIGHTBALL_KEY_ALIAS` and `EIGHTBALL_KEY_PASSWORD` are set, and with
the debug key otherwise. The key isn't in the repo. A debug-signed build won't install over a
release (or the other way round) without uninstalling, which loses the user's balls (backups are
off).

## Layout

```
app/src/main/java/dev/eightball/
  physics/  vector math, icosahedron geometry, ball and die simulation
  render/   GL view and renderer, ray-tracing shader, face text layout and atlas
  sensors/  phone motion in screen coordinates
  data/     Room ball storage (seeded with defaults), DataStore for the current ball
  ui/       ball, ball list and editor screens; theme
```

## How the 3D works

- **Rendering** (`render/BallShader.kt`): one full-screen fragment shader ray-traces the scene
  analytically: a glossy sphere with a flat slice cut off for the window (half the ball's
  diameter, glass inset in a short recess), a cylinder of liquid behind it that absorbs light with
  depth (so the die fades in as it rises), and the die as the intersection of its 20 face planes.
  The die and liquid live in their own coordinates, scaled to fit behind the glass. Answers come
  from a text atlas drawn with the Android canvas (`FaceAtlas`, `FaceTextLayout`). Lights are fixed
  in the world, so highlights slide across the ball as the phone tilts. The ball is drawn wider
  than the screen. The shell is painted as one ball of a pool set (`data/Billiards.kt`): one
  color, or ivory with a band round the middle (`Billiards.STRIPE_HALF`) for stripes. Its number
  disc is on the back, upright when the ball is flipped top to bottom (a tall screen only has
  room to drag that way).
- **Physics** (`physics/BallSimulation.kt`), stepped at 240 Hz on the GL thread:
  - The ball hangs from the phone on a spring and torsion spring, so it lags and wobbles.
  - The die is slightly lighter than the liquid, so in the ball's frame it's pushed along the
    phone's specific force (gravity's reaction plus the hand's acceleration), against drag.
  - The die keeps its own spin when the ball is turned by finger, and the liquid lags the turn.
    The chamber sits in front of the ball's centre, so a turn swings it: Euler and centripetal
    accelerations (exaggerated 4x) lift the die off the glass so it can lag.
  - Shaking churns the liquid: turbulence jostles the die and mixes it down into the chamber, out
    of sight, until the liquid calms and the die floats back up (~2 s).
  - Collisions with the chamber walls, window and back are impulses with friction at the die's 12
    vertices. Haptic ticks fire when a vertex newly touches the window (with hysteresis).
  - Deliberate departures from a real ball: "up" leans toward the window so the die faces the
    user however the phone is held, and once a face is nearly flat and nothing moves, the die is
    eased flush and turned so the text reads upright. That assist lets go while the ball is
    dragged, turned or swinging back, or the phone moves.
- **Sensors** (`sensors/MotionSensors.kt`): fused gravity, linear acceleration and gyroscope,
  remapped for the display rotation; falls back to a low-passed accelerometer. Rendering pauses
  while the die is settled and the phone is still.
- Rotation and dark mode are handled in place (`configChanges` in the manifest), keeping the GL
  surface and the die's state.

## Data

Balls (name, prism and liquid colors, 1-20 answers, 40 chars each, and which billiard ball the
shell is, picked from a rack in the editor: `ui/editor/BilliardRack.kt`) live in Room; the current one
in DataStore. Defaults are in `data/DefaultBalls.kt` and are seeded on database creation. Changing
a default doesn't reach existing installs by itself: add a Room migration (bump the database
version; KSP writes the schema JSON to `app/schemas/`, commit it) that updates only unedited rows,
like `ClassicAnswers` in `BallDatabase.kt`. `BilliardShells` (2 to 3) added the `billiard`
column, defaulting existing balls to the 8.

## Emulator

AVD `eightball37`. Start it headless with
`emulator -avd eightball37 -no-window -no-audio -gpu swiftshader_indirect` (`-gpu host` needs an X
display). The software GPU evaluates some vector math coarsely, which is why the silhouette's
antialiasing is computed in screen space. It crashes (segfault) if the display size or density
changes while the app is open: `am force-stop dev.eightball` first.

- Shake via the console, paced or the 50 Hz sensor stream misses readings:
  ```sh
  for i in $(seq 8); do
    adb emu sensor set acceleration 28:9.8:4; sleep 0.07
    adb emu sensor set acceleration -28:9.8:-4; sleep 0.07
  done
  adb emu sensor set acceleration 0:9.8:0
  ```
- Double-tap the ball (two `input tap`s 0.08 s apart) to shake without sensors. Turn the ball with
  `input motionevent DOWN/MOVE/UP`; on a 540x1200 display a ~480 px vertical drag turns it about
  90°, a ~1000 px one shows the 8.
- Clean status bar: `settings put global sysui_demo_allowed 1`, then `com.android.systemui.demo`
  broadcasts: `enter`; `clock -e hhmm 0828`; `battery -e level 100 -e plugged true`;
  `notifications -e visible false`; `network -e satellite hide`;
  `network -e wifi show -e level 4 -e fully true`. Don't show mobile data: the demo icon renders
  white on light backgrounds.

## README demo

`media/demo.webp` is a screen recording of the Classic ball in dark mode (`cmd uimode night yes`)
on a 540x1200 display at density 210 (~28 fps on the software GPU; full size manages ~12), freshly
launched so the hint shows: idle, shake, turn over to the 8, let go, double-tap. Record with
`screenrecord --bit-rate 20000000`; it only emits frames when the screen changes, so hold the last
frame (`tpad=stop_mode=clone:stop_duration=2,fps=24`). Encode the frames as lossy animated WebP
(quality 75, method 6) with keyframes every 12 frames (`kmin=7, kmax=12`). Without them, slow
fades such as the hint disappearing leave ghosts, because the encoder treats small per-frame
changes as unchanged.

## Store listing

`fastlane/metadata/android/en-US/` is the listing F-Droid-style catalogs read: `title.txt`,
`short_description.txt` (80 characters at most), `full_description.txt`, `images/icon.png`
(512 px, drawn from the launcher icon's vector shapes in a circle) and
`images/phoneScreenshots/` (1080x2400, dark mode, demo status bar, numbered in display order).

## Releasing

Obtainium installs from GitHub releases. Bump `versionCode` and `versionName` in
`app/build.gradle.kts`, add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` (500
characters at most; F-Droid-style catalogs show it), commit, then push an annotated tag named
exactly the version:

```sh
git tag -a 1.2.0 -m "One-line summary" -m "- What changed"
git push origin main 1.2.0
```

`.github/workflows/release.yml` checks the tag matches `versionName`, runs the tests, builds with
the key from the repo secrets (`EIGHTBALL_KEYSTORE_BASE64` and the three passwords/alias), checks
the certificate's SHA-256 (`8fcfd50b…9c64`), and publishes `eight-ball-<version>.apk` with the tag
message as notes. `ci.yml` runs the tests and a debug build on every push. Moving an existing
tag re-triggers the release workflow, which then fails because the release exists: disable it
around such pushes (`gh workflow disable Release`).

## Git

Commit as the repo's configured account (2proc) with no co-author trailers. Messages follow
[Conventional Commits](https://www.conventionalcommits.org/): `type(scope): summary` in the
imperative, lower case, e.g. `feat(physics): …`, `fix(render): …`, `docs(fastlane): …`,
`ci: …`, `chore: …`. Scopes in use: `balls`, `editor`, `physics`, `render`, `release`,
`readme`, `fastlane`. Mark a release commit with the version in brackets, e.g. `(1.2.0)`.
