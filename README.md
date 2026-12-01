# WebDisplay

Minecraft 26.3 Fabric mod — an in-world display block with a client-side browser integration foundation.

## Current milestone: 0.1.0

This first repository milestone creates the actual Fabric mod project and a placeable **Web Display** block. Right-clicking it opens a URL-entry screen. The URL validator accepts only absolute HTTP(S) URLs.

**Important:** Chromium/JCEF is not embedded yet. This build is a foundation milestone, not a working in-world web browser. The screen currently validates the URL and reports that the browser backend is pending. Live webpage rendering, mouse/keyboard forwarding, and server synchronization remain future milestones.

## Target toolchain

- Minecraft 26.3
- Java 25
- Fabric Loader 0.20.1
- Fabric Loom 1.19-SNAPSHOT
- Fabric API 0.167.0+26.3
- Gradle 9.8.2

These values follow the current FabricMC 26.3 example project.

## Build on Windows 10/11

1. Install a Java 25 JDK.
2. Install Gradle 9.8.2.
3. Open PowerShell in this repository.
4. Run `gradle build`.
5. Find the mod JAR in `build/libs/`.

GitHub Actions builds the project on pushes and pull requests and uploads the resulting JAR as a workflow artifact.

## Install

Put the built JAR into the `mods` folder of both:
- every Minecraft 26.3 Fabric client, and
- the Minecraft 26.3 Fabric dedicated server.

Install a matching Fabric API on both sides.

## Roadmap

- [x] Fabric 26.3 Gradle project
- [x] Registered display block and block item
- [x] Display block model, texture, language files, recipe and loot table
- [x] Client URL-entry screen and HTTP(S)-only URL validation
- [ ] Chromium/JCEF native backend for Windows x64
- [ ] Browser frame -> Minecraft dynamic texture
- [ ] Mouse, keyboard, wheel, focus and resize forwarding
- [ ] Server-authoritative display state and URL synchronization
- [ ] Permission controls and lifecycle cleanup

## Security

The browser backend must not expose a JavaScript-to-native bridge by default. Local file URLs, downloads, arbitrary filesystem access and native command execution must remain disabled. Server synchronization should send validated display state, not executable page content.

## License

MIT. See [LICENSE](LICENSE).
