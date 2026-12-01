# WebDisplay

Minecraft 26.3 Fabric mod — a placeable display block and embedded Chromium browser foundation.

## Current milestone: 0.2.0

- Placeable Web Display block and item.
- Client URL-entry screen with strict HTTP(S)-only validation.
- JCEF / Chromium runtime initialized in off-screen rendering mode.
- Browser paint callbacks copy BGRA frames into a thread-safe frame snapshot.
- JCEF is included as a nested client library; native Windows binaries are downloaded to `webdisplay/jcef` on first browser launch.

**Still in development:** The captured Chromium frame is not yet uploaded to a Minecraft GPU texture or drawn on the block face. Mouse/keyboard forwarding and server-authoritative URL synchronization are also not implemented yet. This is not yet the complete in-world browser requested.

## Toolchain

- Minecraft 26.3
- Fabric Loader 0.20.1
- Fabric API 0.167.0+26.3
- Java 25
- Gradle 9.8.2
- JCEF Maven 152.0.6

## Build on Windows 10/11

Install Java 25 and Gradle 9.8.2, then run `gradle build`. The JAR is generated in `build/libs/`. GitHub Actions builds it on Windows and uploads the artifact.

## Install

Install the mod and matching Fabric API on the client. The dedicated server can load the mod's common block registration, but the browser runtime is client-only. Install on both client and server for the intended synchronized multiplayer build.

## Security

- Only HTTP and HTTPS top-level URLs are accepted.
- No JavaScript-to-native bridge is exposed.
- Downloads and local-file navigation are not enabled by this mod.
- Do not enter credentials into websites you do not trust.

## Roadmap

- [x] Fabric 26.3 project and display block
- [x] JCEF Chromium runtime bootstrap
- [x] Off-screen BGRA frame capture
- [ ] Upload frames as a Minecraft dynamic texture
- [ ] Render the browser texture on the display block
- [ ] Mouse, keyboard, wheel and focus forwarding
- [ ] Block entity configuration and server synchronization
- [ ] Permission controls and lifecycle cleanup

## License

MIT. See [LICENSE](LICENSE).
