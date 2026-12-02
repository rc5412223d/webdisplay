# WebDisplay

A Fabric 26.3 mod that renders real Chromium web pages on placeable Minecraft display blocks.

## Target platform

- Minecraft 26.3
- Fabric Loader 0.20.1
- Fabric API 0.167.0+26.3
- Java 25
- Windows 10/11 x64 client (JCEF native runtime target)

## Features in the current implementation

- Craftable Web Display block with horizontal facing.
- One URL and one local Chromium browser session per display block.
- Per-block browser frames uploaded to independent Minecraft dynamic textures.
- Live web page texture drawn on each display's facing side.
- Right-clicking the block opens an interactive 16:9 browser screen.
- Mouse movement, left/right/middle click, drag, wheel, keyboard and text input forwarding.
- Back, Reload, Stop, Load and Clear controls.
- HTTP/HTTPS-only URL validation on both client and server.
- URL and owner persisted in block entity data and synchronized to tracking clients.
- Server-side URL change validation, 8-block interaction distance, owner protection and operator override.
- Browser session cap (4 per client) and idle-session cleanup.
- Client shutdown releases GPU textures and JCEF browser instances.

## Multiplayer behavior

The server stores the canonical URL and synchronizes the block entity state. Each client independently opens that URL in its own local Chromium runtime and renders its own copy of the page. This mod does not stream a player's browser window or cookies to other players, and page scroll/login state is not synchronized between clients.

The first player to successfully configure an unowned display becomes its owner. The owner and server operators (permission level 2) can change or clear the URL. Players must be within 8 blocks to submit URL changes.

## Known limitations

- The in-world block face is a display surface; interactive input is performed in the right-click browser screen, not by directly raycasting on the 3D face.
- A maximum of four active Chromium instances are allowed per client to limit memory and GPU use.
- JCEF downloads/extracts its Windows native runtime on first use. The first browser startup requires internet access and may take longer than subsequent launches.
- A successful CI build validates compilation and artifact creation only. The mod still needs real Minecraft client and dedicated-server testing.
- Native JCEF runtime is currently targeted at Windows 10/11 x64. Other operating systems can load the mod but cannot start the embedded browser.

## Build

Install Java 25 and Gradle 9.8.2, then run:

```powershell
gradle build
```

The mod JAR is generated in `build/libs/`. GitHub Actions builds the project on Windows and publishes a `WebDisplay-26.3-Fabric` artifact.

## Install

Install the mod and matching Fabric API on both the client and the dedicated server. Players need the client mod because Chromium is rendered locally. The server mod stores and synchronizes each display's URL.

## Security

- Only valid absolute HTTP and HTTPS URLs are accepted.
- The server validates every URL update, distance and ownership.
- The browser exposes no JavaScript-to-native bridge.
- Local file URLs and other non-HTTP(S) top-level schemes are rejected.
- Browser instances are limited to four per client and are cleaned up when idle.
- Do not enter credentials into websites you do not trust.

## License

MIT. See [LICENSE](LICENSE).
