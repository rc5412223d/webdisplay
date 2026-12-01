package tw.bols.webdisplay;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class WebDisplayBlockEntity extends BlockEntity {
    public WebDisplayBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.WEB_DISPLAY, pos, state);
    }
}
