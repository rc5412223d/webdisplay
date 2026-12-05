# WebDisplay development roadmap

## 0.1 — Foundation
- [x] Fabric 26.3 project and placeable block
- [x] Windows CI build

## 0.2 — Chromium rendering
- [x] JCEF off-screen Chromium bootstrap
- [x] BGRA frame capture and dynamic texture upload
- [x] In-world block-face rendering
- [x] Shutdown cleanup

## 0.3 — Browser interaction and persistence
- [x] URL configuration toolbar (no in-GUI browser preview)
- [x] In-world block-surface mouse click and drag forwarding
- [x] In-world mouse wheel forwarding from the focused screen surface
- [x] In-world keyboard, Unicode text and SDL IME preedit forwarding
- [x] URL and owner persistence in block entity data
- [x] Facing direction north/east/south/west
- [x] Independent browser session and texture per display
- [x] Browser count limit, idle cleanup and disconnect cleanup
- [x] Retry failed browser startup only on explicit user action (prevent per-frame retry loops)
- [x] Dispose partially initialized JCEF runtime after startup failure
- [x] Use the Fabric game directory for JCEF runtime files
- [x] Use thread-safe dynamic texture cache maps
- [x] Block popups and non-HTTP(S) main-frame navigation

## 0.4 — Multiplayer
- [x] Serverbound URL update payload
- [x] Server validation and block-distance check
- [x] First-configuring-player ownership and operator override
- [x] Block entity URL synchronization to tracking clients
- [x] Client-local Chromium rendering from synchronized URLs

## 0.5 — Multi-block screens
- [x] Configure a rectangular screen up to 8 × 8 tiles (64 blocks total)
- [x] Server validation that all tiles exist and share the same facing
- [x] One shared browser session with per-tile UV cropping
- [x] Map clicks and drags from every tile into full-screen browser coordinates
- [x] Disband links when a screen tile is removed by a player

## Remaining runtime verification
- [ ] First-run JCEF native download on Windows 10/11 x64
- [ ] Test singleplayer and dedicated-server URL synchronization
- [ ] Test single-block and multi-block rendering, all four facings, tile UV cropping and input coordinate mapping
- [ ] Test wheel / keyboard input and SDL IME composition in game
- [ ] Test memory/performance with multiple displays
- [ ] Verify compatibility with websites using video, auth, forms and dynamic content
