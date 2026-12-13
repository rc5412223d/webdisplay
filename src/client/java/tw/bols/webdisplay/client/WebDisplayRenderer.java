package tw.bols.webdisplay.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import tw.bols.webdisplay.WebDisplayBlock;
import tw.bols.webdisplay.WebDisplayBlockEntity;
import tw.bols.webdisplay.WebDisplayUrlPolicy;
import tw.bols.webdisplay.browser.BrowserEngine;

/** Draws the block's own browser session on its configured front face. */
public final class WebDisplayRenderer
        implements BlockEntityRenderer<WebDisplayBlockEntity, WebDisplayRenderState> {

    private static final float LEFT = 0.0625F;
    private static final float RIGHT = 0.9375F;
    private static final float BOTTOM = 0.0625F;
    private static final float TOP = 0.9375F;
    private static final int FULL_BRIGHT = 15_728_880;

    @Override
    public WebDisplayRenderState createRenderState() {
        return new WebDisplayRenderState();
    }

    @Override
    public void extractRenderState(
            WebDisplayBlockEntity blockEntity,
            WebDisplayRenderState state,
            float partialTicks,
            Vec3 cameraPosition,
            ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress
    ) {
        BlockEntityRenderer.super.extractRenderState(
                blockEntity, state, partialTicks, cameraPosition, breakProgress
        );

        WebDisplayBlockEntity root = blockEntity.getRootDisplay();
        var origin = root.getBlockPos();
        state.displayKey = BrowserEngine.displayKey(
                blockEntity.getLevel().dimension().toString(),
                origin.asLong()
        );
        state.facing = blockEntity.getBlockState().getValue(WebDisplayBlock.FACING);

        int width = root.getGroupWidth();
        int height = root.getGroupHeight();
        int column = WebDisplayBlock.screenColumnOffset(
                state.facing, blockEntity.getBlockPos(), origin
        );
        int row = blockEntity.getBlockPos().getY() - origin.getY();
        if (column < 0 || column >= width || row < 0 || row >= height) {
            state.u0 = 0.0F;
            state.v0 = 0.0F;
            state.u1 = 1.0F;
            state.v1 = 1.0F;
        } else {
            state.u0 = (float) column / width;
            state.u1 = (float) (column + 1) / width;
            state.v0 = (float) (height - row - 1) / height;
            state.v1 = (float) (height - row) / height;
        }

        String url = blockEntity.getUrl();
        if (url == null || url.isBlank()) {
            BrowserEngine.close(state.displayKey);
        } else if (WebDisplayUrlPolicy.isAllowed(url)) {
            WebDisplayClient.activateBrowserRuntime();
            BrowserEngine.open(state.displayKey, url);
        }
    }

    @Override
    public void submit(
            WebDisplayRenderState state,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            CameraRenderState camera
    ) {
        long displayKey = state.displayKey;
        if (!WebDisplayTexture.isReady(displayKey)) {
            return;
        }

        Direction facing = state.facing;
        float normalX = facing == Direction.EAST ? 1.0F : facing == Direction.WEST ? -1.0F : 0.0F;
        float normalZ = facing == Direction.NORTH ? -1.0F : facing == Direction.SOUTH ? 1.0F : 0.0F;

        collector.submitCustomGeometry(
                poseStack,
                RenderTypes.entityCutout(WebDisplayTexture.textureId(displayKey)),
                (pose, vertices) -> {
                    var matrix = pose.pose();

                    float[] p0 = point(facing, LEFT, TOP);
                    vertices.addVertex(matrix, p0[0], p0[1], p0[2])
                            .setColor(-1).setUv(state.u0, state.v0)
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT)
                            .setNormal(pose, normalX, 0.0F, normalZ);

                    float[] p1 = point(facing, RIGHT, TOP);
                    vertices.addVertex(matrix, p1[0], p1[1], p1[2])
                            .setColor(-1).setUv(state.u1, state.v0)
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT)
                            .setNormal(pose, normalX, 0.0F, normalZ);

                    float[] p2 = point(facing, RIGHT, BOTTOM);
                    vertices.addVertex(matrix, p2[0], p2[1], p2[2])
                            .setColor(-1).setUv(state.u1, state.v1)
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT)
                            .setNormal(pose, normalX, 0.0F, normalZ);

                    float[] p3 = point(facing, LEFT, BOTTOM);
                    vertices.addVertex(matrix, p3[0], p3[1], p3[2])
                            .setColor(-1).setUv(state.u0, state.v1)
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT)
                            .setNormal(pose, normalX, 0.0F, normalZ);
                }
        );
    }

    private static float[] point(Direction facing, float x, float y) {
        return switch (facing) {
            case EAST -> new float[]{1.002F, y, 1.0F - x};
            case SOUTH -> new float[]{x, y, 1.002F};
            case WEST -> new float[]{-0.002F, y, x};
            default -> new float[]{1.0F - x, y, -0.002F};
        };
    }
}
