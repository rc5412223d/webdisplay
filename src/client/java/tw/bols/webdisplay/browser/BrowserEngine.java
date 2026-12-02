package tw.bols.webdisplay.browser;

import java.awt.Component;
import java.awt.EventQueue;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.nio.ByteBuffer;
import java.io.File;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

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
 * JCEF's off-screen browser exposes an AWT component whose listeners forward
 * synthetic input events into CEF. Input events are dispatched on the AWT
 * event queue; frame uploads remain on Minecraft's client thread.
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
    private static volatile String currentUrl = "";
    private static volatile String uiMessage = "Enter a web address and press Load.";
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
            currentUrl = url;
            uiMessage = "Starting Chromium...";
        } else {
            startup = startup.thenRunAsync(() -> {
                CefBrowser current = browser;
                if (current == null) {
                    throw new IllegalStateException("Chromium browser is not ready.");
                }
                current.loadURL(url);
                currentUrl = url;
                state = "loading";
                uiMessage = "Loading " + url;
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
            currentUrl = url;
            state = "loading";
            uiMessage = "Chromium started. Waiting for page paint...";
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

        ByteBuffer rendered = event.getRenderedFrame();
        if (rendered == null) {
            return;
        }

        int width = event.getWidth();
        int height = event.getHeight();
        if (width <= 0 || height <= 0 || rendered.remaining() < width * height * 4) {
            return;
        }

        ByteBuffer pixels = rendered.duplicate();
        pixels.rewind();
        byte[] bgra = new byte[width * height * 4];
        pixels.get(bgra);

        FRAME.set(new Frame(width, height, bgra, System.nanoTime()));
        state = "rendering";
        uiMessage = "Page frame received.";
    }

    public static String getCurrentUrl() {
        return currentUrl;
    }

    public static String getUiMessage() {
        return uiMessage;
    }

    public static void setUiMessage(String message) {
        uiMessage = message == null ? "" : message;
    }

    public static void goBack() {
        CEF_STARTER.execute(() -> {
            CefBrowser current = browser;
            if (current != null && current.canGoBack()) {
                current.goBack();
                state = "loading";
                uiMessage = "Navigating back...";
            } else {
                uiMessage = "No previous page in browser history.";
            }
        });
    }

    public static void reload() {
        CEF_STARTER.execute(() -> {
            CefBrowser current = browser;
            if (current != null) {
                current.reload();
                state = "loading";
                uiMessage = "Reloading page...";
            } else {
                uiMessage = "Browser has not started yet.";
            }
        });
    }

    public static void stop() {
        CEF_STARTER.execute(() -> {
            CefBrowser current = browser;
            if (current != null) {
                current.stopLoad();
                state = "stopped_loading";
                uiMessage = "Stopped page loading.";
            }
        });
    }

    /** Give keyboard focus to the off-screen Chromium view. */
    public static void requestInputFocus() {
        dispatchToBrowser(component -> {
            CefBrowser current = browser;
            if (current != null) {
                current.setFocus(true);
            }
            component.requestFocusInWindow();
        });
    }

    /** Remove keyboard focus without closing the browser. */
    public static void releaseInputFocus() {
        dispatchToBrowser(component -> {
            CefBrowser current = browser;
            if (current != null) {
                current.setFocus(false);
            }
        });
    }

    public static void sendMouseMove(int x, int y, boolean dragging, int modifiers) {
        dispatchToBrowser(component -> {
            int eventId = dragging ? MouseEvent.MOUSE_DRAGGED : MouseEvent.MOUSE_MOVED;
            component.dispatchEvent(new MouseEvent(
                    component, eventId, System.currentTimeMillis(),
                    toAwtModifiers(modifiers), x, y, 0, false
            ));
        });
    }

    public static void sendMouseLeave(int x, int y) {
        dispatchToBrowser(component -> component.dispatchEvent(new MouseEvent(
                component, MouseEvent.MOUSE_EXITED, System.currentTimeMillis(),
                0, x, y, 0, false
        )));
    }

    public static void sendMouseButton(int button, boolean pressed, int x, int y, int modifiers) {
        // Minecraft 26.3 reports SDL mouse buttons: LEFT=1, MIDDLE=2, RIGHT=3.
        int awtButton = switch (button) {
            case 1 -> MouseEvent.BUTTON1;
            case 2 -> MouseEvent.BUTTON2;
            case 3 -> MouseEvent.BUTTON3;
            default -> MouseEvent.NOBUTTON;
        };
        if (awtButton == MouseEvent.NOBUTTON) {
            return;
        }

        dispatchToBrowser(component -> component.dispatchEvent(new MouseEvent(
                component,
                pressed ? MouseEvent.MOUSE_PRESSED : MouseEvent.MOUSE_RELEASED,
                System.currentTimeMillis(),
                toAwtModifiers(modifiers),
                x, y, 1, false, awtButton
        )));
    }

    public static void sendMouseWheel(int x, int y, double verticalAmount, int modifiers) {
        if (verticalAmount == 0.0D) {
            return;
        }

        int rotation = verticalAmount > 0.0D ? -1 : 1;
        int scrollAmount = Math.max(1, (int) Math.ceil(Math.abs(verticalAmount)));
        dispatchToBrowser(component -> component.dispatchEvent(new MouseWheelEvent(
                component,
                MouseEvent.MOUSE_WHEEL,
                System.currentTimeMillis(),
                toAwtModifiers(modifiers),
                x, y, 0, false,
                MouseWheelEvent.WHEEL_UNIT_SCROLL,
                scrollAmount,
                rotation
        )));
    }

    public static void sendKeyPressed(int sdlScancode, int modifiers) {
        sendKey(sdlScancode, modifiers, KeyEvent.KEY_PRESSED);
    }

    public static void sendKeyReleased(int sdlScancode, int modifiers) {
        sendKey(sdlScancode, modifiers, KeyEvent.KEY_RELEASED);
    }

    private static void sendKey(int sdlScancode, int modifiers, int eventId) {
        int awtKeyCode = toAwtKeyCode(sdlScancode);
        if (awtKeyCode == KeyEvent.VK_UNDEFINED) {
            return;
        }

        dispatchToBrowser(component -> component.dispatchEvent(new KeyEvent(
                component,
                eventId,
                System.currentTimeMillis(),
                toAwtModifiers(modifiers),
                awtKeyCode,
                KeyEvent.CHAR_UNDEFINED
        )));
    }

    public static void sendCodepoint(int codepoint, int modifiers) {
        if (!Character.isValidCodePoint(codepoint) || Character.isISOControl(codepoint)) {
            return;
        }

        // AWT represents KEY_TYPED input as UTF-16 chars. Dispatch both halves
        // for supplementary Unicode characters so Chromium receives the pair.
        for (char character : Character.toChars(codepoint)) {
            dispatchToBrowser(component -> component.dispatchEvent(new KeyEvent(
                    component,
                    KeyEvent.KEY_TYPED,
                    System.currentTimeMillis(),
                    toAwtModifiers(modifiers),
                    KeyEvent.VK_UNDEFINED,
                    character
            )));
        }
    }

    private static void dispatchToBrowser(Consumer<Component> event) {
        EventQueue.invokeLater(() -> {
            CefBrowser current = browser;
            if (current == null) {
                return;
            }

            Component component = current.getUIComponent();
            if (component != null) {
                event.accept(component);
            }
        });
    }

    private static int toAwtModifiers(int modifiers) {
        int result = 0;
        // SDL3 modifier masks used by Minecraft 26.3.
        if ((modifiers & 0x0003) != 0) result |= InputEvent.SHIFT_DOWN_MASK;
        if ((modifiers & 0x00C0) != 0) result |= InputEvent.CTRL_DOWN_MASK;
        if ((modifiers & 0x0300) != 0) result |= InputEvent.ALT_DOWN_MASK;
        if ((modifiers & 0x0C00) != 0) result |= InputEvent.META_DOWN_MASK;
        return result;
    }

    private static int toAwtKeyCode(int scancode) {
        if (scancode >= 4 && scancode <= 29) {
            return KeyEvent.VK_A + scancode - 4;
        }
        if (scancode >= 30 && scancode <= 38) {
            return KeyEvent.VK_1 + scancode - 30;
        }
        if (scancode >= 58 && scancode <= 69) {
            return KeyEvent.VK_F1 + scancode - 58;
        }

        return switch (scancode) {
            case 39 -> KeyEvent.VK_0;
            case 40 -> KeyEvent.VK_ENTER;
            case 41 -> KeyEvent.VK_ESCAPE;
            case 42 -> KeyEvent.VK_BACK_SPACE;
            case 43 -> KeyEvent.VK_TAB;
            case 44 -> KeyEvent.VK_SPACE;
            case 45 -> KeyEvent.VK_MINUS;
            case 46 -> KeyEvent.VK_EQUALS;
            case 47 -> KeyEvent.VK_OPEN_BRACKET;
            case 48 -> KeyEvent.VK_CLOSE_BRACKET;
            case 49 -> KeyEvent.VK_BACK_SLASH;
            case 51 -> KeyEvent.VK_SEMICOLON;
            case 52 -> KeyEvent.VK_QUOTE;
            case 53 -> KeyEvent.VK_BACK_QUOTE;
            case 54 -> KeyEvent.VK_COMMA;
            case 55 -> KeyEvent.VK_PERIOD;
            case 56 -> KeyEvent.VK_SLASH;
            case 57 -> KeyEvent.VK_CAPS_LOCK;
            case 73 -> KeyEvent.VK_INSERT;
            case 74 -> KeyEvent.VK_HOME;
            case 75 -> KeyEvent.VK_PAGE_UP;
            case 76 -> KeyEvent.VK_DELETE;
            case 77 -> KeyEvent.VK_END;
            case 78 -> KeyEvent.VK_PAGE_DOWN;
            case 79 -> KeyEvent.VK_RIGHT;
            case 80 -> KeyEvent.VK_LEFT;
            case 81 -> KeyEvent.VK_DOWN;
            case 82 -> KeyEvent.VK_UP;
            case 224, 228 -> KeyEvent.VK_CONTROL;
            case 225, 229 -> KeyEvent.VK_SHIFT;
            case 226, 230 -> KeyEvent.VK_ALT;
            case 227, 231 -> KeyEvent.VK_META;
            default -> KeyEvent.VK_UNDEFINED;
        };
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
                currentUrl = "";
                uiMessage = "Browser closed.";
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
