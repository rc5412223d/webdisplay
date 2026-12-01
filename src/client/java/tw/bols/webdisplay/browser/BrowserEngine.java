package tw.bols.webdisplay.browser;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import me.friwi.jcefmaven.CefAppBuilder;
import me.friwi.jcefmaven.MavenCefAppHandlerAdapter;
import org.cef.CefApp;
import org.cef.CefClient;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefPaintEvent;
import tw.bols.webdisplay.WebDisplayMod;

/**
 * Shared Chromium browser runtime.
 *
 * JCEF delivers off-screen paint notifications through the render handler
 * belonging to each CefBrowser. Frames are copied before the callback returns
 * so Minecraft can safely consume them on its render thread later.
 */
public final class BrowserEngine {
    public static final int VIEW_WIDTH = 1280;
    public static final int VIEW_HEIGHT = 720;

    private static final ExecutorService CEF_STARTER = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "WebDisplay-CEF-Startup");
        thread.setDaemon(true);
        return thread;
    });

    private static final AtomicReference<Frame> FRAME = new AtomicReference<>();
    private static volatile CefApp cefApp;
    private static volatile CefClient cefClient;
    private static volatile CefBrowser browser;
    private static volatile String state = "not_started";
    private static volatile CompletableFuture<Void> startup;

    private BrowserEngine() {
    }

    public static synchronized CompletableFuture<Void> load(String url) {
        if (!UrlPolicy.isAllowed(url)) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException("Only absolute HTTP(S) URLs are allowed.")
            );
        }

        if (startup == null) {
            state = "starting";
            startup = CompletableFuture.runAsync(() -> startAndLoad(url), CEF_STARTER);
        } else {
            startup = startup.thenRunAsync(() -> {
                CefBrowser current = browser;
                if (current == null) {
                    throw new IllegalStateException("Chromium browser is not ready.");
                }
                current.loadURL(url);
                state = "loading";
            }, CEF_STARTER);
        }

        return startup;
    }

    private static void startAndLoad(String url) {
        try {
            CefAppBuilder builder = new CefAppBuilder();
            File installDir = new File(
                    System.getProperty("user.dir"),
                    "webdisplay/jcef"
            );
            builder.setInstallDir(installDir);
            builder.getCefSettings().windowless_rendering_enabled = true;
            builder.addJcefArgs("--disable-gpu", "--disable-gpu-compositing");
            builder.setAppHandler(new MavenCefAppHandlerAdapter() {
                @Override
                public void stateHasChanged(CefApp.CefAppState newState) {
                    if (newState == CefApp.CefAppState.TERMINATED) {
                        state = "terminated";
                    }
                }
            });

            cefApp = builder.build();
            cefClient = cefApp.createClient();
            browser = cefClient.createBrowser("about:blank", true, false);

            if (browser.getRenderHandler() == null) {
                throw new IllegalStateException("JCEF did not create an off-screen render handler.");
            }

            browser.getRenderHandler().setOnPaintListener(BrowserEngine::captureFrame);
            browser.getUIComponent().setSize(VIEW_WIDTH, VIEW_HEIGHT);
            browser.setWindowlessFrameRate(30);
            browser.loadURL(url);
            state = "loading";
            WebDisplayMod.LOGGER.info("Chromium browser initialized for WebDisplay.");
        } catch (Throwable error) {
            state = "failed";
            throw new IllegalStateException("Could not initialize the JCEF browser runtime.", error);
        }
    }

    private static void captureFrame(CefPaintEvent event) {
        if (event == null || event.getPopup()) {
            return;
        }

        BufferedImage image = event.getRenderedFrame();
        if (image == null) {
            return;
        }

        int width = image.getWidth();
        int height = image.getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }

        int[] argb = image.getRGB(0, 0, width, height, null, 0, width);
        byte[] bgra = new byte[argb.length * 4];
        for (int i = 0, p = 0; i < argb.length; i++) {
            int pixel = argb[i];
            bgra[p++] = (byte) pixel;
            bgra[p++] = (byte) (pixel >>> 8);
            bgra[p++] = (byte) (pixel >>> 16);
            bgra[p++] = (byte) (pixel >>> 24);
        }

        FRAME.set(new Frame(width, height, bgra, System.nanoTime()));
        state = "rendering";
    }

    public static boolean isAvailable() {
        return browser != null;
    }

    public static String getState() {
        return state;
    }

    public static Frame getLatestFrame() {
        return FRAME.get();
    }

    public static void shutdown() {
        CEF_STARTER.execute(() -> {
            try {
                if (browser != null) {
                    browser.getRenderHandler().setOnPaintListener(null);
                    browser.close(true);
                    browser = null;
                }
                if (cefClient != null) {
                    cefClient.dispose();
                    cefClient = null;
                }
                if (cefApp != null) {
                    cefApp.dispose();
                    cefApp = null;
                }
                FRAME.set(null);
                startup = null;
                state = "stopped";
            } catch (Throwable error) {
                WebDisplayMod.LOGGER.warn("Error while shutting down Chromium.", error);
            }
        });
    }

    public record Frame(int width, int height, byte[] bgra, long capturedAtNanos) {
        public Frame {
            bgra = bgra.clone();
        }

        @Override
        public byte[] bgra() {
            return bgra.clone();
        }
    }
}
