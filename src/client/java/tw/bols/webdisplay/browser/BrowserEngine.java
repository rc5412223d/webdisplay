package tw.bols.webdisplay.browser;

import java.awt.Component;
import java.awt.EventQueue;
import java.awt.event.InputMethodEvent;
import java.awt.font.TextHitInfo;
import java.text.AttributedCharacterIterator;
import java.text.AttributedString;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Locale;
import java.util.UUID;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import net.fabricmc.loader.api.FabricLoader;
import me.friwi.jcefmaven.CefAppBuilder;
import me.friwi.jcefmaven.MavenCefAppHandlerAdapter;
import org.cef.CefApp;
import org.cef.CefClient;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefPaintEvent;
import org.cef.handler.CefContextMenuHandlerAdapter;
import org.cef.handler.CefLifeSpanHandlerAdapter;
import org.cef.handler.CefRequestHandlerAdapter;
import tw.bols.webdisplay.WebDisplayMod;
import tw.bols.webdisplay.WebDisplayUrlPolicy;

/**
 * Shared CEF runtime with one isolated browser per displayed block.
 * Browsers are created and disposed on a single lifecycle executor.
 */
public final class BrowserEngine {
    public static final int VIEW_WIDTH = 1280;
    public static final int VIEW_HEIGHT = 720;
    public static final int MAX_BROWSER_SESSIONS = 4;
    private static final long SESSION_IDLE_NANOS = 30_000_000_000L;

