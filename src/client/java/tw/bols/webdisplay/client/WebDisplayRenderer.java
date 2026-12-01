package tw.bols.webdisplay.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import tw.bols.webdisplay.WebDisplayBlockEntity;

/**
 * Draws the most recent Chromium frame just in front of the block's north face.
 */
public final class WebDisplayRenderer
        implements BlockEntityRenderer<WebDisplayBlockEntity, BlockEntityRenderState> {

    private static final float LEFT = 0.0625F;
    private static final float RIGHT = 0.9375F;
    private static final float BOTTOM = 0.0625F;
    private static final float TOP = 0.9375F;
    private static final float FRONT_Z = -0.002F;
    private static final int FULL_BRIGHT = 15_728_880;

    @Override
    public BlockEntityRenderState createRenderState() {
        return new BlockEntityRenderState();
    }

    @Override
    public void submit(
            BlockEntityRenderState state,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            CameraRenderState camera
    ) {
        if (!WebDisplayTexture.isReady()) {
            return;
        }

        collector.submitCustomGeometry(
                poseStack,
                RenderTypes.entityCutout(WebDisplayTexture.TEXTURE_ID),
                (pose, vertices) -> {
                    var matrix = pose.pose();

                    // Winding is counter-clockwise when viewed from the north,
                    // giving the surface an outward-facing -Z normal.
                    vertices.addVertex(matrix, LEFT, TOP, FRONT_Z)
                            .setColor(-1)
                            .setUv(0.0F, 0.0F)
                            .setOverlay(OverlayTexture.NO_OVERLAY)
                            .setLight(FULL_BRIGHT)
                            .setNormal(pose, 0.0F, 0.0F, -1.0F);

                    vertices.addVertex(matrix, RIGHT, TOP, FRONT_Z)
                            .setColor(-1)
                            .setUv(1.0F, 0.0F)
                            .setOverlay(OverlayTexture.NO_OVERLAY)
                            .setLight(FULL_BRIGHT)
                            .setNormal(pose, 0.0F, 0.0F, -1.0F);

                    vertices.addVertex(matrix, RIGHT, BOTTOM, FRONT_Z)
                            .setColor(-1)
                            .setUv(1.0F, 1.0F)
                            .setOverlay(OverlayTexture.NO_OVERLAY)
                            .setLight(FULL_BRIGHT)
                            .setNormal(pose, 0.0F, 0.0F, -1.0F);

                    vertices.addVertex(matrix, LEFT, BOTTOM, FRONT_Z)
                            .setColor(-1)
                            .setUv(0.0F, 1.0F)
                            .setOverlay(OverlayTexture.NO_OVERLAY)
                            .setLight(FULL_BRIGHT)
                            .setNormal(pose, 0.0F, 0.0F, -1.0F);
                }
        );
    }
}
