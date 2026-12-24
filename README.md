# Space Visualizer

A full-screen, music-reactive trip through space. Get the Android app to visualize whatever your phone is playing, or run it as a web page.

![The five scenes](docs/preview.jpg)

## Scenes

| Scene | What the music does |
| --- | --- |
| **Singularity** | A black hole with real light bending. Sound spreads outward through the glowing disc, and bass fires up the polar jets. |
| **Wormhole** | The tunnel walls are your song: pitch runs around the tunnel, and the last two seconds stretch out ahead. |
| **Vinyl Saturn** | The rings are a 3D equalizer that plays like a record. Each ring is a pitch, and the bars trail around behind the needle. |
| **Heart of a Star** | Each contour on the surface glows with its own pitch, and the corona flares with the spectrum. |
| **Storm Nebula** | A flight through clouds, with lightning on the beat. |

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

Drag to look around. Tap to send out a shockwave and show or hide the controls.

| Key | Action |
| --- | --- |
| ← → | Change scene |
| C | Change colors |
| K | Kaleidoscope |
| A | Auto-tour |
| F | Full screen |

**Flashing light:** beats trigger flashes, limited to fewer than three a second. **Calm** softens them and turns on by default if your device is set to reduce motion.

## How it works

The visuals are all in `index.html`, and `android/` is a small shell that shows that page and feeds it sound. The spectrum is split into 64 pitch bands, each scaled to its own recent range so that a small phone speaker still gives full movement. About two seconds of those bands are kept in a texture, which every scene's shader reads as shape and light. Resolution adjusts automatically to keep the frame rate smooth.

To add a scene, write a `<script type="x-shader">` block that defines `vec3 scene(vec2 uv)`, then list it in `SCENES`.