    private static final ExecutorService CEF_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "WebDisplay-CEF");
        thread.setDaemon(true);
        return thread;
    });

    private static final Map<Long, BrowserSession> SESSIONS = new ConcurrentHashMap<>();
    private static volatile CefApp cefApp;
    private static volatile CefClient cefClient;
    private static volatile CompletableFuture<Void> runtimeStartup;

    private BrowserEngine() {
    }

    public static long displayKey(String dimensionId, long blockPos) {
        UUID id = UUID.nameUUIDFromBytes(
                (dimensionId + ":" + blockPos).getBytes(StandardCharsets.UTF_8)
        );
        return id.getMostSignificantBits() ^ Long.rotateLeft(id.getLeastSignificantBits(), 17);
    }

    public static CompletableFuture<Void> open(long displayKey, String url) {
        if (!WebDisplayUrlPolicy.isAllowed(url)) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException("Only absolute HTTP(S) URLs are allowed.")
            );
        }

        BrowserSession target;
        synchronized (BrowserEngine.class) {
            target = SESSIONS.get(displayKey);

            // Do not retry a failed startup on every render frame. Keep the
            // failed session until the URL changes or the player explicitly retries.
            if (target != null && "failed".equals(target.state)) {
                if (url.equals(target.requestedUrl)) {
                    target.lastSeenNanos = System.nanoTime();
                    return target.startup;
                }

                SESSIONS.remove(displayKey, target);
                BrowserSession failed = target;
                CEF_EXECUTOR.execute(() -> disposeBrowser(failed));
                target = null;
            }

            if (target == null) {
                if (SESSIONS.size() >= MAX_BROWSER_SESSIONS) {
                    long now = System.nanoTime();
                    BrowserSession oldest = SESSIONS.values().stream()
                            .filter(candidate -> candidate.lastSeenNanos < now - 2_000_000_000L)
                            .min((a, b) -> Long.compare(a.lastSeenNanos, b.lastSeenNanos))
                            .orElse(null);
                    if (oldest == null) {
                        return CompletableFuture.failedFuture(
                                new IllegalStateException("Browser limit reached (max " + MAX_BROWSER_SESSIONS + ").")
                        );
                    }
                    SESSIONS.remove(oldest.displayKey, oldest);
                    CEF_EXECUTOR.execute(() -> disposeBrowser(oldest));
                }

                target = new BrowserSession(displayKey);
                SESSIONS.put(displayKey, target);
            }
        }

        target.lastSeenNanos = System.nanoTime();

        if (target.browser != null) {
            // Compare against the block's configured URL, not the current page URL.
            // Otherwise every render frame would undo links clicked inside Chromium.
            if (!url.equals(target.requestedUrl) && !url.equals(target.queuedUrl)) {
                target.requestedUrl = url;
                target.queuedUrl = url;
                BrowserSession active = target;
                CEF_EXECUTOR.execute(() -> navigate(active, url));
            }
            return target.startup;
        }

        target.requestedUrl = url;
        if (target.initializationScheduled.compareAndSet(false, true)) {
            target.state = "starting";
            target.uiMessage = "Starting Chromium...";
            BrowserSession active = target;
            target.startup = ensureRuntime()
                    .thenRunAsync(() -> createBrowser(active), CEF_EXECUTOR)
                    .whenComplete((ignored, error) -> {
                        if (error != null) {
                            active.state = "failed";
                            active.uiMessage = "Chromium startup failed: " + rootMessage(error);
                            active.initializationScheduled.set(false);
                            WebDisplayMod.LOGGER.error(
                                    "Could not start browser for display {}.", displayKey, error
                            );
                        }
                    });
        }

        return target.startup;
    }

    /**
     * Retries a failed browser only after an explicit user interaction.
     * This prevents a broken JCEF installation from being initialized every frame.
     */
    public static void retryFailed(long displayKey, String url) {
        if (!WebDisplayUrlPolicy.isAllowed(url)) {
            return;
        }

        BrowserSession failed;
        synchronized (BrowserEngine.class) {
            failed = SESSIONS.get(displayKey);
            if (failed == null || !"failed".equals(failed.state)) {
                return;
            }
            SESSIONS.remove(displayKey, failed);
            CEF_EXECUTOR.execute(() -> disposeBrowser(failed));
        }

        open(displayKey, url);
    }

    private static synchronized CompletableFuture<Void> ensureRuntime() {
        if (cefApp != null && cefClient != null) {
            return CompletableFuture.completedFuture(null);
        }
        if (runtimeStartup != null) {
            return runtimeStartup;
        }

        runtimeStartup = CompletableFuture.runAsync(() -> {
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
            if (!os.startsWith("windows") || !(arch.equals("amd64") || arch.equals("x86_64"))) {
                throw new IllegalStateException("The embedded browser currently supports Windows 10/11 x64 only.");
            }

            try {
                CefAppBuilder builder = new CefAppBuilder();
                File installDir = FabricLoader.getInstance().getGameDir().resolve("webdisplay").resolve("jcef").toFile();
                builder.setInstallDir(installDir);
                builder.getCefSettings().windowless_rendering_enabled = true;
                builder.addJcefArgs("--disable-gpu", "--disable-gpu-compositing");
                builder.setAppHandler(new MavenCefAppHandlerAdapter() {
                    @Override
                    public void stateHasChanged(CefApp.CefAppState newState) {
                        if (newState == CefApp.CefAppState.TERMINATED) {
                            WebDisplayMod.LOGGER.info("Chromium runtime terminated.");
                        }
                    }
                });

                cefApp = builder.build();
                cefClient = cefApp.createClient();
                cefClient.addRequestHandler(new CefRequestHandlerAdapter() {
                    @Override
                    public boolean onBeforeBrowse(
                            CefBrowser browser,
                            org.cef.browser.CefFrame frame,
                            org.cef.network.CefRequest request,
                            boolean userGesture,
                            boolean isRedirect
                    ) {
                        if (frame != null && frame.isMain()
                                && !WebDisplayUrlPolicy.isAllowed(request.getURL())) {
                            WebDisplayMod.LOGGER.warn(
                                    "Blocked non-HTTP(S) top-level navigation: {}", request.getURL()
                            );
                            return true;
                        }
                        return false;
                    }
                });
                cefClient.addLifeSpanHandler(new CefLifeSpanHandlerAdapter() {
                    @Override
                    public boolean onBeforePopup(
                            CefBrowser browser,
                            org.cef.browser.CefFrame frame,
                            String targetUrl,
                            String targetFrameName
                    ) {
                        WebDisplayMod.LOGGER.info("Blocked popup navigation from WebDisplay: {}", targetUrl);
                        return true;
                    }
                });
                cefClient.addContextMenuHandler(new CefContextMenuHandlerAdapter() {
                    @Override
                    public void onBeforeContextMenu(
                            CefBrowser browser,
                            org.cef.browser.CefFrame frame,
                            org.cef.callback.CefContextMenuParams params,
                            org.cef.callback.CefMenuModel model
                    ) {
                        model.clear();
                    }
                });
                WebDisplayMod.LOGGER.info("WebDisplay Chromium runtime initialized.");
            } catch (Throwable error) {
                // A partially initialized CEF runtime must not be leaked when
                // createClient() or native initialization fails.
                if (cefClient != null) {
                    try {
                        cefClient.dispose();
                    } catch (Throwable cleanupError) {
                        error.addSuppressed(cleanupError);
                    } finally {
                        cefClient = null;
                    }
                }
                if (cefApp != null) {
                    try {
                        cefApp.dispose();
                    } catch (Throwable cleanupError) {
                        error.addSuppressed(cleanupError);
                    } finally {
                        cefApp = null;
                    }
                }
                throw new IllegalStateException("Could not initialize JCEF. Check the native runtime download and Windows security settings.", error);
            }
        }, CEF_EXECUTOR).whenComplete((ignored, error) -> {
            if (error != null) {
                synchronized (BrowserEngine.class) {
                    runtimeStartup = null;
                }
            }
        });

        return runtimeStartup;
    }

    private static void createBrowser(BrowserSession session) {
        if (SESSIONS.get(session.displayKey) != session) {
            return;
        }

        CefBrowser browser = null;
        try {
            CefClient client = cefClient;
            if (client == null) {
                throw new IllegalStateException("CEF client is not available.");
            }

            String url = session.requestedUrl;
            browser = client.createBrowser(url, true, false);
            if (browser == null || browser.getRenderHandler() == null) {
                throw new IllegalStateException("JCEF did not create an off-screen render handler.");
            }

            browser.getRenderHandler().setOnPaintListener(event -> captureFrame(session, event));
            browser.getUIComponent().setSize(VIEW_WIDTH, VIEW_HEIGHT);
            browser.setWindowlessFrameRate(20);

            session.browser = browser;
            session.currentUrl = url;
            session.state = "loading";
            session.uiMessage = "Loading " + url;
            session.initializationScheduled.set(false);
            WebDisplayMod.LOGGER.info("Started Chromium browser for display key {}.", session.displayKey);

            if (!url.equals(session.requestedUrl)) {
                navigate(session, session.requestedUrl);
            }
        } catch (Throwable error) {
            if (browser != null) {
                try {
                    if (browser.getRenderHandler() != null) {
                        browser.getRenderHandler().setOnPaintListener(null);
                    }
                    browser.close(true);
                } catch (Throwable cleanupError) {
                    error.addSuppressed(cleanupError);
                }
            }
            session.browser = null;
            session.state = "failed";
            session.uiMessage = "Browser error: " + rootMessage(error);
            session.initializationScheduled.set(false);
            WebDisplayMod.LOGGER.error("Could not create Chromium browser for display {}.", session.displayKey, error);
        }
    }

    private static void navigate(BrowserSession session, String url) {
        CefBrowser browser = session.browser;
        if (browser == null || SESSIONS.get(session.displayKey) != session) {
            session.requestedUrl = url;
            session.queuedUrl = "";
            return;
        }
        if (!WebDisplayUrlPolicy.isAllowed(url)) {
            session.queuedUrl = "";
            session.uiMessage = "Blocked non-HTTP(S) URL.";
            return;
        }
        if (!url.equals(session.currentUrl)) {
            browser.loadURL(url);
            session.currentUrl = url;
            session.state = "loading";
            session.uiMessage = "Loading " + url;
        }
        session.queuedUrl = "";
    }

    private static void captureFrame(BrowserSession session, CefPaintEvent event) {
        if (event == null || event.getPopup() || SESSIONS.get(session.displayKey) != session) {
            return;
        }

        ByteBuffer rendered = event.getRenderedFrame();
        if (rendered == null) {
            return;
        }

        int width = event.getWidth();
        int height = event.getHeight();
        if (width != VIEW_WIDTH || height != VIEW_HEIGHT || rendered.remaining() < width * height * 4) {
            return;
        }

        long now = System.nanoTime();
        long previousCapture = session.lastCapturedFrameNanos.get();
        if (now - previousCapture < 100_000_000L
                || !session.lastCapturedFrameNanos.compareAndSet(previousCapture, now)) {
            return;
        }

        ByteBuffer pixels = rendered.duplicate();
        pixels.rewind();
        byte[] bgra = new byte[width * height * 4];
        pixels.get(bgra);
        session.frame.set(new Frame(width, height, bgra, now));
        session.state = "rendering";
        session.uiMessage = "Page frame received.";
    }

    public static void touch(long displayKey) {
        BrowserSession session = SESSIONS.get(displayKey);
        if (session != null) {
            session.lastSeenNanos = System.nanoTime();
        }
    }

    public static void pruneIdleSessions() {
        long cutoff = System.nanoTime() - SESSION_IDLE_NANOS;
        for (BrowserSession session : SESSIONS.values()) {
            if (session.lastSeenNanos < cutoff) {
                close(session.displayKey);
            }
        }
    }

    public static Set<Long> activeSessionKeys() {
        return Set.copyOf(SESSIONS.keySet());
    }

    public static Frame getLatestFrame(long displayKey) {
        BrowserSession session = SESSIONS.get(displayKey);
        return session == null ? null : session.frame.get();
    }

    public static String getCurrentUrl(long displayKey) {
        BrowserSession session = SESSIONS.get(displayKey);
        return session == null ? "" : session.currentUrl;
    }

    public static String getState(long displayKey) {
        BrowserSession session = SESSIONS.get(displayKey);
        return session == null ? "not_started" : session.state;
    }

    public static String getUiMessage(long displayKey) {
        BrowserSession session = SESSIONS.get(displayKey);
        return session == null ? "Open this display to start Chromium." : session.uiMessage;
    }

    public static void setUiMessage(long displayKey, String message) {
        BrowserSession session = SESSIONS.get(displayKey);
        if (session != null) {
            session.uiMessage = message == null ? "" : message;
        }
    }

    public static void goBack(long displayKey) {
        runOnCef(displayKey, session -> {
            if (session.browser.canGoBack()) {
                session.browser.goBack();
                session.state = "loading";
                session.uiMessage = "Navigating back...";
            } else {
                session.uiMessage = "No previous page in browser history.";
            }
        });
    }

    public static void reload(long displayKey) {
        runOnCef(displayKey, session -> {
            session.browser.reload();
            session.state = "loading";
            session.uiMessage = "Reloading page...";
        });
    }

    public static void stop(long displayKey) {
        runOnCef(displayKey, session -> {
            session.browser.stopLoad();
            session.state = "stopped_loading";
            session.uiMessage = "Stopped page loading.";
        });
    }

    /**
     * Adjusts the focused browser zoom level without reading CEF UI-thread state.
     * The last value is tracked per browser session and clamped to a safe range.
     */
    public static void adjustZoom(long displayKey, double delta) {
        if (!Double.isFinite(delta) || delta == 0.0D) {
            return;
        }
        runOnCef(displayKey, session -> {
            double next = Math.max(-3.0D, Math.min(4.0D, session.zoomLevel + delta));
            if (next != session.zoomLevel) {
                session.zoomLevel = next;
                session.browser.setZoomLevel(next);
                session.uiMessage = "Browser zoom: " + Math.round(Math.pow(1.2D, next) * 100.0D) + "%";
            }
        });
    }

    public static void requestInputFocus(long displayKey) {
        dispatchToBrowser(displayKey, component -> {
            BrowserSession session = SESSIONS.get(displayKey);
            if (session != null && session.browser != null) {
                session.browser.setFocus(true);
            }
            component.requestFocusInWindow();
        });
    }

    public static void releaseInputFocus(long displayKey) {
        dispatchToBrowser(displayKey, component -> {
            BrowserSession session = SESSIONS.get(displayKey);
            if (session != null && session.browser != null) {
                session.browser.setFocus(false);
            }
        });
    }

    public static void sendMouseMove(long key, int x, int y, boolean dragging, int modifiers) {
        int modifierFlags = toAwtModifiers(modifiers);
        if (dragging) {
            modifierFlags |= InputEvent.BUTTON1_DOWN_MASK;
        }
        final int awtModifiers = modifierFlags;
        dispatchToBrowser(key, component -> component.dispatchEvent(new MouseEvent(
                component, dragging ? MouseEvent.MOUSE_DRAGGED : MouseEvent.MOUSE_MOVED,
                System.currentTimeMillis(), awtModifiers, x, y, 0, false
        )));
    }

    public static void sendMouseButton(long key, int button, boolean pressed, int x, int y, int modifiers) {
        // Minecraft 26.3 uses SDL mouse button values: left=1, middle=2, right=3.
        int awtButton = switch (button) {
            case 1 -> MouseEvent.BUTTON1;
            case 2 -> MouseEvent.BUTTON2;
            case 3 -> MouseEvent.BUTTON3;
            default -> MouseEvent.NOBUTTON;
        };
        if (awtButton == MouseEvent.NOBUTTON) {
            return;
        }

        int modifierFlags = toAwtModifiers(modifiers);
        if (pressed) {
            modifierFlags |= switch (awtButton) {
                case MouseEvent.BUTTON1 -> InputEvent.BUTTON1_DOWN_MASK;
                case MouseEvent.BUTTON2 -> InputEvent.BUTTON2_DOWN_MASK;
                case MouseEvent.BUTTON3 -> InputEvent.BUTTON3_DOWN_MASK;
                default -> 0;
            };
        }
        final int awtModifiers = modifierFlags;
        dispatchToBrowser(key, component -> component.dispatchEvent(new MouseEvent(
                component,
                pressed ? MouseEvent.MOUSE_PRESSED : MouseEvent.MOUSE_RELEASED,
                System.currentTimeMillis(),
                awtModifiers,
                x, y, 1, false, awtButton
        )));
    }

    public static void sendMouseWheel(long key, int x, int y, double verticalAmount, int modifiers) {
        if (verticalAmount == 0.0D) {
            return;
        }

        int rotation = verticalAmount > 0.0D ? -1 : 1;
        int amount = Math.max(1, (int) Math.ceil(Math.abs(verticalAmount)));
        dispatchToBrowser(key, component -> component.dispatchEvent(new MouseWheelEvent(
                component, MouseEvent.MOUSE_WHEEL, System.currentTimeMillis(),
                toAwtModifiers(modifiers), x, y, 0, false,
                MouseWheelEvent.WHEEL_UNIT_SCROLL, amount, rotation
        )));
    }

    public static void sendKeyPressed(long key, int scanCode, int modifiers) {
        sendKey(key, scanCode, modifiers, KeyEvent.KEY_PRESSED);
    }

    public static void sendKeyReleased(long key, int scanCode, int modifiers) {
        sendKey(key, scanCode, modifiers, KeyEvent.KEY_RELEASED);
    }

    private static void sendKey(long key, int scanCode, int modifiers, int eventId) {
        int awtKeyCode = toAwtKeyCode(scanCode);
        if (awtKeyCode == KeyEvent.VK_UNDEFINED) {
            return;
        }

        dispatchToBrowser(key, component -> component.dispatchEvent(new KeyEvent(
                component, eventId, System.currentTimeMillis(),
                toAwtModifiers(modifiers), awtKeyCode, KeyEvent.CHAR_UNDEFINED
        )));
    }

    public static void sendCodepoint(long key, int codepoint, int modifiers) {
        if (!Character.isValidCodePoint(codepoint) || Character.isISOControl(codepoint)) {
            return;
        }

        for (char character : Character.toChars(codepoint)) {
            dispatchToBrowser(key, component -> component.dispatchEvent(new KeyEvent(
                    component, KeyEvent.KEY_TYPED, System.currentTimeMillis(),
                    toAwtModifiers(modifiers), KeyEvent.VK_UNDEFINED, character
            )));
        }
    }

    /**
     * Forwards SDL composition updates to the off-screen browser component.
     * Committed Unicode text is delivered separately through CharacterEvent.
     */
    public static void sendPreedit(long key, String text, int caretPosition) {
        String composingText = text == null ? "" : text;
        dispatchToBrowser(key, component -> {
            AttributedCharacterIterator iterator = new AttributedString(composingText).getIterator();
            int caretIndex = Math.max(0, Math.min(caretPosition, composingText.length()));
            TextHitInfo caret = TextHitInfo.leading(caretIndex);
            component.dispatchEvent(new InputMethodEvent(
                    component,
                    InputMethodEvent.INPUT_METHOD_TEXT_CHANGED,
                    iterator,
                    0,
                    caret,
                    null
            ));
        });
    }

    private static void dispatchToBrowser(long key, Consumer<Component> event) {
        EventQueue.invokeLater(() -> {
            BrowserSession session = SESSIONS.get(key);
            if (session == null || session.browser == null) {
                return;
            }
            Component component = session.browser.getUIComponent();
            if (component != null) {
                event.accept(component);
            }
        });
    }

    private static void runOnCef(long key, Consumer<BrowserSession> action) {
        CEF_EXECUTOR.execute(() -> {
            BrowserSession session = SESSIONS.get(key);
            if (session != null && session.browser != null) {
                action.accept(session);
            }
        });
    }

    private static int toAwtModifiers(int modifiers) {
        int result = 0;
        if ((modifiers & 0x0003) != 0) result |= InputEvent.SHIFT_DOWN_MASK;
        if ((modifiers & 0x00C0) != 0) result |= InputEvent.CTRL_DOWN_MASK;
        if ((modifiers & 0x0300) != 0) result |= InputEvent.ALT_DOWN_MASK;
        if ((modifiers & 0x0C00) != 0) result |= InputEvent.META_DOWN_MASK;
        return result;
    }

    private static int toAwtKeyCode(int scanCode) {
        if (scanCode >= 4 && scanCode <= 29) return KeyEvent.VK_A + scanCode - 4;
        if (scanCode >= 30 && scanCode <= 38) return KeyEvent.VK_1 + scanCode - 30;
        if (scanCode >= 58 && scanCode <= 69) return KeyEvent.VK_F1 + scanCode - 58;

        return switch (scanCode) {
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

    public static synchronized void closeAll() {
        var closingSessions = java.util.List.copyOf(SESSIONS.values());
        SESSIONS.clear();
        CEF_EXECUTOR.execute(() -> {
            for (BrowserSession session : closingSessions) {
                disposeBrowser(session);
            }
        });
    }

    public static synchronized void close(long displayKey) {
        BrowserSession removed = SESSIONS.remove(displayKey);
        if (removed == null) {
            return;
        }
        CEF_EXECUTOR.execute(() -> disposeBrowser(removed));
    }

    private static void disposeBrowser(BrowserSession session) {
        try {
            if (session.browser != null) {
                if (session.browser.getRenderHandler() != null) {
                    session.browser.getRenderHandler().setOnPaintListener(null);
                }
                session.browser.close(true);
                session.browser = null;
            }
        } catch (Throwable error) {
            WebDisplayMod.LOGGER.warn("Could not dispose Chromium browser for display {}.", session.displayKey, error);
        }
        session.frame.set(null);
    }

    public static synchronized void shutdown() {
        var closingSessions = java.util.List.copyOf(SESSIONS.values());
        SESSIONS.clear();

        // All native CEF browser and app disposal is serialized on the CEF executor.
        CEF_EXECUTOR.execute(() -> {
            for (BrowserSession session : closingSessions) {
                disposeBrowser(session);
            }
            try {
                if (cefClient != null) {
                    cefClient.dispose();
                    cefClient = null;
                }
                if (cefApp != null) {
                    cefApp.dispose();
                    cefApp = null;
                }
                synchronized (BrowserEngine.class) {
                    runtimeStartup = null;
                }
                WebDisplayMod.LOGGER.info("WebDisplay Chromium runtime shut down.");
            } catch (Throwable error) {
                WebDisplayMod.LOGGER.warn("Error while shutting down Chromium.", error);
            }
        });
    }

    private static String rootMessage(Throwable error) {
        Throwable cause = error;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        String message = cause.getMessage();
        return message == null || message.isBlank() ? cause.getClass().getSimpleName() : message;
    }

    private static final class BrowserSession {
        private final long displayKey;
        private final AtomicBoolean initializationScheduled = new AtomicBoolean();
        private final AtomicReference<Frame> frame = new AtomicReference<>();
        private final AtomicLong lastCapturedFrameNanos = new AtomicLong();
        private volatile CefBrowser browser;
        private volatile CompletableFuture<Void> startup = CompletableFuture.completedFuture(null);
        private volatile String requestedUrl = "";
        private volatile String queuedUrl = "";
        private volatile String currentUrl = "";
        private volatile String state = "not_started";
        private volatile String uiMessage = "Waiting for browser startup.";
        private volatile double zoomLevel;
        private volatile long lastSeenNanos = System.nanoTime();

        private BrowserSession(long displayKey) {
            this.displayKey = displayKey;
        }
    }

    public record Frame(int width, int height, byte[] bgra, long capturedAtNanos) {
        // The captured byte array is newly allocated and then treated as immutable.
        // Returning it directly avoids copying 3.5 MB for every texture upload.

    }
}
