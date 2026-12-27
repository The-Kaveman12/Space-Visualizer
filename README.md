# Space Visualizer

A full-screen, music-reactive trip through space. Get the Android app to visualize whatever your phone is playing, or run it as a web page.

![The seven scenes](docs/preview.jpg)

## Scenes

| Scene | What the music does |
| --- | --- |
| **Singularity** | A black hole with real light bending. Sound spreads outward through the glowing disc, and bass fires up the polar jets. |
| **Wormhole** | The tunnel walls are your song: pitch runs around the tunnel, and the last two seconds stretch out ahead. |
| **Edge of Everything** | An endless pull-back from a planet to its solar system, star cluster, galaxy and the whole universe, then around again. Every kick throws you further out. Distances between stages are compressed. |
| **Vinyl Saturn** | The rings are a 3D equalizer that plays like a record. Each ring is a pitch, and the bars trail around behind the needle. |
| **Heart of a Star** | Each contour on the surface glows with its own pitch, and the corona flares with the spectrum. |
| **The Cosmic Web** | A flight past thousands of galaxies strung along giant filaments. Beats race away down the threads. |
| **Storm Nebula** | A flight through banks of glowing gas. Each bank answers its own range of pitch, kicks light the clouds from inside, and snares strike lightning. |

## Android app

Download **SpaceVisualizer.apk** from the [latest release](../../releases/latest) on your phone and open it. Android asks you to allow installs from your browser the first time. It needs Android 8 or later.

| Button | How it hears the music |
| --- | --- |
| **Listen to my music** | Android's built-in visualizer reads the phone's sound output directly, so headphones work. Some phones don't allow it. |
| **Backup listening** | Android 10's playback capture. Android shows its screen-capture prompt, but only sound is read. Some music apps block it. |
| **Use the microphone** | Listens to the room. Works with anything played out loud. |

Android puts all three behind the microphone permission. Sound is analyzed on the phone, and the app has no internet permission.

**Releasing a new version:** open Actions → Android app → Run workflow and type a version such as `1.0.1`. The workflow builds the app, launches it on an emulator and publishes the release.

**Signing key:** `android/sideload.keystore` and its password are in this repository on purpose, so each version installs over the last. Anyone who can read the repository can sign an app with it. Only install builds from your own releases, and use a private key if you ever publish to a store.

## Look and feel

The controls are drops of clear glass drawn by the visualizer itself: each one bends the live scene at its edge, swells under your finger and runs into its neighbours, and its highlights move as you tilt the phone. They cost nothing while hidden. Presses give a small tick if touch feedback is on. Turn the phone on its side and the panels move to the right while the scene slides over to stay in view.

The lettering is [Oxanium](https://github.com/sevmeyer/oxanium), under the SIL Open Font License (`fonts/OFL-Oxanium.txt`).

## Staying in sync

## It learns your songs

The first time a song plays, the app quietly makes a small map of it: its beats, how loud and full each moment is, where its parts begin and where the drops land. When the song plays again it is recognized within a few seconds, even from the middle, and the visuals know what is coming. Build-ups climb exactly to the drop, scenes change where the song changes, a returning part brings back its scene, and quiet passages stay quiet so the biggest moment really is the biggest.

Maps hold no sound and never leave the device. **Saved songs**, in the controls, lists them all: name them, delete one, delete everything, or turn the whole thing off. Song files opened in the app are mapped in full soon after you press play. Songs heard through the microphone are recognized but never saved.

Every part of the music has its own reaction and its own place on screen. In the Wormhole, for example, the song streams along the walls of bent space as threads of starlight, kicks send a ripple through space itself, snares open lenses ringed with light and the melody is a ribbon winding round the throat. In most scenes each kick or snare lands somewhere new. Build-ups drain the colour and close in. A drop blows it open into a new scene or new colours.

If a large part of the picture would flicker more than about three times a second, the peaks there are held down. This lowers the risk for people sensitive to flashing light but can't rule it out; **Calm** softens everything further.

- **Bluetooth:** wireless headphones play sound late, often by 100 to 300 ms. The first time you connect a new pair, the app offers to set it up before you play anything: it plays slow clicks, you tap along, and it flashes with them so you can check the match. It takes about 15 seconds and is remembered for that device. To do it again, choose **Sync**, then **Set up with clicks instead**. For a quick touch-up during a song, tap along with the beat in **Sync** or drag the Timing slider.
- **Phone speaker and wired:** steady beats are predicted from the tempo, to cancel the time a frame takes to reach the screen.

`node tests/sync.mjs` scores this against original test songs with known beats and drops. `node tests/hard.mjs` covers awkward cases such as pauses, volume changes and human drumming, `node tests/clicks.mjs` checks the headphone setup against known delays, and `node tests/soak.mjs` plays an hour of music and feeds in broken input. `tests/real/` scores it on 68 freely licensed recordings, from punk and dubstep to waltz, samba, banjo and military drums; the songs themselves are not included. The build runs it and won't publish if timing gets worse.

**Something off?** Tap the screen and choose **Check my phone**. It runs every scene for a few seconds and shows the frame rate, picture detail, sound level, audio delay and detected beats on one screen, ready for a screenshot.

## Web version

The microphone only works on a secure (`https`) page or on `localhost`, so opening the file directly isn't enough for live listening.

**On your phone, with GitHub Pages:** go to Settings → Pages, choose "Deploy from a branch", pick `main` and `/ (root)`, then save. Pages on a private repository needs a paid GitHub plan; on the free plan the repository has to be public.

**On a computer:** run `python3 -m http.server` in this folder and open `http://localhost:8000`.

## Music sources

- **Listen to my music** uses the microphone. Play from any app through the phone's speaker or a nearby one. Browsers can't read another app's sound directly, so headphones won't work.
- **Choose song files** plays audio files from your device.
- **Play the built-in track** generates a synth tune on the spot.
- **Share a tab's audio** appears on desktop browsers that support it.

Sound is analyzed on the device. Nothing is recorded or uploaded.

## Controls

Tap to send out a shockwave and show or hide the controls. The camera films each scene by itself, in one slow, unbroken move.

| Key | Action |
| --- | --- |
| ← → | Change scene |
| C | Change colors |
| K | Kaleidoscope |
| A | Auto-tour |
| F | Full screen |

**Flashing light:** beats trigger flashes, limited to fewer than three a second. **Calm** softens them and turns on by default if your device is set to reduce motion.

## How it works

The visuals are all in `index.html`, and `android/` is a small shell that shows that page and feeds it sound. The spectrum is split into 64 pitch bands about 100 times a second. The `engine` script finds kicks, snares, hats, tempo, build-ups and drops, then releases each one when the listener should hear it. About two seconds of those bands are kept in a texture, which every scene's shader reads as shape and light. Frames are shown on a fixed beat (60 a second, or a steady 30 if a scene is too heavy to stay sharp), and resolution is set from how long the graphics chip takes. Stars and galaxies are drawn separately at the screen's full resolution.

To add a scene, write a `<script type="x-shader">` block that defines `vec3 scene(vec2 uv)`, then list it in `SCENES`. Each scene remembers the resolution your phone can handle for it.
