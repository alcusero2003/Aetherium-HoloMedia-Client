# Aetherium HoloMedia Client

Optional Fabric client companion for advanced AETHERIUM world-space media panels.

## Target environment
- Minecraft 1.21.4
- Fabric Loader and Fabric API
- Java 21
- Server counterpart: [Aetherium-HoloMedia](https://github.com/alcusero2003/Aetherium-HoloMedia) (Paper 1.21.4)

## Implemented
- Receives server-authoritative display snapshots through `aetherium:holomedia_sync`.
- Renders world-space image panels with configurable dimensions, vertical offset, yaw/pitch or camera-facing orientation.
- Asynchronous HTTPS PNG/JPEG download and local cache.
- Network safeguards: standard HTTPS port only, private/local host rejection, redirects disabled, 12 MiB download cap, 4096-pixel dimension cap and 12-megapixel pixel cap.
- Build JARs are published as GitHub Release assets to avoid consuming Actions artifact storage.

## Current media support
- Static PNG and JPEG image panels are implemented.
- GIF animation, video playback, audio playback and YouTube in-world embedding are not implemented yet.
- A YouTube URL is not itself a playable video stream. Any future in-game player must comply with official embed/player requirements; do not extract streams, download media, remove ads or bypass restrictions.
- If an official embedded player cannot be supported reliably, the mod must offer a clear open-in-browser fallback instead of pretending to play video inside Minecraft.

## Install
1. Install Fabric Loader for Minecraft 1.21.4.
2. Install the matching Fabric API version.
3. Download the latest non-sources JAR from:
   https://github.com/alcusero2003/Aetherium-HoloMedia-Client/releases
4. Place the mod JAR in the client's `mods` folder.
5. Join a server running the matching Paper HoloMedia plugin.

The companion is optional. Players without it will not see the advanced remote image panels.

## Build
Run `gradle clean build` with Java 21. GitHub Actions publishes the runnable client JAR as a Release asset after successful pushes to `main`.
