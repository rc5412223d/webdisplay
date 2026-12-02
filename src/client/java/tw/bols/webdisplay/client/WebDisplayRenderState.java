package tw.bols.webdisplay.client;

import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.core.Direction;

public final class WebDisplayRenderState extends BlockEntityRenderState {
    public long displayKey;
    public Direction facing = Direction.NORTH;
}
