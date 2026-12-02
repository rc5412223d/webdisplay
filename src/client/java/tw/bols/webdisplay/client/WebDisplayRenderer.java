package tw.bols.webdisplay.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import tw.bols.webdisplay.WebDisplayBlock;
import tw.bols.webdisplay.WebDisplayBlockEntity;
import tw.bols.webdisplay.browser.BrowserEngine;
import tw.bols.webdisplay.WebDisplayUrlPolicy;

/** Draws the block's own browser session on its configured front face. */
public final class WebDisplayRenderer
        implements BlockEntityRenderer<WebDisplayBlockEntity, WebDisplayRenderState> {

    private static final float LEFT = 0.0625F;
    private static final float RIGHT = 0.9375F;
    private static final float BOTTOM = 0.0625F;
    private static final float TOP = 0.9375F;
    private static final float FRONT_Z = -0.002F;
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
        if (!WebDisplayTexture.isReady(state.displayKey)) {
            return;
        }

        float rotation = switch (state.facing) {
            case NORTH -> 0.0F;
            case EAST -> -90.0F;
            case SOUTH -> 180.0F;
            case WEST -> 90.0F;
            default -> 0.0F;
        };

        poseStack.pushPose();
        poseStack.translate(0.5D, 0.5D, 0.5D);
        poseStack.mulPose(Axis.YP.rotationDegrees(rotation));
        poseStack.translate(-0.5D, -0.5D, -0.5D);

        collector.submitCustomGeometry(
                poseStack,
                RenderTypes.entityCutout(WebDisplayTexture.textureId(state.displayKey)),
                (pose, vertices) -> {
                    var matrix = pose.pose();
                    vertices.addVertex(matrix, LEFT, TOP, FRONT_Z)
                            .setColor(-1).setUv(0.0F, 0.0F)
                            .setOverlay(OverlayTexture.NO_OVERLAY)
                            .setLight(FULL_BRIGHT)
                            .setNormal(pose, 0.0F, 0.0F, -1.0F);

                    vertices.addVertex(matrix, RIGHT, TOP, FRONT_Z)
                            .setColor(-1).setUv(1.0F, 0.0F)
                            .setOverlay(OverlayTexture.NO_OVERLAY)
                            .setLight(FULL_BRIGHT)
                            .setNormal(pose, 0.0F, 0.0F, -1.0F);

                    vertices.addVertex(matrix, RIGHT, BOTTOM, FRONT_Z)
                            .setColor(-1).setUv(1.0F, 1.0F)
                            .setOverlay(OverlayTexture.NO_OVERLAY)
                            .setLight(FULL_BRIGHT)
                            .setNormal(pose, 0.0F, 0.0F, -1.0F);

                    vertices.addVertex(matrix, LEFT, BOTTOM, FRONT_Z)
                            .setColor(-1).setUv(0.0F, 1.0F)
                            .setOverlay(OverlayTexture.NO_OVERLAY)
                            .setLight(FULL_BRIGHT)
                            .setNormal(pose, 0.0F, 0.0F, -1.0F);
                }
        );

        poseStack.popPose();
    }
}
