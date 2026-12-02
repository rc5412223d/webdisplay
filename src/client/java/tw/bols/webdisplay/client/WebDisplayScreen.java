package tw.bols.webdisplay.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import tw.bols.webdisplay.WebDisplayUrlPolicy;
import tw.bols.webdisplay.browser.BrowserEngine;
import tw.bols.webdisplay.network.SetDisplayUrlPayload;

public final class WebDisplayScreen extends Screen {
    private static final int VIEW_WIDTH = BrowserEngine.VIEW_WIDTH;
    private static final int VIEW_HEIGHT = BrowserEngine.VIEW_HEIGHT;

    private final BlockPos displayPos;
    private final long displayKey;
    private EditBox addressField;
    private boolean browserFocus;
    private boolean mousePressedInBrowser;
    private String statusMessage = " ";
    private String configuredUrl;

    public WebDisplayScreen(BlockPos displayPos, String dimensionId, String initialUrl) {
        super(Component.translatable("gui.webdisplay.title"));
        this.displayPos = displayPos.immutable();
        this.displayKey = BrowserEngine.displayKey(dimensionId, displayPos.asLong());
        this.configuredUrl = initialUrl == null ? "" : initialUrl;
    }

    @Override
    protected void init() {
        int[] widths = {42, 56, 42, 48, 48};
        int gap = 4;
        int buttonsWidth = 0;
        for (int width : widths) buttonsWidth += width;
        buttonsWidth += gap * (widths.length - 1);

        int addressWidth = Math.max(90, this.width - buttonsWidth - 34);
        int x = 12;
        int toolbarY = 14;

        addressField = addRenderableWidget(new EditBox(
                this.font, x, toolbarY, addressWidth, 20,
                Component.translatable("gui.webdisplay.address")
        ));
        addressField.setMaxLength(2048);
        addressField.setValue(configuredUrl.isBlank() ? "https://example.com" : configuredUrl);
        x += addressWidth + 5;

        addRenderableWidget(Button.builder(Component.literal("Back"), button -> BrowserEngine.goBack(displayKey))
                .bounds(x, toolbarY, widths[0], 20).build());
        x += widths[0] + gap;
        addRenderableWidget(Button.builder(Component.literal("Reload"), button -> BrowserEngine.reload(displayKey))
                .bounds(x, toolbarY, widths[1], 20).build());
        x += widths[1] + gap;
        addRenderableWidget(Button.builder(Component.literal("Stop"), button -> BrowserEngine.stop(displayKey))
                .bounds(x, toolbarY, widths[2], 20).build());
        x += widths[2] + gap;
        addRenderableWidget(Button.builder(Component.translatable("gui.webdisplay.load"), button -> requestUrl(false))
                .bounds(x, toolbarY, widths[3], 20).build());
        x += widths[3] + gap;
        addRenderableWidget(Button.builder(Component.translatable("gui.webdisplay.clear"), button -> requestUrl(true))
                .bounds(x, toolbarY, widths[4], 20).build());

        browserFocus = false;
        mousePressedInBrowser = false;
        if (!configuredUrl.isBlank()) {
            BrowserEngine.open(displayKey, configuredUrl).whenComplete((ignored, error) -> {
                if (error != null) {
                    Minecraft.getInstance().execute(() ->
                            statusMessage = "Browser error: " + rootMessage(error)
                    );
                }
            });
        }
        setInitialFocus(addressField);
    }

    private void requestUrl(boolean clear) {
        String url = clear ? "" : addressField.getValue().trim();
        if (!url.isBlank() && !WebDisplayUrlPolicy.isAllowed(url)) {
            statusMessage = "Invalid URL. Only valid HTTP(S) addresses are accepted.";
            return;
        }

        statusMessage = "Waiting for server approval...";
        ClientPlayNetworking.send(new SetDisplayUrlPayload(displayPos, url));
    }

    public void onServerResult(BlockPos pos, boolean accepted, String message, String url) {
        if (!displayPos.equals(pos)) {
            return;
        }

        statusMessage = message;
        if (accepted) {
            configuredUrl = url;
            if (addressField != null && !addressField.isFocused()) {
                addressField.setValue(url);
            }
        }
    }

    private double viewScale() {
        double availableWidth = Math.max(1, this.width - 24);
        double availableHeight = Math.max(1, this.height - 88);
        return Math.min(availableWidth / VIEW_WIDTH, availableHeight / VIEW_HEIGHT);
    }

    private int viewWidth() {
        return Math.max(1, (int) Math.round(VIEW_WIDTH * viewScale()));
    }

    private int viewHeight() {
        return Math.max(1, (int) Math.round(VIEW_HEIGHT * viewScale()));
    }

    private int viewX() {
        return (this.width - viewWidth()) / 2;
    }

    private int viewY() {
        int top = 42;
        int availableHeight = Math.max(1, this.height - 88);
        return top + (availableHeight - viewHeight()) / 2;
    }

    private boolean isInsideBrowser(double mouseX, double mouseY) {
        return mouseX >= viewX() && mouseX < viewX() + viewWidth()
                && mouseY >= viewY() && mouseY < viewY() + viewHeight();
    }

