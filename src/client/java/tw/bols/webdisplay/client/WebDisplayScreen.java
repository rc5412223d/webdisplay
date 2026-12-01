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
    private Component status = Component.translatable("gui.webdisplay.waiting");

    public WebDisplayScreen() {
        super(Component.translatable("gui.webdisplay.title"));
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int fieldWidth = Math.min(420, this.width - 32);

        addressField = addRenderableWidget(new EditBox(
                this.font,
                centerX - fieldWidth / 2,
                this.height / 2 - 18,
                fieldWidth,
                20,
                Component.translatable("gui.webdisplay.address")
        ));
        addressField.setMaxLength(2048);
        addressField.setValue("https://example.com");

        addRenderableWidget(Button.builder(
                Component.translatable("gui.webdisplay.load"),
                button -> loadAddress()
        ).bounds(centerX - 104, this.height / 2 + 12, 100, 20).build());

        addRenderableWidget(Button.builder(
                Component.translatable("gui.webdisplay.close"),
                button -> onClose()
        ).bounds(centerX + 4, this.height / 2 + 12, 100, 20).build());

        setInitialFocus(addressField);
    }

    private void loadAddress() {
        String url = addressField.getValue().trim();

        if (!UrlPolicy.isAllowed(url)) {
            status = Component.translatable("gui.webdisplay.invalid_url");
            return;
        }

        status = Component.translatable("gui.webdisplay.starting_browser");
        BrowserEngine.load(url).whenComplete((ignored, error) -> {
            if (error != null) {
                Throwable cause = error instanceof CompletionException && error.getCause() != null
                        ? error.getCause()
                        : error;
                WebDisplayMod.LOGGER.error("Could not start Chromium browser.", cause);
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

        int panelWidth = Math.min(480, this.width - 24);
        int left = (this.width - panelWidth) / 2;
        int top = this.height / 2 - 78;

        graphics.fill(left, top, left + panelWidth, top + 126, 0xFF171F2D);
        graphics.fill(left, top, left + panelWidth, top + 2, 0xFF4CC9D8);
        graphics.centeredText(this.font, this.title, this.width / 2, top + 16, 0xFFFFFFFF);
        graphics.text(
                this.font,
                Component.translatable("gui.webdisplay.address"),
                left + 12,
                this.height / 2 - 32,
                0xFFB8C6D9
        );
        graphics.centeredText(
                this.font,
                Component.translatable("gui.webdisplay.status", BrowserEngine.getState()),
                this.width / 2,
                this.height / 2 + 48,
                0xFFFFD27A
        );
        graphics.centeredText(
                this.font,
                Component.translatable("gui.webdisplay.v02_notice"),
                this.width / 2,
                this.height / 2 + 64,
                0xFF9BA9BA
        );
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
