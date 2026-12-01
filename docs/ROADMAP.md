# WebDisplay development roadmap

## 0.1.0 — project foundation
- Fabric 26.3 common/client split
- Placeable display block and block item
- Client URL form with HTTP(S)-only validation
- Windows GitHub Actions build job

## 0.2.0 — embedded browser
- Pin a known-good JCEF/CEF revision
- Package Windows x64 native binaries and required notices
- Create and destroy browser instances with client lifecycle
- Render browser frames through a Minecraft dynamic texture
- Support resize and focus

## 0.3.0 — input
- Mouse move, click and wheel forwarding
- Keyboard and text input forwarding
- Browser back/forward/reload controls

## 0.4.0 — multiplayer
- Block entity stores validated display configuration
- Server-authoritative URL updates
- Client receives display state for nearby blocks
- Permissions and update throttling

## Security requirements
- Deny file:, javascript:, data: and unknown schemes as top-level navigations
- Disable downloads and file chooser by default
- No JavaScript-to-native bridge by default
- Do not expose server filesystem or process APIs to web content
- Bound page resolution, FPS, memory and number of browser instances
