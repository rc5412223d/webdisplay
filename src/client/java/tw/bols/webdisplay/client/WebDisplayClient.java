package tw.bols.webdisplay.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import tw.bols.webdisplay.ModBlocks;

public final class WebDisplayClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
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
