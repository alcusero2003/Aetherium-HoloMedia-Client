# AETHERIUM HoloMedia Client

Optional Fabric client companion for Paper 1.21.4 servers.

## Current support

- PNG/JPEG static panels.
- Animated GIF panels, with frame timing and GIF disposal/transparency compositing.
- Direct HTTPS MP4 panels decoded in-world with the pure-Java JCodec decoder (H.264).
- Server-synchronized size, position, height offset and orientation.
- Bounded asynchronous media downloads, image/video dimensions, GIF frame count and private-network rejection.
- Spatial in-world audio holograms for server-owned MP3/WAV assets, with a shared playback timeline, automatic download and proximity attenuation.
- External-player fallback for YouTube and external audio URLs.
- Sakura Eternal title-screen soundtrack: downloads the configured MP3 asynchronously, decodes it locally, loops on the title screen, pauses outside the title screen, and can be toggled with **K**.

## Sakura Eternal soundtrack

The title-screen soundtrack is loaded from the AETHERIUM-MUSIC-ASSETS GitHub repository. The project owner has confirmed that permission to distribute this recording has been obtained from its author for use in AETHERIUM.

MP3 decoding is bundled in the client mod; no separate player is required. Download and decoding run on a daemon thread so the Minecraft render thread is not blocked. The audio pauses when leaving the title screen and resumes when returning. Press **K** to enable or disable it. Java Sound audio-device support is required.

Keep the author's permission and any supplied attribution details with the project's asset records. If the author specifies a credit line, include that exact wording in the public AETHERIUM credits.

## Synchronized in-world audio

1. Copy an authorized `.mp3` or `.wav` file into `plugins/AetheriumHoloMedia/media/audio/`.
2. Register it with `/hm library add <id> audio <filename>`.
3. Create or select a HoloMedia display and assign it with `/hm setasset <display> <id>`.
4. Install this optional Fabric client mod on players' clients. The server transfers the asset through the existing bounded, SHA-256-verified plugin channel; clients do not need to upload or configure the file.
5. Audio follows the hologram: it loops while the player is within 40 blocks, fades with distance, and pauses outside range or in another world. A server-side start timestamp lets clients seek to the same playback position after downloading.

The first implementation uses Java Sound on the player's computer. Output-device support is required; Minecraft's in-game master/music sliders do not currently control this Java Sound stream. Vanilla clients cannot play these custom audio holograms. Use MP3 or WAV for the supported formats; OGG is not guaranteed by the current decoder.

## In-world MP4 panels

1. Host a direct `.mp4` file over public HTTPS.
2. Create a HoloMedia display with type `video` and set its source to that direct MP4 URL.
3. Install this optional Fabric mod on each client. The panel downloads and decodes locally and loops when it reaches the end.
4. The decoder publishes up to about 10 frames per second to the world renderer. Video textures are replaced instead of accumulating one GPU texture per frame.

Current safety and compatibility limits:

- MP4 files up to 128 MiB; maximum decoded frame size 4096 × 4096 / 12 megapixels.
- Output is scaled down to at most 1280 × 720.
- At most two in-world videos decode simultaneously per client.
- The first decoder target is H.264 in MP4. Codec/profile variations may not decode; unsupported videos should use the external-player fallback.
- This first pass is video-only: it does not yet play the MP4 audio track.
- JCodec is pure Java and slower than native FFmpeg, so long/high-bitrate files may use more CPU. Keep lobby promos encoded at modest bitrates and 720p or below.

## YouTube and external links

1. Look directly at a YouTube or audio panel (within 12 blocks).
2. Press **O**. The configured URL opens in the operating system's default browser/player.
3. You can change the key in Options → Controls → AETHERIUM HoloMedia.

YouTube links are opened as ordinary official YouTube URLs. This mod does not download YouTube media, extract stream URLs, bypass ads, or circumvent embed restrictions. A YouTube URL is not an in-world video source; use a direct MP4 URL for in-world playback.

## Network and privacy

- HTTPS only, standard port 443, no redirects.
- Local/private/link-local/multicast destinations are rejected.
- Image downloads are limited to 12 MiB; direct MP4 downloads are limited to 128 MiB.
- Media is downloaded and cached on each player's own computer. The server distributes only display definitions and source URLs.

## Compatibility

- Minecraft Java 1.21.4
- Fabric Loader 0.16.10+
- Fabric API
- Java 21
- Server side: Paper 1.21.4 with Aetherium-HoloMedia
