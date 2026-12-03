# Aetherium HoloMedia Client

Optional Fabric client companion for advanced AETHERIUM multimedia displays.

## Target environment

- Minecraft 1.21.4
- Fabric
- Java 21
- Server counterpart: `Aetherium-HoloMedia` (Paper 1.21.4)

## Planned capabilities

- Render synchronized image and animated-image surfaces in the 3D world.
- Render advanced hologram materials, transitions and display effects.
- Provide local media cache with explicit size limits and cleanup.
- Per-player audio controls and playback preferences.
- Custom cinematic/loading presentation where supported by Minecraft client lifecycle.
- Receive authenticated, versioned display instructions from the Paper plugin.

## YouTube support — implementation constraint

A normal Fabric screen renderer cannot directly play a YouTube webpage. In-world YouTube playback requires a compliant embedded-player/browser integration, compatible with YouTube's official player requirements and the client's runtime. Do not extract streams, download YouTube media, remove ads, or bypass player restrictions.

The implementation must first validate whether a supported embedded-player approach can be shipped safely and reliably. If not, provide an explicit open-in-browser fallback rather than pretending the video is playing inside Minecraft.

## Architecture requirements

- Keep server permissions and display ownership authoritative on Paper.
- Validate all network URLs and reject unsafe schemes.
- Do not execute arbitrary remote scripts or accept arbitrary local file paths.
- Use bounded texture dimensions, memory budgets, download sizes and cache lifetime.
- Avoid blocking the render thread; perform I/O asynchronously and marshal texture updates safely.
- Gracefully degrade when the companion mod is absent or a media backend is unavailable.

## Status

Repository initialized. Fabric project scaffolding, rendering backend, protocol and automated builds are pending.
