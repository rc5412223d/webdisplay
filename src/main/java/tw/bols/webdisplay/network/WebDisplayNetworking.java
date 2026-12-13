package tw.bols.webdisplay.network;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import tw.bols.webdisplay.ModBlocks;
import tw.bols.webdisplay.WebDisplayBlock;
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

            try {
                WebDisplayBlockEntity.validateDimensions(payload.width(), payload.height());
            } catch (IllegalArgumentException exception) {
                sendResult(player, payload, false, "Invalid screen dimensions.", "");
                return;
            }

            BlockEntity found = player.level().getBlockEntity(payload.pos());
            if (!(found instanceof WebDisplayBlockEntity clickedDisplay)) {
                sendResult(player, payload, false, "The display block no longer exists.", "");
                return;
            }

            WebDisplayBlockEntity root = clickedDisplay.getRootDisplay();
            BlockPos rootPos = root.getBlockPos();
            if (root.getOwner() != null
                    && !root.isOwner(player.getUUID())
                    && !player.level().getServer().getPlayerList().isOp(
                            new NameAndId(player.getUUID(), player.getGameProfile().name()))) {
                sendResult(player, payload, false,
                        "Only the display owner or a server operator can change this URL.", root.getUrl());
                return;
            }

            Direction facing = root.getBlockState().getValue(WebDisplayBlock.FACING);
            Direction right = WebDisplayBlock.screenRight(facing);

            double nearestTileDistance = Double.MAX_VALUE;
            for (int row = 0; row < payload.height(); row++) {
                for (int column = 0; column < payload.width(); column++) {
                    BlockPos tilePos = rootPos.relative(right, column).above(row);
                    nearestTileDistance = Math.min(nearestTileDistance, player.distanceToSqr(
                            tilePos.getX() + 0.5D, tilePos.getY() + 0.5D, tilePos.getZ() + 0.5D
                    ));
                }
            }
            if (nearestTileDistance > 64.0D) {
                sendResult(player, payload, false, "You must be within 8 blocks of the screen.", root.getUrl());
                return;
            }

            // Validate the entire rectangle before changing any block entity.
            for (int row = 0; row < payload.height(); row++) {
                for (int column = 0; column < payload.width(); column++) {
                    BlockPos tilePos = rootPos.relative(right, column).above(row);
                    BlockState tileState = player.level().getBlockState(tilePos);
                    BlockEntity tileEntity = player.level().getBlockEntity(tilePos);
                    if (!tileState.is(ModBlocks.WEB_DISPLAY)
                            || tileState.getValue(WebDisplayBlock.FACING) != facing
                            || !(tileEntity instanceof WebDisplayBlockEntity tile)) {
                        sendResult(player, payload, false,
                                "Place matching Web Display blocks in a complete rectangle first.", root.getUrl());
                        return;
                    }

                    WebDisplayBlockEntity existingRoot = tile.getRootDisplay();
                    boolean sameScreen = existingRoot.getBlockPos().equals(rootPos);
                    boolean occupiedByAnotherScreen = !sameScreen
                            && (!tile.getGroupOrigin().equals(tilePos)
                            || !tile.getUrl().isBlank()
                            || tile.getOwner() != null
                            || tile.getGroupWidth() != 1
                            || tile.getGroupHeight() != 1);
                    if (occupiedByAnotherScreen) {
                        sendResult(player, payload, false,
                                "One or more blocks already belong to another configured display.", root.getUrl());
                        return;
                    }
                }
            }

            // Release old child links that fall outside the new rectangle.
            int oldWidth = root.getGroupWidth();
            int oldHeight = root.getGroupHeight();
            for (int row = 0; row < oldHeight; row++) {
                for (int column = 0; column < oldWidth; column++) {
                    BlockPos oldPos = rootPos.relative(right, column).above(row);
                    if (oldPos.equals(rootPos)) {
                        continue;
                    }
                    BlockEntity oldEntity = player.level().getBlockEntity(oldPos);
                    if (oldEntity instanceof WebDisplayBlockEntity oldTile
                            && oldTile.getGroupOrigin().equals(rootPos)) {
                        oldTile.clearGroupLink();
                    }
                }
            }

            root.configureGroup(payload.url(), player.getUUID(), payload.width(), payload.height());

            for (int row = 0; row < payload.height(); row++) {
                for (int column = 0; column < payload.width(); column++) {
                    BlockPos tilePos = rootPos.relative(right, column).above(row);
                    if (tilePos.equals(rootPos)) {
                        continue;
                    }
                    BlockEntity tileEntity = player.level().getBlockEntity(tilePos);
                    if (tileEntity instanceof WebDisplayBlockEntity tile) {
                        tile.linkToGroup(rootPos);
                    }
                }
            }

            sendResult(player, payload, true,
                    payload.url().isBlank() ? "Screen cleared." : "Screen updated.",
                    root.getUrl());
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
