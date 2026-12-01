package tw.bols.webdisplay.browser;

import java.awt.Point;
import java.awt.Rectangle;
import java.io.File;
import java.nio.ByteBuffer;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import me.friwi.jcefmaven.CefAppBuilder;
import me.friwi.jcefmaven.MavenCefAppHandlerAdapter;
import org.cef.CefApp;
import org.cef.CefClient;
import org.cef.browser.CefBrowser;
import org.cef.handler.CefRenderHandlerAdapter;
import tw.bols.webdisplay.WebDisplayMod;

/**
 * One shared off-screen Chromium instance for the local display.
 * CEF callbacks never touch Minecraft rendering state: they publish an immutable
 * BGRA frame snapshot which the render thread can upload later.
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
            cefClient.addRenderHandler(new CefRenderHandlerAdapter() {
                @Override
                public Rectangle getViewRect(CefBrowser cefBrowser) {
                    return new Rectangle(0, 0, VIEW_WIDTH, VIEW_HEIGHT);
                }

                @Override
                public Point getScreenPoint(CefBrowser cefBrowser, Point viewPoint) {
                    return new Point(viewPoint);
                }

                @Override
                public void onPaint(
                        CefBrowser cefBrowser,
                        boolean popup,
                        Rectangle[] dirtyRects,
                        ByteBuffer buffer,
                        int width,
                        int height
                ) {
                    if (popup || width <= 0 || height <= 0) {
                        return;
                    }

                    ByteBuffer pixels = buffer.duplicate();
                    byte[] bgra = new byte[pixels.remaining()];
                    pixels.get(bgra);
                    FRAME.set(new Frame(width, height, bgra, System.nanoTime()));
                    state = "rendering";
                }
            });

            browser = cefClient.createBrowser("about:blank", true, false);
            browser.loadURL(url);
            state = "loading";
            WebDisplayMod.LOGGER.info("Chromium browser initialized for WebDisplay.");
        } catch (Throwable error) {
            state = "failed";
            throw new IllegalStateException("Could not initialize the JCEF browser runtime.", error);
        }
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
