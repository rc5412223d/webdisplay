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
- [x] URL and owner persistence in block entity data
- [x] Facing direction north/east/south/west
- [x] Independent browser session and texture per display
- [x] Browser count limit, idle cleanup and disconnect cleanup
- [x] Retry failed browser startup and prevent duplicate URL reload loops
- [x] Block popups and non-HTTP(S) main-frame navigation

## 0.4 — Multiplayer
- [x] Serverbound URL update payload
- [x] Server validation and block-distance check
- [x] First-configuring-player ownership and operator override
- [x] Block entity URL synchronization to tracking clients
- [x] Client-local Chromium rendering from synchronized URLs

## Remaining runtime verification
- [ ] First-run JCEF native download on Windows 10/11 x64
- [ ] Test singleplayer and dedicated-server URL synchronization
- [ ] Test block facing, textures and direct surface input in game
- [ ] Test memory/performance with multiple displays
- [ ] Verify compatibility with websites using video, auth, forms and dynamic content
