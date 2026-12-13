package dev.logos.dimension.block;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/** 完整沿用原版冰的行为；只补上不同冰材之间的内部面剔除，避免冰体内反复画透明面。 */
public final class GlacierIceBlock extends IceBlock {
    public GlacierIceBlock(BlockBehaviour.Properties properties) { super(properties); }

    @Override protected boolean skipRendering(BlockState state, BlockState neighbor, Direction direction) {
        return neighbor.getBlock() instanceof GlacierIceBlock || neighbor.is(Blocks.ICE)
                || super.skipRendering(state, neighbor, direction);
    }
}
