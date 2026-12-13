package tw.bols.webdisplay.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import tw.bols.webdisplay.WebDisplayUrlPolicy;
import tw.bols.webdisplay.browser.BrowserEngine;
import tw.bols.webdisplay.network.SetDisplayUrlPayload;

/**
 * Small configuration toolbar for a world-placed display.
 *
 * The web page itself is rendered only by WebDisplayRenderer on the block
 * face. This screen deliberately does not draw a second browser preview.
 */
public final class WebDisplayScreen extends Screen {
    private final BlockPos displayPos;
    private final long displayKey;
    private EditBox addressField;
    private String statusMessage = "網頁會顯示在世界中的螢幕方塊表面。";
    private String configuredUrl;
    private int screenWidth;
    private int screenHeight;

    public WebDisplayScreen(BlockPos displayPos, String dimensionId, String initialUrl, int screenWidth, int screenHeight) {
        super(Component.translatable("gui.webdisplay.title"));
        this.displayPos = displayPos.immutable();
        this.displayKey = BrowserEngine.displayKey(dimensionId, displayPos.asLong());
        this.configuredUrl = initialUrl == null ? "" : initialUrl;
        this.screenWidth = Math.max(1, Math.min(8, screenWidth));
        this.screenHeight = Math.max(1, Math.min(8, screenHeight));
    }

    @Override
    protected void init() {
        int margin = 18;
        int gap = 5;
        int fieldY = this.height / 2 - 48;
        int buttonY = fieldY + 27;
        int sizeButtonY = buttonY + 25;

        addressField = addRenderableWidget(new EditBox(
                this.font, margin, fieldY, Math.max(90, this.width - margin * 2), 20,
                Component.translatable("gui.webdisplay.address")
        ));
        addressField.setMaxLength(2048);
        addressField.setValue(configuredUrl.isBlank() ? "https://example.com" : configuredUrl);

        int[] widths = {52, 72, 52, 52, 52};
        String[] labels = {"上一頁", "重新載入", "停止", "載入", "清除"};
        int total = 0;
        for (int width : widths) total += width;
        total += gap * (widths.length - 1);
        int x = (this.width - total) / 2;

        addRenderableWidget(Button.builder(Component.literal(labels[0]), button -> {
            BrowserEngine.goBack(displayKey);
            statusMessage = "已送出上一頁指令。";
        }).bounds(x, buttonY, widths[0], 20).build());
        x += widths[0] + gap;

        addRenderableWidget(Button.builder(Component.literal(labels[1]), button -> {
            BrowserEngine.reload(displayKey);
            statusMessage = "已送出重新載入指令。";
        }).bounds(x, buttonY, widths[1], 20).build());
        x += widths[1] + gap;

        addRenderableWidget(Button.builder(Component.literal(labels[2]), button -> {
            BrowserEngine.stop(displayKey);
            statusMessage = "已送出停止載入指令。";
        }).bounds(x, buttonY, widths[2], 20).build());
        x += widths[2] + gap;

        addRenderableWidget(Button.builder(Component.literal(labels[3]), button -> requestUrl(false))
                .bounds(x, buttonY, widths[3], 20).build());
        x += widths[3] + gap;

        addRenderableWidget(Button.builder(Component.literal(labels[4]), button -> requestUrl(true))
                .bounds(x, buttonY, widths[4], 20).build());

        int sizeButtonWidth = 68;
        int sizeGap = 6;
        int sizeTotal = sizeButtonWidth * 4 + sizeGap * 3;
        int sizeX = (this.width - sizeTotal) / 2;
        addRenderableWidget(Button.builder(Component.literal("寬度 −"), button -> changeWidth(-1))
                .bounds(sizeX, sizeButtonY, sizeButtonWidth, 20).build());
        sizeX += sizeButtonWidth + sizeGap;
        addRenderableWidget(Button.builder(Component.literal("寬度 +"), button -> changeWidth(1))
                .bounds(sizeX, sizeButtonY, sizeButtonWidth, 20).build());
        sizeX += sizeButtonWidth + sizeGap;
        addRenderableWidget(Button.builder(Component.literal("高度 −"), button -> changeHeight(-1))
                .bounds(sizeX, sizeButtonY, sizeButtonWidth, 20).build());
        sizeX += sizeButtonWidth + sizeGap;
        addRenderableWidget(Button.builder(Component.literal("高度 +"), button -> changeHeight(1))
                .bounds(sizeX, sizeButtonY, sizeButtonWidth, 20).build());

        setInitialFocus(addressField);
    }

    private void changeWidth(int delta) {
        int nextWidth = Math.max(1, Math.min(8, screenWidth + delta));
        if ((long) nextWidth * screenHeight > 64) {
            statusMessage = "螢幕最多只能使用 64 個方塊。";
            return;
        }
        screenWidth = nextWidth;
    }

    private void changeHeight(int delta) {
        int nextHeight = Math.max(1, Math.min(8, screenHeight + delta));
        if ((long) screenWidth * nextHeight > 64) {
            statusMessage = "螢幕最多只能使用 64 個方塊。";
            return;
        }
        screenHeight = nextHeight;
    }

    private void requestUrl(boolean clear) {
        String url = clear ? "" : addressField.getValue().trim();
        if (!url.isBlank() && !WebDisplayUrlPolicy.isAllowed(url)) {
            statusMessage = "網址無效，請輸入完整的 HTTP 或 HTTPS 網址。";
            return;
        }

        statusMessage = "正在等待伺服器確認網址……";
        ClientPlayNetworking.send(new SetDisplayUrlPayload(displayPos, url, screenWidth, screenHeight));
    }

    public void onServerResult(BlockPos pos, boolean accepted, String message, String url) {
        if (!displayPos.equals(pos)) {
            return;
        }

        statusMessage = message == null ? "" : message;
        if (!accepted) {
            return;
        }

        configuredUrl = url == null ? "" : url;
        if (addressField != null) {
            addressField.setValue(configuredUrl);
        }

        // Return to the world after the server accepts the URL. The page is
        // displayed on the block face, never inside this configuration screen.
        WebDisplayClient.clearActiveScreen(this);
        Minecraft.getInstance().gui.setScreen(null);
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

        int panelWidth = Math.min(this.width - 20, 520);
        int panelLeft = (this.width - panelWidth) / 2;
        int panelTop = this.height / 2 - 78;
        int panelBottom = this.height / 2 + 69;

        graphics.fill(panelLeft - 10, panelTop - 10, panelLeft + panelWidth + 10,
                panelBottom + 10, 0xE6101724);
        graphics.fill(panelLeft - 10, panelTop - 10, panelLeft + panelWidth + 10,
                panelTop - 8, 0xFF4CC9D8);
        graphics.centeredText(this.font, this.title, this.width / 2, panelTop + 2, 0xFFFFFFFF);
        graphics.centeredText(
                this.font,
                Component.literal("輸入網址後按「載入」；網頁會出現在世界中的方塊螢幕上"),
                this.width / 2,
                panelTop + 23,
                0xFFB8C6D9
        );
        graphics.centeredText(
                this.font,
                Component.literal("目前尺寸：" + screenWidth + " × " + screenHeight + " 格（請先在世界中擺好完整矩形）"),
                this.width / 2,
                panelTop + 49,
                0xFF9FE3E8
        );
        graphics.centeredText(
                this.font,
                Component.literal(statusMessage),
                this.width / 2,
                panelBottom + 2,
                0xFFFFD27A
        );
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isConfirmation() && addressField != null && addressField.isFocused()) {
            requestUrl(false);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        WebDisplayClient.clearActiveScreen(this);
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
