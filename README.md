# WebDisplay

A Fabric 26.3 mod that renders real Chromium web pages on placeable Minecraft display blocks.

## Target platform

- Minecraft 26.3
- Fabric Loader 0.20.1
- Fabric API 0.167.0+26.3
- Java 25
- Windows 10/11 x64 client (JCEF native runtime target)

## Implemented features

- Craftable Web Display block with north/east/south/west facing.
- Persistent URL and owner data for every block.
- One independent local Chromium browser session and GPU texture per display.
- 1280×720 off-screen Chromium rendering on the display's front face.
- Interactive 16:9 browser screen opened by right-clicking a display.
- Mouse movement, left/right/middle click, drag, wheel, keyboard and text input forwarding.
- Back, Reload, Stop, Load and Clear controls; Enter submits the URL.
- Server-authoritative URL updates, tracking-client block entity synchronization and owner/operator access control.
- Server checks HTTP(S), 8-block update distance, target block type and ownership.
- Browser count capped at four, idle sessions cleaned up, world disconnect closes all local sessions.
- Popup windows and top-level non-HTTP(S) navigations are blocked.
- No JavaScript-to-native bridge is exposed.
- GPU textures and native browser instances are released during cleanup.

## Multiplayer behavior

The server saves the canonical URL in each block entity and synchronizes it to clients tracking that block. Each player independently loads the page in their local Chromium runtime. This mod does not stream a player's browser window, cookies or session to other players; page scroll and login state remain local to each player.

The first player to configure an unowned display becomes its owner. The owner and server operators can change or clear its URL. Players must be within 8 blocks to submit updates.

## Usage

1. Install the mod and Fabric API on the client and server.
2. Craft and place a Web Display block. Its front face points toward the player.
3. Right-click the block to open its URL toolbar.
4. Enter an HTTP or HTTPS address and press Load (or Enter).
5. Left-click the rendered browser surface in the world to interact with page elements; the click is mapped to the corresponding Chromium pixel and will not mine the display. Right-click opens the browser toolbar. In the toolbar preview, use mouse, wheel and keyboard directly.
6. Use Back, Reload or Stop as needed. Clear removes the block's saved URL and stops its browser session.

The first Chromium startup downloads and extracts its Windows native runtime into `webdisplay/jcef`; internet access is required for the first launch.

## Resource limits and compatibility

- Maximum four browser instances per client; inactive sessions close after 30 seconds.
- Chromium uses 1280×720 off-screen frames with a reduced frame/upload rate to limit load.
- Native JCEF is currently supported on Windows 10/11 x64. Other operating systems can use the common block data but cannot start the embedded browser.
- Websites requiring unusual DRM, hardware video decode, native file dialogs, downloads or pop-up windows may not work. Pop-ups and non-HTTP(S) top-level navigation are intentionally blocked.

## Validation status

GitHub Actions compiles the mod and packages its JAR on Windows. This confirms source/API compatibility and artifact creation, not actual in-game behavior. Test on a Windows 10/11 x64 Minecraft 26.3 Fabric client and a dedicated server before using it on a public server.

## Build

Install Java 25 and Gradle 9.8.2, then run:

```powershell
gradle build
```

The JAR is generated in `build/libs/`. GitHub Actions uploads a `WebDisplay-26.3-Fabric` artifact.

## License

MIT. See [LICENSE](LICENSE).
