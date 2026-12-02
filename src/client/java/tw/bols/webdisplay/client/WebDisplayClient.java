package tw.bols.webdisplay.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.world.InteractionResult;
import tw.bols.webdisplay.ModBlockEntities;
import tw.bols.webdisplay.ModBlocks;
import tw.bols.webdisplay.WebDisplayBlockEntity;
import tw.bols.webdisplay.browser.BrowserEngine;
import tw.bols.webdisplay.network.DisplayUrlResultPayload;

public final class WebDisplayClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        BlockEntityRenderers.register(ModBlockEntities.WEB_DISPLAY, context -> new WebDisplayRenderer());

        ClientPlayNetworking.registerGlobalReceiver(DisplayUrlResultPayload.TYPE, (payload, context) ->
                Minecraft.getInstance().execute(() -> {
                    long key = payload.pos().asLong();
                    if (payload.accepted()) {
                        if (payload.url().isBlank()) {
                            BrowserEngine.close(key);
                        } else {
                            BrowserEngine.open(key, payload.url());
                        }
                    }

                    if (Minecraft.getInstance().screen instanceof WebDisplayScreen screen) {
                        screen.onServerResult(payload.pos(), payload.accepted(), payload.message(), payload.url());
                    }
                })
        );

        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            WebDisplayTexture.shutdown();
            BrowserEngine.shutdown();
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            WebDisplayTexture.tick();
            BrowserEngine.pruneIdleSessions();
        });

        UseBlockCallback.EVENT.register((player, level, hand, hitResult) -> {
            if (level.isClientSide()
                    && level.getBlockState(hitResult.getBlockPos()).is(ModBlocks.WEB_DISPLAY)
                    && level.getBlockEntity(hitResult.getBlockPos()) instanceof WebDisplayBlockEntity display) {
                Minecraft.getInstance().gui.setScreen(
                        new WebDisplayScreen(hitResult.getBlockPos(), display.getUrl())
                );
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
    }
}
