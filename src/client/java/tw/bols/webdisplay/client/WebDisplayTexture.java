package tw.bols.webdisplay.client;

import java.nio.ByteOrder;
import java.nio.IntBuffer;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import tw.bols.webdisplay.browser.BrowserEngine;

/**
 * Owns the GPU texture used by all Web Display blocks on this client.
 *
 * CEF produces BGRA bytes. NativeImage's RGBA storage uses ABGR packed ints
 * on little-endian systems, so each pixel is reordered before upload.
 */
public final class WebDisplayTexture {
    public static final Identifier TEXTURE_ID =
            Identifier.fromNamespaceAndPath("webdisplay", "dynamic/browser");

    private static DynamicTexture texture;
    private static long lastUploadedFrame = Long.MIN_VALUE;
    private static long lastUploadNanos;

    private WebDisplayTexture() {
    }

    public static void initialize() {
        if (texture != null) {
            return;
        }

        texture = new DynamicTexture(
                "WebDisplay browser frame",
                BrowserEngine.VIEW_WIDTH,
                BrowserEngine.VIEW_HEIGHT,
                true
        );
        Minecraft.getInstance().getTextureManager().register(TEXTURE_ID, texture);
    }

    /**
     * Must be called from the client tick, outside a render pass.
     */
    public static void tick() {
        if (texture == null) {
            initialize();
        }

        BrowserEngine.Frame frame = BrowserEngine.getLatestFrame();
        if (frame == null || frame.capturedAtNanos() == lastUploadedFrame) {
            return;
        }

        long now = System.nanoTime();
        // Cap texture uploads at 20 FPS to avoid spending the whole client tick
        // converting a full HD browser frame.
        if (now - lastUploadNanos < 50_000_000L) {
            return;
        }

        byte[] bgra = frame.bgra();
        int pixelCount = BrowserEngine.VIEW_WIDTH * BrowserEngine.VIEW_HEIGHT;
        if (bgra.length < pixelCount * 4) {
            return;
        }

        NativeImage image = texture.getPixels();
        IntBuffer destination = image.getPixelBytes()
                .order(ByteOrder.nativeOrder())
                .asIntBuffer();

        for (int i = 0, source = 0; i < pixelCount; i++, source += 4) {
            int blue = bgra[source] & 0xFF;
            int green = bgra[source + 1] & 0xFF;
            int red = bgra[source + 2] & 0xFF;
            int alpha = bgra[source + 3] & 0xFF;

            // Native RGBA byte order represented as an ABGR int.
            destination.put(i, (alpha << 24) | (blue << 16) | (green << 8) | red);
        }

        texture.upload();
        lastUploadedFrame = frame.capturedAtNanos();
        lastUploadNanos = now;
    }

    public static boolean isReady() {
        return texture != null && lastUploadedFrame != Long.MIN_VALUE;
    }

    public static void shutdown() {
        if (texture != null) {
            Minecraft.getInstance().getTextureManager().release(TEXTURE_ID);
            texture = null;
        }
        lastUploadedFrame = Long.MIN_VALUE;
        lastUploadNanos = 0L;
    }
}
