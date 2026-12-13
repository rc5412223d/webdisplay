package tw.bols.webdisplay.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import tw.bols.webdisplay.ModBlockEntities;
import tw.bols.webdisplay.ModBlocks;
import tw.bols.webdisplay.WebDisplayBlock;
import tw.bols.webdisplay.WebDisplayBlockEntity;
import tw.bols.webdisplay.browser.BrowserEngine;
import tw.bols.webdisplay.client.input.BrowserInputBridge;
import tw.bols.webdisplay.network.DisplayUrlResultPayload;

public final class WebDisplayClient implements ClientModInitializer {
    private static volatile WebDisplayScreen activeScreen;
    // Keep the embedded Chromium runtime completely dormant until a display is used.
    private static volatile boolean browserRuntimeActivated;
    private static boolean leftMouseWasDown;
    private static long directClickDisplayKey;
    private static int directClickX;
    private static int directClickY;

    public static void setActiveScreen(WebDisplayScreen screen) {
        activeScreen = screen;
    }

    public static void activateBrowserRuntime() {
        browserRuntimeActivated = true;
    }

    public static void clearActiveScreen(WebDisplayScreen screen) {
        if (activeScreen == screen) {
            activeScreen = null;
        }
    }

    public static void handleServerResult(
            BlockPos pos,
            boolean accepted,
            String message,
            String url
    ) {
        WebDisplayScreen screen = activeScreen;
        if (screen != null) {
            screen.onServerResult(pos, accepted, message, url);
        }
    }

