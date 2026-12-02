package tw.bols.webdisplay.client;

import java.util.concurrent.CompletionException;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import tw.bols.webdisplay.WebDisplayMod;
import tw.bols.webdisplay.browser.BrowserEngine;
import tw.bols.webdisplay.browser.UrlPolicy;

public final class WebDisplayScreen extends Screen {
    private EditBox addressField;

    public WebDisplayScreen() {
        super(Component.translatable("gui.webdisplay.title"));
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int fieldWidth = Math.min(420, this.width - 24);
        int left = centerX - fieldWidth / 2;

        addressField = addRenderableWidget(new EditBox(
                this.font,
                left,
                this.height / 2 - 28,
                fieldWidth,
                20,
                Component.translatable("gui.webdisplay.address")
        ));
        addressField.setMaxLength(2048);
        String current = BrowserEngine.getCurrentUrl();
        addressField.setValue(current.isBlank() ? "https://example.com" : current);
        addressField.setResponder(value -> {
            // Keep the field's contents local until the user explicitly loads it.
        });

        int buttonY = this.height / 2 + 2;
        int buttonWidth = 64;
        int gap = 5;
        int rowWidth = buttonWidth * 5 + gap * 4;
        int startX = centerX - rowWidth / 2;

        addRenderableWidget(Button.builder(Component.literal("Back"), button -> BrowserEngine.goBack())
                .bounds(startX, buttonY, buttonWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Reload"), button -> BrowserEngine.reload())
                .bounds(startX + (buttonWidth + gap), buttonY, buttonWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Stop"), button -> BrowserEngine.stop())
                .bounds(startX + 2 * (buttonWidth + gap), buttonY, buttonWidth, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.webdisplay.load"), button -> loadAddress())
                .bounds(startX + 3 * (buttonWidth + gap), buttonY, buttonWidth, 20).build());
        addRenderableableCloseButton(startX + 4 * (buttonWidth + gap), buttonY, buttonWidth);

        setInitialFocus(addressField);
    }

    private void addRenderableableCloseButton(int x, int y, int width) {
        addRenderableWidget(Button.builder(Component.translatable("gui.webdisplay.close"), button -> onClose())
                .bounds(x, y, width, 20).build());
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

    @Override
    public void extractRenderState(
            GuiGraphicsExtractor graphics,
            int mouseX,
            int mouseY,
            float partialTick
    ) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        int panelWidth = Math.min(520, this.width - 16);
        int left = (this.width - panelWidth) / 2;
        int top = this.height / 2 - 82;

        graphics.fill(left, top, left + panelWidth, top + 144, 0xFF171F2D);
        graphics.fill(left, top, left + panelWidth, top + 2, 0xFF4CC9D8);
        graphics.centeredText(this.font, this.title, this.width / 2, top + 14, 0xFFFFFFFF);
        graphics.text(this.font, Component.translatable("gui.webdisplay.address"),
                left + 12, this.height / 2 - 42, 0xFFB8C6D9);
        graphics.centeredText(this.font,
                Component.translatable("gui.webdisplay.status", BrowserEngine.getState()),
                this.width / 2, this.height / 2 + 34, 0xFFFFD27A);
        graphics.centeredText(this.font, Component.literal(BrowserEngine.getUiMessage()),
                this.width / 2, this.height / 2 + 50, 0xFF9BA9BA);
        graphics.centeredText(this.font, Component.translatable("gui.webdisplay.v02_notice"),
                this.width / 2, this.height / 2 + 66, 0xFF9BA9BA);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
