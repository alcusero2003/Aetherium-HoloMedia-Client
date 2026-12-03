# AETHERIUM HoloMedia Client

Optional Fabric client companion for Paper 1.21.4 servers.

## Current support

- PNG/JPEG static panels.
- Animated GIF panels, with frame timing and GIF disposal/transparency compositing.
- Server-synchronized size, position, height offset and orientation.
- HTTPS-only media fetches with bounded download size, image dimensions, frame count and private-network rejection.
- External-player fallback for `video`, `youtube` and `audio` display types.

## Open a video or YouTube panel

1. Join a server with the Paper HoloMedia plugin and this client mod installed.
2. Look directly at a video, YouTube or audio panel (within 12 blocks).
3. Press **O**. The configured URL opens in the operating system's default browser/player.
4. You can change the key in Options → Controls → AETHERIUM HoloMedia.

YouTube links are opened as ordinary official YouTube URLs. This mod does not download YouTube media, extract stream URLs, bypass ads, or circumvent embed restrictions.

## Important playback limitation

The current video/YouTube implementation is an external-player fallback, not an in-world video decoder or embedded browser. The Paper plugin cannot force clients to play video. True in-world MP4/WebM playback and an embedded YouTube player require a separately evaluated, redistributable decoder/browser runtime and additional platform testing. Until that exists, the client does not pretend a still image is a playing video.

## Compatibility

- Minecraft Java 1.21.4
- Fabric Loader 0.16.10+
- Fabric API
- Java 21
- Server side: Paper 1.21.4 with Aetherium-HoloMedia
