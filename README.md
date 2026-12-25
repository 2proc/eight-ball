# 8 Ball

Android fortune ball you shake to ask a question. The ball is rendered in real 3D and driven by a
rigid-body simulation of the die floating inside it, so shaking the phone actually shakes the ball.
Built with Jetpack Compose and Material 3 with dynamic (Material You) color.

- Opens straight onto the ball, held close: it's wider than the screen, and like the real thing
  its window is a flat face cut into the sphere, half its diameter, with the glass slightly inset.
  Tilt it and the window foreshortens; near the edge the outline goes flat where the cut is.
- Shake the phone: the ball jostles on screen, the die tumbles back into the dark liquid, then
  floats up and lays one face flat on the glass. That face is your answer. You feel a tick each
  time a corner of the die comes down on the glass.
- No shaking needed if you'd rather not: flick the ball with a finger (turn it over to see the 8
  on the back; the die sinks away from the window until you let go) or double-tap it. TalkBack
  gets a "Shake" action and reads the answer.
- Save as many balls as you like, each with a name, prism (die) color, liquid color and 1–20
  answers. The die has 20 faces; fewer answers repeat around it. Enter in an answer opens a new
  one below it. Starts with three: Classic, Dinner tonight and Yes or no.

| Ball | Shaking | Answer | Turned over |
|---|---|---|---|
| ![](screenshots/01-ball.png) | ![](screenshots/02-shaking.png) | ![](screenshots/03-answer.png) | ![](screenshots/04-eight.png) |

| Your balls | Editor | Answers | Tilted |
|---|---|---|---|
| ![](screenshots/05-balls.png) | ![](screenshots/06-editor.png) | ![](screenshots/07-answers.png) | ![](screenshots/08-tilted.png) |

| Dark | Switching balls |
|---|---|
| ![](screenshots/09-dark.png) | ![](screenshots/10-dark-picker.png) |

## Install

Needs Android 10+ and OpenGL ES 3. Install and update it with
[Obtainium](https://github.com/ImranR98/Obtainium): add an app with the URL
`https://github.com/2proc/eight-ball`, or open
[this link](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/2proc/eight-ball)
on the phone. Obtainium installs the APK from the latest
[release](https://github.com/2proc/eight-ball/releases) and picks up new ones as they're tagged.

Releases are signed with a certificate whose SHA-256 is
`8F:CF:D5:0B:50:60:C1:68:68:C1:71:1A:4B:9C:9D:41:FD:AE:CB:B5:AD:1A:B1:01:A4:CC:D0:46:5B:AD:9C:64`.

## How the 3D works

- **Rendering** (`render/BallShader.kt`): one full-screen OpenGL ES 3 fragment shader ray-traces
  the scene analytically: a glossy black sphere with a flat slice cut off for the window, the
  glass inset in a short recess, a cylinder of liquid behind it that absorbs light with depth (so
  the die fades in as it rises), and the die as the intersection of its 20 face planes. The die
  and liquid live in their own coordinates, scaled to fit behind the glass. Answers come from a text atlas drawn with the Android canvas. The studio
  lights stay fixed in the world, so highlights slide across the ball as you tilt the phone.
- **Physics** (`physics/BallSimulation.kt`), stepped at 240 Hz on the GL thread:
  - The ball hangs from the phone on a spring and torsion spring, so it lags and wobbles when
    the phone moves or twists.
  - The die is slightly lighter than the liquid, so in the ball's frame it's pushed along the
    phone's specific force (gravity's reaction plus whatever your hand adds), against drag.
  - The die keeps its own spin when the ball turns, and the liquid lags the turn too, so turning
    the ball by finger rotates the shell around the die. The chamber sits in front of the ball's
    centre, so a turn also swings it: a push as it starts and stops and an inward pull while it
    spins (exaggerated, like the shake force), which lifts the die off the glass so it can lag.
  - The liquid drags the die around as it catches up with the ball. Shaking churns it:
    turbulence jostles the die and mixes it down into the chamber, out of sight, until the
    liquid calms and the die floats back up.
  - The die collides with the chamber walls, window and back through impulses with friction at
    its 12 vertices, which is what makes it tumble and lay a face flat on the glass.
  - Two deliberate departures from a real ball: "up" leans toward the window so the die faces you
    however you hold the phone, and once a face is nearly flat and nothing is moving, the die is
    eased flush and turned so the text reads upright, like turning the ball in your hands.
- **Sensors** (`sensors/MotionSensors.kt`): fused gravity, linear acceleration and gyroscope,
  remapped for the display rotation; falls back to a low-passed accelerometer. Rendering pauses
  while the die is settled and the phone is still.

## Building

Everything comes from the Nix flake (JDK 21, Android SDK 37.2, build tools, emulator):

```sh
nix develop --command ./gradlew assembleDebug        # app/build/outputs/apk/debug
nix develop --command ./gradlew assembleRelease      # R8-minified, ~3 MB
nix develop --command ./gradlew testDebugUnitTest
```

Release builds are signed with the release key when `EIGHTBALL_KEYSTORE`,
`EIGHTBALL_KEYSTORE_PASSWORD`, `EIGHTBALL_KEY_ALIAS` and `EIGHTBALL_KEY_PASSWORD` are set, and with
the debug key otherwise. Install one with `adb install app/build/outputs/apk/release/app-release.apk`
(a debug-signed build won't install over a release from Obtainium, or the other way round).

## Releasing

Bump `versionCode` and `versionName` in `app/build.gradle.kts`, commit, then push an annotated tag
named after the version:

```sh
git tag -a 1.0.1 -m "One-line summary" -m "- What changed..."
git push origin main 1.0.1
```

The release workflow checks the tag matches `versionName`, runs the tests, builds the APK signed
with the key from the repo secrets and publishes it as a GitHub release, with the tag message as
the notes.

## Testing on the emulator

Drive the accelerometer from the emulator console. The console answers in milliseconds, so pace
the readings or the 50 Hz sensor stream misses most of them:

```sh
for i in $(seq 8); do
  adb emu sensor set acceleration 28:9.8:4; sleep 0.07
  adb emu sensor set acceleration -28:9.8:-4; sleep 0.07
done
adb emu sensor set acceleration 0:9.8:0
```

`adb shell input motionevent DOWN/MOVE/UP` turns the ball by finger. The emulator's software GPU
evaluates some vector math coarsely, which is why the silhouette's antialiasing is computed in
screen space.

## Layout

```
app/src/main/java/dev/eightball/
  physics/  vector math, icosahedron geometry, ball and die simulation
  render/   GL view and renderer, ray-tracing shader, face text layout and atlas
  sensors/  phone motion in screen coordinates
  data/     Room ball storage (seeded with defaults), DataStore for the current ball
  ui/       ball, ball list and editor screens; theme
```
