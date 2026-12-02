# WebDisplay roadmap

## 0.1 — Foundation
- [x] Fabric 26.3 project and placeable block
- [x] Windows CI build

## 0.2 — Chromium rendering
- [x] JCEF off-screen Chromium bootstrap
- [x] BGRA frame capture and dynamic texture upload
- [x] In-world block-face rendering
- [x] Shutdown cleanup

## 0.3 — Browser interaction and persistence
- [x] URL screen with Back / Reload / Stop / Load / Clear
- [x] Mouse, click, drag, wheel, keyboard and typed-character forwarding
- [x] URL and owner persistence in block entity data
- [x] Facing direction (north/east/south/west)
- [x] Independent browser session and texture per display
- [x] Browser count limit and idle cleanup

## 0.4 — Multiplayer
- [x] Serverbound URL update payload
- [x] Server validation and block-distance check
- [x] First-configuring-player ownership and operator override
- [x] Block entity URL synchronization to tracking clients
- [x] Client-local Chromium rendering from synchronized URLs

## Remaining validation
- [ ] Test first-run JCEF native download on Windows 10/11 x64
- [ ] Test singleplayer and dedicated-server URL synchronization
- [ ] Test facing direction and display texture alignment in game
- [ ] Test browser memory usage with multiple displays
- [ ] Test websites with complex JavaScript, video and file downloads
