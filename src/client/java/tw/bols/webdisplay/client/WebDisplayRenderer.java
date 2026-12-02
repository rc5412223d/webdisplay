package tw.bols.webdisplay.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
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

        state.displayKey = blockEntity.getBlockPos().asLong();
        state.facing = blockEntity.getBlockState().getValue(WebDisplayBlock.FACING);

        String url = blockEntity.getUrl();
        if (url == null || url.isBlank()) {
            BrowserEngine.close(state.displayKey);
        } else if (WebDisplayUrlPolicy.isAllowed(url)) {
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
        float normalX = switch (facing) {
            case EAST -> 1.0F;
            case WEST -> -1.0F;
            default -> 0.0F;
        };
        float normalZ = switch (facing) {
            case NORTH -> -1.0F;
            case SOUTH -> 1.0F;
            default -> 0.0F;
        };

        collector.submitCustomGeometry(
                poseStack,
                RenderTypes.entityCutout(WebDisplayTexture.textureId(displayKey)),
                (pose, vertices) -> {
                    var matrix = pose.pose();
                    putVertex(vertices, matrix, facing, LEFT, TOP, 0.0F, 0.0F, normalX, normalZ, pose);
                    putVertex(vertices, matrix, facing, RIGHT, TOP, 1.0F, 0.0F, normalX, normalZ, pose);
                    putVertex(vertices, matrix, facing, RIGHT, BOTTOM, 1.0F, 1.0F, normalX, normalZ, pose);
                    putVertex(vertices, matrix, facing, LEFT, BOTTOM, 0.0F, 1.0F, normalX, normalZ, pose);
                }
        );
    }

    private static void putVertex(
            net.minecraft.client.renderer.SubmitNodeCollector.VertexConsumer vertices,
            org.joml.Matrix4f matrix,
            Direction facing,
            float x,
            float y,
            float u,
            float v,
            float normalX,
            float normalZ,
            PoseStack.Pose pose
    ) {
        float z = 0.0F;
        float transformedX;
        float transformedZ;

        switch (facing) {
            case EAST -> {
                transformedX = 1.002F;
                transformedZ = x;
            }
            case SOUTH -> {
                transformedX = 1.0F - x;
                transformedZ = 1.002F;
            }
            case WEST -> {
                transformedX = -0.002F;
                transformedZ = 1.0F - x;
            }
            default -> {
                transformedX = x;
                transformedZ = -0.002F;
            }
        }

        vertices.addVertex(matrix, transformedX, y, transformedZ)
                .setColor(-1)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(FULL_BRIGHT)
                .setNormal(pose, normalX, 0.0F, normalZ);
    }
}
