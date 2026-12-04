package tw.bols.webdisplay.client;

import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Set;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import tw.bols.webdisplay.browser.BrowserEngine;

/** Owns one Minecraft GPU texture for each active display browser session. */
public final class WebDisplayTexture {
    private static final Map<Long, DynamicTexture> TEXTURES = new ConcurrentHashMap<>();
    private static final Map<Long, Long> UPLOADED_FRAMES = new ConcurrentHashMap<>();
    private static final Map<Long, Long> LAST_UPLOAD_NANOS = new ConcurrentHashMap<>();

    private WebDisplayTexture() {
    }

    public static Identifier textureId(long displayKey) {
        return Identifier.fromNamespaceAndPath(
                "webdisplay",
                "dynamic/display_" + Long.toUnsignedString(displayKey, 36)
        );
    }

    public static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        Set<Long> active = BrowserEngine.activeSessionKeys();

        for (long key : Set.copyOf(TEXTURES.keySet())) {
            if (!active.contains(key)) {
                DynamicTexture removed = TEXTURES.remove(key);
                if (removed != null) {
                    minecraft.getTextureManager().release(textureId(key));
                }
                UPLOADED_FRAMES.remove(key);
                LAST_UPLOAD_NANOS.remove(key);
            }
        }

        for (long key : active) {
            BrowserEngine.Frame frame = BrowserEngine.getLatestFrame(key);
            if (frame == null || frame.capturedAtNanos() == UPLOADED_FRAMES.getOrDefault(key, Long.MIN_VALUE)) {
                continue;
            }

            long now = System.nanoTime();
            if (now - LAST_UPLOAD_NANOS.getOrDefault(key, 0L) < 100_000_000L) {
                continue;
            }

            DynamicTexture texture = TEXTURES.get(key);
            if (texture == null) {
                texture = new DynamicTexture(
                        "WebDisplay browser frame " + Long.toUnsignedString(key),
                        BrowserEngine.VIEW_WIDTH,
                        BrowserEngine.VIEW_HEIGHT,
                        true
                );
                TEXTURES.put(key, texture);
                minecraft.getTextureManager().register(textureId(key), texture);
            }

            byte[] bgra = frame.bgra();
            int pixelCount = BrowserEngine.VIEW_WIDTH * BrowserEngine.VIEW_HEIGHT;
            if (frame.width() != BrowserEngine.VIEW_WIDTH
                    || frame.height() != BrowserEngine.VIEW_HEIGHT
                    || bgra.length < pixelCount * 4) {
                continue;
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
                destination.put(i, (alpha << 24) | (blue << 16) | (green << 8) | red);
            }

            texture.upload();
            UPLOADED_FRAMES.put(key, frame.capturedAtNanos());
            LAST_UPLOAD_NANOS.put(key, now);
        }
    }

    public static boolean isReady(long displayKey) {
        return TEXTURES.containsKey(displayKey)
                && UPLOADED_FRAMES.getOrDefault(displayKey, Long.MIN_VALUE) != Long.MIN_VALUE;
    }

    public static void shutdown() {
        Minecraft minecraft = Minecraft.getInstance();
        for (long key : TEXTURES.keySet()) {
            minecraft.getTextureManager().release(textureId(key));
        }
        TEXTURES.clear();
        UPLOADED_FRAMES.clear();
        LAST_UPLOAD_NANOS.clear();
    }
}
