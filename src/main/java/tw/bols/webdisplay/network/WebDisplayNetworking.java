package tw.bols.webdisplay.network;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.level.block.entity.BlockEntity;
import tw.bols.webdisplay.WebDisplayBlockEntity;
import tw.bols.webdisplay.WebDisplayMod;
import tw.bols.webdisplay.WebDisplayUrlPolicy;

public final class WebDisplayNetworking {
    private WebDisplayNetworking() {
    }

    public static void initialize() {
        PayloadTypeRegistry.serverboundPlay().register(
                SetDisplayUrlPayload.TYPE,
                SetDisplayUrlPayload.CODEC
        );
        PayloadTypeRegistry.clientboundPlay().register(
                DisplayUrlResultPayload.TYPE,
                DisplayUrlResultPayload.CODEC
        );

        ServerPlayNetworking.registerGlobalReceiver(SetDisplayUrlPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();

            if (!payload.url().isBlank() && !WebDisplayUrlPolicy.isAllowed(payload.url())) {
                sendResult(player, payload, false, "Only valid HTTP and HTTPS URLs are allowed.", "");
                return;
            }

            if (player.distanceToSqr(
                    payload.pos().getX() + 0.5D,
                    payload.pos().getY() + 0.5D,
                    payload.pos().getZ() + 0.5D
            ) > 64.0D) {
                sendResult(player, payload, false, "You are too far away from this display.", "");
                return;
            }

            BlockEntity found = player.level().getBlockEntity(payload.pos());
            if (!(found instanceof WebDisplayBlockEntity display)) {
                sendResult(player, payload, false, "The display block no longer exists.", "");
                return;
            }

            if (display.getOwner() != null
                    && !display.isOwner(player.getUUID())
                    && !player.level().getServer().getPlayerList().isOp(new NameAndId(player.getUUID(), player.getGameProfile().name()))) {
                sendResult(player, payload, false, "Only the display owner or a server operator can change this URL.", display.getUrl());
                return;
            }

            try {
                display.configure(payload.url(), player.getUUID());
                sendResult(player, payload, true,
                        payload.url().isBlank() ? "Display cleared." : "Display URL updated.",
                        display.getUrl());
            } catch (IllegalArgumentException exception) {
                WebDisplayMod.LOGGER.warn("Rejected invalid WebDisplay URL from {}.", player.getGameProfile().name());
                sendResult(player, payload, false, "The URL is too long.", display.getUrl());
            }
        });

        WebDisplayMod.LOGGER.info("WebDisplay networking initialized.");
    }

    private static void sendResult(
            ServerPlayer player,
            SetDisplayUrlPayload request,
            boolean accepted,
            String message,
            String url
    ) {
        if (ServerPlayNetworking.canSend(player, DisplayUrlResultPayload.TYPE)) {
            ServerPlayNetworking.send(player,
                    new DisplayUrlResultPayload(request.pos(), accepted, message, url));
        }
    }
}
