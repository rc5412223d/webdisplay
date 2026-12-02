# WebDisplay

Minecraft 26.3 Fabric mod — a placeable in-world browser display powered by Chromium.

## Current milestone: 0.2.2

- Placeable Web Display block and item.
- Client URL-entry screen with strict HTTP(S)-only validation.
- URL field remembers the current browser address while the screen is reopened.
- Back, Reload and Stop controls run on the JCEF worker thread.
- JCEF / Chromium runtime initialized in off-screen rendering mode.
- Browser paint callbacks capture BGRA frames.
- Captured frames are converted into a Minecraft dynamic texture on the client tick.
- The dynamic texture is rendered on the north face of every Web Display block on that client.
- The URL screen now includes a 16:9 interactive browser preview using the same live texture.
- Mouse move, left/right/middle click, drag, wheel, keyboard press/release and typed characters are forwarded to the JCEF off-screen browser.
- Client shutdown releases the dynamic texture and schedules JCEF browser cleanup.
- JCEF is included as a nested client library; native Windows binaries are downloaded to `webdisplay/jcef` on first browser launch.

**Current prototype limitations:**
- One browser instance and one browser frame are shared by all Web Display blocks on the same client.
- The rendered block face is currently the north face only.
- Browser input is currently available through the interactive preview in the URL screen; direct raycast interaction on the physical block face is not implemented yet.
- The URL is currently selected locally; server-authoritative URL synchronization is not implemented yet.
- Native JCEF startup and in-game rendering still need a real Minecraft client test; a successful CI build confirms compilation, not runtime compatibility.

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

Install the mod and matching Fabric API on the client. The dedicated server can load the common block and block-entity registration without loading JCEF. Install the mod on both client and server for the intended multiplayer configuration.

## Security

- Only HTTP and HTTPS top-level URLs are accepted.
- No JavaScript-to-native bridge is exposed.
- Downloads and local-file navigation are not enabled by this mod.
- Do not enter credentials into websites you do not trust.

## Roadmap

- [x] Fabric 26.3 project and display block
- [x] JCEF Chromium runtime bootstrap
- [x] Off-screen BGRA frame capture
- [x] Upload frames as a Minecraft dynamic texture
- [x] Render the browser texture on the display block
- [x] Interactive in-game browser preview with mouse, wheel and keyboard event forwarding
- [ ] Direct raycast input on the physical block face
- [ ] Per-block browser instances
- [ ] Server-authoritative URL synchronization
- [ ] Display facing direction and resize options
- [ ] Permission controls and update throttling

## License

MIT. See [LICENSE](LICENSE).