    private int browserX(double mouseX) {
        double local = (mouseX - viewX()) * VIEW_WIDTH / viewWidth();
        return (int) Math.max(0, Math.min(VIEW_WIDTH - 1, local));
    }

    private int browserY(double mouseY) {
        double local = (mouseY - viewY()) * VIEW_HEIGHT / viewHeight();
        return (int) Math.max(0, Math.min(VIEW_HEIGHT - 1, local));
    }

    @Override
    public void tick() {
        super.tick();
        BrowserEngine.touch(displayKey);
    }

    @Override
    public void extractRenderState(
            GuiGraphicsExtractor graphics,
            int mouseX,
            int mouseY,
            float partialTick
    ) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        int left = viewX();
        int top = viewY();
        int right = left + viewWidth();
        int bottom = top + viewHeight();

        graphics.centeredText(this.font, this.title, this.width / 2, 2, 0xFFFFFFFF);
        graphics.fill(left - 2, top - 2, right + 2, bottom + 2, 0xFF4CC9D8);
        graphics.fill(left, top, right, bottom, 0xFF080D14);

        if (WebDisplayTexture.isReady(displayKey)) {
            graphics.blit(
                    RenderPipelines.GUI_TEXTURED,
                    WebDisplayTexture.textureId(displayKey),
                    left, top, 0.0F, 0.0F,
                    viewWidth(), viewHeight(), VIEW_WIDTH, VIEW_HEIGHT
            );
        } else {
            graphics.centeredText(
                    this.font,
                    Component.translatable("gui.webdisplay.browser_wait"),
                    this.width / 2,
                    top + viewHeight() / 2 - 4,
                    0xFFB8C6D9
            );
        }

        graphics.centeredText(
                this.font,
                Component.translatable("gui.webdisplay.status", BrowserEngine.getState(displayKey)),
                this.width / 2,
                this.height - 35,
                0xFFFFD27A
        );
        String detail = statusMessage.isBlank() ? BrowserEngine.getUiMessage(displayKey) : statusMessage;
        graphics.centeredText(
                this.font,
                Component.literal(detail),
                this.width / 2,
                this.height - 20,
                0xFF9BA9BA
        );
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();

        if (isInsideBrowser(mouseX, mouseY)) {
            browserFocus = true;
            mousePressedInBrowser = true;
            if (addressField != null) {
                addressField.setFocused(false);
            }
            BrowserEngine.requestInputFocus(displayKey);
            BrowserEngine.sendMouseButton(
                    displayKey, event.button(), true,
                    browserX(mouseX), browserY(mouseY), event.modifiers()
            );
            return true;
        }

        browserFocus = false;
        BrowserEngine.releaseInputFocus(displayKey);
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (mousePressedInBrowser) {
            BrowserEngine.sendMouseButton(
                    displayKey, event.button(), false,
                    browserX(event.x()), browserY(event.y()), event.modifiers()
            );
            mousePressedInBrowser = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        if (isInsideBrowser(mouseX, mouseY)) {
            BrowserEngine.sendMouseMove(
                    displayKey, browserX(mouseX), browserY(mouseY), false, 0
            );
        }
        super.mouseMoved(mouseX, mouseY);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (mousePressedInBrowser) {
            BrowserEngine.sendMouseMove(
                    displayKey, browserX(event.x()), browserY(event.y()), true,
                    event.modifiers()
            );
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(
            double mouseX,
            double mouseY,
            double horizontalAmount,
            double verticalAmount
    ) {
        if (isInsideBrowser(mouseX, mouseY)) {
            BrowserEngine.sendMouseWheel(
                    displayKey, browserX(mouseX), browserY(mouseY), verticalAmount, 0
            );
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isEscape()) {
            browserFocus = false;
            mousePressedInBrowser = false;
            BrowserEngine.releaseInputFocus(displayKey);
            return super.keyPressed(event);
        }

        if (event.isConfirmation() && addressField != null && addressField.isFocused()) {
            requestUrl(false);
            return true;
        }

        if (addressField != null && addressField.isFocused()) {
            return super.keyPressed(event);
        }
        if (browserFocus) {
            BrowserEngine.sendKeyPressed(displayKey, event.key(), event.modifiers());
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (browserFocus && (addressField == null || !addressField.isFocused())) {
            BrowserEngine.sendKeyReleased(displayKey, event.key(), event.modifiers());
            return true;
        }
        return super.keyReleased(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (addressField != null && addressField.isFocused()) {
            return super.charTyped(event);
        }
        if (browserFocus) {
            BrowserEngine.sendCodepoint(displayKey, event.codepoint(), 0);
            return true;
        }
        return super.charTyped(event);
    }

    @Override
    public void onClose() {
        browserFocus = false;
        mousePressedInBrowser = false;
        BrowserEngine.releaseInputFocus(displayKey);
        WebDisplayClient.clearActiveScreen(this);
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static String rootMessage(Throwable error) {
        Throwable cause = error;
        while (cause.getCause() != null) cause = cause.getCause();
        return cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
    }
}
