package tw.bols.webdisplay.client;

import java.util.concurrent.CompletionException;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import tw.bols.webdisplay.WebDisplayMod;
import tw.bols.webdisplay.browser.BrowserEngine;
import tw.bols.webdisplay.browser.UrlPolicy;

public final class WebDisplayScreen extends Screen {
    private static final int VIEW_WIDTH = BrowserEngine.VIEW_WIDTH;
    private static final int VIEW_HEIGHT = BrowserEngine.VIEW_HEIGHT;

    private EditBox addressField;
    private boolean browserFocus;
    private boolean mousePressedInBrowser;

    public WebDisplayScreen() {
        super(Component.translatable("gui.webdisplay.title"));
    }

    @Override
    protected void init() {
        int[] buttonWidths = {42, 56, 42, 50, 50};
        int gap = 4;
        int controlsWidth = 0;
        for (int width : buttonWidths) {
            controlsWidth += width;
        }
        controlsWidth += gap * (buttonWidths.length - 1);

        int addressWidth = Math.max(72, this.width - controlsWidth - 34);
        int x = 12;
        int toolbarY = 14;

        addressField = addRenderableWidget(new EditBox(
                this.font,
                x,
                toolbarY,
                addressWidth,
                20,
                Component.translatable("gui.webdisplay.address")
        ));
        addressField.setMaxLength(2048);
        String current = BrowserEngine.getCurrentUrl();
        addressField.setValue(current.isBlank() ? "https://example.com" : current);
        addressField.setResponder(value -> {
            // Do not navigate until Load is pressed.
        });

        x += addressWidth + 5;
        addRenderableWidget(Button.builder(Component.literal("Back"), button -> BrowserEngine.goBack())
                .bounds(x, toolbarY, buttonWidths[0], 20).build());
        x += buttonWidths[0] + gap;
        addRenderableWidget(Button.builder(Component.literal("Reload"), button -> BrowserEngine.reload())
                .bounds(x, toolbarY, buttonWidths[1], 20).build());
        x += buttonWidths[1] + gap;
        addRenderableWidget(Button.builder(Component.literal("Stop"), button -> BrowserEngine.stop())
                .bounds(x, toolbarY, buttonWidths[2], 20).build());
        x += buttonWidths[2] + gap;
        addRenderableWidget(Button.builder(Component.translatable("gui.webdisplay.load"), button -> loadAddress())
                .bounds(x, toolbarY, buttonWidths[3], 20).build());
        x += buttonWidths[3] + gap;
        addRenderableWidget(Button.builder(Component.translatable("gui.webdisplay.close"), button -> onClose())
                .bounds(x, toolbarY, buttonWidths[4], 20).build());

        browserFocus = false;
        mousePressedInBrowser = false;
        setInitialFocus(addressField);
    }

    private void loadAddress() {
        String url = addressField.getValue().trim();
        if (!UrlPolicy.isAllowed(url)) {
            BrowserEngine.setUiMessage("Invalid URL (use http:// or https://)");
            return;
        }

        BrowserEngine.load(url).whenComplete((ignored, error) -> {
            if (error != null) {
                Throwable cause = error instanceof CompletionException && error.getCause() != null
                        ? error.getCause() : error;
                WebDisplayMod.LOGGER.error("Could not load browser address.", cause);
                BrowserEngine.setUiMessage("Browser error: " + cause.getClass().getSimpleName());
            }
        });
    }

    private double viewScale() {
        double availableWidth = Math.max(1, this.width - 24);
        double availableHeight = Math.max(1, this.height - 66);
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
        int availableHeight = Math.max(1, this.height - 66);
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

        if (WebDisplayTexture.isReady()) {
            graphics.blit(
                    RenderPipelines.GUI_TEXTURED,
                    WebDisplayTexture.TEXTURE_ID,
                    left, top,
                    0.0F, 0.0F,
                    viewWidth(), viewHeight(),
                    VIEW_WIDTH, VIEW_HEIGHT
            );
        } else {
            graphics.centeredText(
                    this.font,
                    Component.literal("Waiting for Chromium page frame..."),
                    this.width / 2,
                    top + viewHeight() / 2 - 4,
                    0xFFB8C6D9
            );
        }

        graphics.centeredText(
                this.font,
                Component.translatable("gui.webdisplay.status", BrowserEngine.getState()),
                this.width / 2,
                this.height - 28,
                0xFFFFD27A
        );
        graphics.centeredText(
                this.font,
                Component.literal(BrowserEngine.getUiMessage()),
                this.width / 2,
                this.height - 15,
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
            BrowserEngine.requestInputFocus();
            BrowserEngine.sendMouseButton(
                    event.button(), true,
                    browserX(mouseX), browserY(mouseY),
                    event.modifiers()
            );
            return true;
        }

        browserFocus = false;
        BrowserEngine.releaseInputFocus();
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (mousePressedInBrowser) {
            BrowserEngine.sendMouseButton(
                    event.button(), false,
                    browserX(event.x()), browserY(event.y()),
                    event.modifiers()
            );
            mousePressedInBrowser = false;
            return true;
        }

        return super.mouseReleased(event);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        if (isInsideBrowser(mouseX, mouseY)) {
            BrowserEngine.sendMouseMove(browserX(mouseX), browserY(mouseY), false, 0);
        }
        super.mouseMoved(mouseX, mouseY);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (mousePressedInBrowser) {
            BrowserEngine.sendMouseMove(
                    browserX(event.x()), browserY(event.y()), true,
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
                    browserX(mouseX), browserY(mouseY), verticalAmount, 0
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
            BrowserEngine.releaseInputFocus();
            return super.keyPressed(event);
        }

        if (addressField != null && addressField.isFocused()) {
            return super.keyPressed(event);
        }

        if (browserFocus) {
            BrowserEngine.sendKeyPressed(event.key(), event.modifiers());
            return true;
        }

        return super.keyPressed(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (browserFocus && (addressField == null || !addressField.isFocused())) {
            BrowserEngine.sendKeyReleased(event.key(), event.modifiers());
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
            BrowserEngine.sendCodepoint(event.codepoint(), 0);
            return true;
        }

        return super.charTyped(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
