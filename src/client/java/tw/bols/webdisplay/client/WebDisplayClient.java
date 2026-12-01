package tw.bols.webdisplay.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.world.InteractionResult;
import tw.bols.webdisplay.ModBlockEntities;
import tw.bols.webdisplay.ModBlocks;
import tw.bols.webdisplay.browser.BrowserEngine;

public final class WebDisplayClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        WebDisplayTexture.initialize();
        BlockEntityRenderers.register(ModBlockEntities.WEB_DISPLAY, context -> new WebDisplayRenderer());

        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            // Release the GPU texture on the client thread and close Chromium on its worker thread.
            WebDisplayTexture.shutdown();
            BrowserEngine.shutdown();
        });

        // Texture uploads happen on the client tick, never from a render callback.
        ClientTickEvents.END_CLIENT_TICK.register(client -> WebDisplayTexture.tick());

        UseBlockCallback.EVENT.register((player, level, hand, hitResult) -> {
            if (level.isClientSide()
                    && level.getBlockState(hitResult.getBlockPos()).is(ModBlocks.WEB_DISPLAY)) {
                Minecraft.getInstance().gui.setScreen(new WebDisplayScreen());
                return InteractionResult.SUCCESS;
            }

            return InteractionResult.PASS;
        });
    }
}
