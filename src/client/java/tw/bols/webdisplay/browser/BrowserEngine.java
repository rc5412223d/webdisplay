package tw.bols.webdisplay.browser;

import tw.bols.webdisplay.WebDisplayMod;

/**
 * Adapter boundary for the native Chromium/JCEF runtime.
 *
 * The native runtime is intentionally not bundled in milestone 0.1.0.
 * It needs a separately pinned Windows x64 distribution and lifecycle
 * integration with Minecraft's render/input thread before it can be enabled.
 */
public final class BrowserEngine {
    private BrowserEngine() {
    }

    public static boolean isAvailable() {
        return false;
    }

    public static void load(String url) {
        if (!UrlPolicy.isAllowed(url)) {
            throw new IllegalArgumentException("Only absolute HTTP(S) URLs are allowed.");
        }

        if (!isAvailable()) {
            WebDisplayMod.LOGGER.warn("Chromium backend is not installed; validated URL was not opened.");
            return;
        }

        // TODO(WebDisplay 0.2): forward URL to the JCEF browser instance.
    }
}
