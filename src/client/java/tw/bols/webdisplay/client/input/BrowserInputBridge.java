package tw.bols.webdisplay.client.input;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.PreeditEvent;
import tw.bols.webdisplay.browser.BrowserEngine;

/**
 * Routes Minecraft 26.3 SDL input to the in-world browser currently focused
 * by clicking its rendered block surface. No browser GUI is opened.
 */
public final class BrowserInputBridge {
    private static final long NO_DISPLAY = Long.MIN_VALUE;
    private static final Object TEXT_INPUT_OWNER = new Object();

    private static volatile long focusedDisplayKey = NO_DISPLAY;
    private static volatile int pointerX;
    private static volatile int pointerY;

    private BrowserInputBridge() {
    }

    public static void focus(long displayKey, int x, int y) {
        long previous = focusedDisplayKey;
        if (previous != NO_DISPLAY && previous != displayKey) {
            BrowserEngine.releaseInputFocus(previous);
        }

        focusedDisplayKey = displayKey;
        updatePointer(displayKey, x, y);
        BrowserEngine.requestInputFocus(displayKey);

        // SDL3 only sends committed characters / IME composition while a text
        // input owner is active. Use a private owner so we can stop it safely.
        Minecraft.getInstance().textInputManager().startTextInput(TEXT_INPUT_OWNER);
    }

    public static void updatePointer(long displayKey, int x, int y) {
        if (focusedDisplayKey == displayKey) {
            pointerX = x;
            pointerY = y;
        }
    }

    public static boolean hasFocus() {
        return focusedDisplayKey != NO_DISPLAY;
    }

    public static void clearFocus() {
        long previous = focusedDisplayKey;
        focusedDisplayKey = NO_DISPLAY;

        if (previous != NO_DISPLAY) {
            BrowserEngine.releaseInputFocus(previous);
        }

        Minecraft.getInstance().textInputManager().stopTextInput(TEXT_INPUT_OWNER);
    }

    public static boolean handleKeyPress(int action, KeyEvent event) {
        if (!isActive() || event == null) {
            return false;
        }

        // Escape exits browser-input focus and remains available to Minecraft.
        if (action == 1 && event.key() == InputConstants.KEY_ESCAPE) {
            clearFocus();
            return false;
        }

        long key = focusedDisplayKey;
        if (action == 1 || action == 2) {
            BrowserEngine.sendKeyPressed(key, event.key(), event.modifiers());
            return true;
        }
        if (action == 0) {
            BrowserEngine.sendKeyReleased(key, event.key(), event.modifiers());
            return true;
        }
        return false;
    }

    public static boolean handleCharacter(CharacterEvent event) {
        if (!isActive() || event == null) {
            return false;
        }

        BrowserEngine.sendCodepoint(focusedDisplayKey, event.codepoint(), currentModifiers());
        return true;
    }

    public static boolean handlePreedit(PreeditEvent event) {
        if (!isActive()) {
            return false;
        }

        String text = event == null ? "" : event.fullText();
        int caret = event == null ? 0 : event.caretPosition();
        BrowserEngine.sendPreedit(focusedDisplayKey, text, caret);
        return true;
    }

    public static boolean handleScroll(double horizontalAmount, double verticalAmount) {
        if (!isActive() || verticalAmount == 0.0D) {
            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.hasControlDown()) {
            // Ctrl + wheel follows the browser convention: up zooms in, down zooms out.
            BrowserEngine.adjustZoom(focusedDisplayKey, verticalAmount > 0.0D ? 0.25D : -0.25D);
            return true;
        }

        // Shift + wheel is a deliberate, faster vertical page scroll. Do not pass
        // Shift through to AWT because some browser backends interpret it as horizontal scroll.
        double amount = minecraft.hasShiftDown() ? verticalAmount * 4.0D : verticalAmount;
        BrowserEngine.sendMouseWheel(
                focusedDisplayKey,
                pointerX,
                pointerY,
                amount,
                0
        );
        return true;
    }

    private static boolean isActive() {
        if (focusedDisplayKey == NO_DISPLAY) {
            return false;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null || minecraft.gui.screen() != null) {
            clearFocus();
            return false;
        }

        BrowserEngine.touch(focusedDisplayKey);
        return true;
    }

    private static int currentModifiers() {
        Minecraft minecraft = Minecraft.getInstance();
        int modifiers = 0;
        if (minecraft.hasShiftDown()) modifiers |= 0x0003;
        if (minecraft.hasControlDown()) modifiers |= 0x00C0;
        if (minecraft.hasAltDown()) modifiers |= 0x0300;
        return modifiers;
    }
}
