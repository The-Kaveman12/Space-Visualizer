# Space Visualizer

A full-screen, music-reactive trip through space that runs in a phone browser. One HTML file, no dependencies, no build step.

![The five scenes](docs/preview.jpg)

## Scenes

| Scene | What the music does |
| --- | --- |
| **Singularity** | A black hole with real light bending. Sound spreads outward through the glowing disc, and bass fires up the polar jets. |
| **Wormhole** | The tunnel walls are your song: pitch runs around the tunnel, and the last two seconds stretch out ahead. |
| **Vinyl Saturn** | The rings are a 3D equalizer that plays like a record. Each ring is a pitch, and the bars trail around behind the needle. |
| **Heart of a Star** | Each contour on the surface glows with its own pitch, and the corona flares with the spectrum. |
| **Storm Nebula** | A flight through clouds, with lightning on the beat. |

## Run it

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

Everything is in `index.html`. The spectrum is split into 64 pitch bands, each scaled to its own recent range so that a small phone speaker still gives full movement. About two seconds of those bands are kept in a texture, which every scene's shader reads as shape and light. Resolution adjusts automatically to keep the frame rate smooth.

To add a scene, write a `<script type="x-shader">` block that defines `vec3 scene(vec2 uv)`, then list it in `SCENES`.
