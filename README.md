# Keyfree

**Keyfree** is a free, open-source, native Android video/compositing editor — inspired by Keyflow, rebuilt from scratch in Kotlin/Jetpack Compose. No paywalls, no ads, no subscription: every tool and effect is free, forever.

> Status: v0.1 — core editor with the full feature surface below.

## Features

- **Projects** — custom resolution (default 9:16 vertical) & frame rate, portable `.kf` JSON export/import
- **Editor** — Compose preview with Media3 (ExoPlayer) video playback, drag-to-move layers, playhead scrubbing
- **Layers** — Video, Image, Audio, Text, Solid, Shape, Null, Camera, Adjustment, 3D Model; duplicate/reorder/delete, visibility, start/end trim, parenting name, speed-ramp & motion-blur flags
- **Animation** — keyframes for Position/Scale/Rotation/Opacity, linear interpolation, easing per key (Linear, Bezier, Ease In/Out, Elastic, Bounce, Wave, Steps) with a graph editor
- **Effects library (68 built-in, all free)** — Blur family, color tools (Levels, Curves, Channel Mixer, Color Temperature…), Keying (Chroma Key), Stylize (Glow, Halftone, Glass, Iridescence…), Generate (Fractal Noise, Lightning, Starfield, Particles…), Motion streaks, Transitions, Distort (Turbulent Displace, Twitch, Tunnel…), plus 11 procedural 3D-shape effects — searchable by name/category, per-effect strength & enable toggles
- **Masks** — Rectangle/Ellipse masks (feather, opacity, expansion, inverted) and **Puppet pins** (tap to pin, stiff pins)
- **AI Depth from Picture** — bundled public models: MiDaS v2.1-small “Realtime” and Depth-Anything-V2-Small “Detailed” (see `assets/depth/NOTICE.txt` for licenses), run on-device with TFLite
- **AI Roto Brush** — Keyfree's own roto engine (`RotoEngine`): DeepLab-V3 tap segmentation (Google public model, Apache-2.0) + GrabCut-style edge refinement + whole-clip tracking propagation, plus a Person mask (Selfie Segmentation)
- **3D models** — import GLB/glTF/VRM/OBJ/STL/PLY (layers, clips, transforms; Draco unsupported)
- **Expressions** — per-layer JavaScript expression field (stored in project)
- **Plugins** — install `.kfplug` packs (ZIP with `plugin.json`); Keyfree's own SHA-256 checksum signing, verified on install
- **Export** — capture frame as PNG (CPU renderer at up to 1080px) and portable `.kf` projects
- **Settings** — language preferences (8 locales), interface size, canvas pinch-zoom, device info, build signing integrity status

## Build

Requirements: JDK 17+, Android SDK 36.

```bash
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Release signing fingerprint (optional): `-Pkeyfree.releaseSignerSha256=<HEX>`.

## Roadmap

- MP4 (H.264) video export via MediaCodec/MediaMuxer
- GPU (OpenGL ES) preview renderer & full 3D viewport (Filament)
- Pen masks with paths, optical-flow frame interpolation, camera tracking & stabilizer solvers
- Evaluating expressions at runtime, plugin shader effects

## License

MIT — see [LICENSE](LICENSE). ML model licenses are in `app/src/main/assets/depth/NOTICE.txt` and `app/src/main/assets/roto/`. Contributions welcome!
