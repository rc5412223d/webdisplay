package tw.bols.webdisplay;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A normal full-cube block with a client-rendered browser surface on its north face.
 */
public final class WebDisplayBlock extends Block implements EntityBlock {
    public WebDisplayBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WebDisplayBlockEntity(pos, state);
    }
}