    @Override
    public void onInitializeClient() {
        BlockEntityRenderers.register(ModBlockEntities.WEB_DISPLAY, context -> new WebDisplayRenderer());

        ClientPlayNetworking.registerGlobalReceiver(DisplayUrlResultPayload.TYPE, (payload, context) ->
                Minecraft.getInstance().execute(() -> {
                    if (Minecraft.getInstance().level != null && payload.accepted()) {
                        activateBrowserRuntime();
                        long key = BrowserEngine.displayKey(
                                Minecraft.getInstance().level.dimension().toString(),
                                payload.pos().asLong()
                        );
                        if (payload.url().isBlank()) {
                            BrowserEngine.close(key);
                        } else {
                            BrowserEngine.open(key, payload.url());
                        }
                    }
                    handleServerResult(payload.pos(), payload.accepted(), payload.message(), payload.url());
                })
        );

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            releaseDirectClick();
            BrowserInputBridge.clearFocus();
            if (browserRuntimeActivated) {
                BrowserEngine.closeAll();
                WebDisplayTexture.tick();
            }
        });

        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            releaseDirectClick();
            BrowserInputBridge.clearFocus();
            if (browserRuntimeActivated) {
                WebDisplayTexture.shutdown();
                BrowserEngine.shutdown();
            }
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            tickDirectSurfaceInput(client);
            // Do not touch JCEF/texture runtime during menu or world creation.
            if (browserRuntimeActivated) {
                WebDisplayTexture.tick();
                BrowserEngine.pruneIdleSessions();
            }
        });

        // A left-click on the rendered front face is browser input, not block mining.
        AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> {
            if (level.isClientSide()
                    && level.getBlockState(pos).is(ModBlocks.WEB_DISPLAY)
                    && level.getBlockState(pos).getValue(WebDisplayBlock.FACING) == direction
                    && !player.isShiftKeyDown()
                    && level.getBlockEntity(pos) instanceof WebDisplayBlockEntity display
                    && !display.getUrl().isBlank()) {
                SurfacePoint point = surfacePoint(Minecraft.getInstance());
                if (point != null) {
                    beginDirectClick(point);
                }
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });

        // Right-click remains the configuration/navigation toolbar.
        UseBlockCallback.EVENT.register((player, level, hand, hitResult) -> {
            if (level.isClientSide()
                    && level.getBlockState(hitResult.getBlockPos()).is(ModBlocks.WEB_DISPLAY)
                    && level.getBlockEntity(hitResult.getBlockPos()) instanceof WebDisplayBlockEntity display) {
                BrowserInputBridge.clearFocus();
                activateBrowserRuntime();
                WebDisplayBlockEntity root = display.getRootDisplay();
                BlockPos rootPos = root.getBlockPos();
                String configuredUrl = root.getUrl();
                if (!configuredUrl.isBlank()) {
                    long displayKey = BrowserEngine.displayKey(
                            level.dimension().toString(), rootPos.asLong()
                    );
                    BrowserEngine.retryFailed(displayKey, configuredUrl);
                }
                WebDisplayScreen screen = new WebDisplayScreen(
                        rootPos,
                        level.dimension().toString(),
                        configuredUrl,
                        root.getGroupWidth(),
                        root.getGroupHeight()
                );
                setActiveScreen(screen);
                Minecraft.getInstance().gui.setScreen(screen);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
    }

    private static void tickDirectSurfaceInput(Minecraft client) {
        if (client.level == null || client.player == null || client.gui.screen() != null
                || client.player.isShiftKeyDown()) {
            if (client.gui.screen() != null) {
                BrowserInputBridge.clearFocus();
            }
            if (leftMouseWasDown) {
                releaseDirectClick();
            }
            leftMouseWasDown = false;
            return;
        }

        // Minecraft 26.3 uses SDL3; read the game's own mouse state instead of GLFW.
        boolean mouseDown = client.mouseHandler.isLeftPressed();

        SurfacePoint point = surfacePoint(client);
        if (point != null) {
            BrowserInputBridge.updatePointer(point.displayKey(), point.x(), point.y());
            BrowserEngine.touch(point.displayKey());
            boolean draggingThisDisplay = mouseDown && leftMouseWasDown
                    && point.displayKey() == directClickDisplayKey;
            BrowserEngine.sendMouseMove(
                    point.displayKey(), point.x(), point.y(), draggingThisDisplay, 0
            );
        }

        if (mouseDown && !leftMouseWasDown && point != null) {
            beginDirectClick(point);
        } else if (mouseDown && leftMouseWasDown && point != null
                && point.displayKey() == directClickDisplayKey) {
            directClickX = point.x();
            directClickY = point.y();
        } else if (!mouseDown && leftMouseWasDown) {
            releaseDirectClick();
        }

        leftMouseWasDown = mouseDown;
    }

    private static void beginDirectClick(SurfacePoint point) {
        directClickDisplayKey = point.displayKey();
        directClickX = point.x();
        directClickY = point.y();
        BrowserInputBridge.focus(directClickDisplayKey, directClickX, directClickY);
        BrowserEngine.sendMouseButton(
                directClickDisplayKey, 1, true, directClickX, directClickY, 0
        );
        leftMouseWasDown = true;
    }

    private static SurfacePoint surfacePoint(Minecraft client) {
        if (!(client.hitResult instanceof BlockHitResult hit)
                || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) {
            return null;
        }

        BlockPos pos = hit.getBlockPos();
        if (!client.level.getBlockState(pos).is(ModBlocks.WEB_DISPLAY)
                || !(client.level.getBlockEntity(pos) instanceof WebDisplayBlockEntity display)) {
            return null;
        }

        WebDisplayBlockEntity root = display.getRootDisplay();
        String url = root.getUrl();
        if (url.isBlank()) {
            return null;
        }

        BlockPos origin = root.getBlockPos();
        Direction facing = root.getBlockState().getValue(WebDisplayBlock.FACING);
        if (hit.getDirection() != facing) {
            return null;
        }

        double localX = hit.getLocation().x - pos.getX();
        double localY = hit.getLocation().y - pos.getY();
        double localZ = hit.getLocation().z - pos.getZ();
        double horizontal = switch (facing) {
            case NORTH -> 1.0D - localX;
            case SOUTH -> localX;
            case EAST -> 1.0D - localZ;
            case WEST -> localZ;
            default -> 1.0D - localX;
        };
        double localU = horizontal;
        double localV = 1.0D - localY;
        if (localU < 0.0D || localU > 1.0D || localV < 0.0D || localV > 1.0D) {
            return null;
        }

        int column = WebDisplayBlock.screenColumnOffset(facing, pos, origin);
        int row = pos.getY() - origin.getY();
        int width = root.getGroupWidth();
        int height = root.getGroupHeight();
        if (column < 0 || column >= width || row < 0 || row >= height) {
            return null;
        }

        // Convert the hit on one physical tile into coordinates over the complete browser surface.
        double u = (column + localU) / width;
        double v = (height - row - 1 + localV) / height;
        long key = BrowserEngine.displayKey(
                client.level.dimension().toString(), origin.asLong()
        );
        int x = (int) Math.round(u * (BrowserEngine.VIEW_WIDTH - 1));
        int y = (int) Math.round(v * (BrowserEngine.VIEW_HEIGHT - 1));
        return new SurfacePoint(key, x, y);
    }

    private static void releaseDirectClick() {
        if (directClickDisplayKey != 0L) {
            BrowserEngine.sendMouseButton(
                    directClickDisplayKey, 1, false, directClickX, directClickY, 0
            );
            directClickDisplayKey = 0L;
        }
    }

    private record SurfacePoint(long displayKey, int x, int y) {
    }
}
