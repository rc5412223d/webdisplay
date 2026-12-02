# WebDisplay development roadmap

## 0.1.0 — project foundation
- [x] Fabric 26.3 common/client split
- [x] Placeable Web Display block and block item
- [x] Client URL form with HTTP(S)-only validation
- [x] Windows GitHub Actions build job

## 0.2.x — Chromium display prototype
- [x] JCEF off-screen browser initialization
- [x] Copy Chromium BGRA frames from paint callbacks
- [x] Convert frames to a Minecraft dynamic texture
- [x] Render the dynamic texture on the north face of the display block
- [x] Release the dynamic texture and close JCEF on client shutdown
- [ ] Validate browser startup and visible rendering in a real Minecraft client
- [ ] Add native runtime recovery after startup failure

## 0.3.0 — input and display controls
- [x] Basic Back / Reload / Stop browser controls
- [x] Interactive 16:9 browser preview in the URL screen
- [x] Mouse move, click, drag and wheel forwarding from the preview
- [x] Keyboard and text input forwarding
- [ ] Direct raycast interaction on the physical display block
- [ ] Browser back/forward/reload controls
- [ ] Configurable display resolution and facing direction

## 0.4.0 — multiplayer
- [ ] Per-block browser configuration and lifecycle
- [ ] Server-authoritative URL updates
- [ ] Client receives display state for nearby blocks
- [ ] Permissions and update throttling

## Security requirements
- Deny file:, javascript:, data: and unknown schemes as top-level navigations
- Disable downloads and file chooser by default
- No JavaScript-to-native bridge by default
- Do not expose server filesystem or process APIs to web content
- Bound page resolution, FPS, memory and number of browser instances
