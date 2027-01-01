package dev.logos.dimension.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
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

    /** 原版冰按完整方块遮挡环境光，会把透明冰下面的冰芯和岩石整片压成暗色；这里和玻璃一样不遮。 */
    @Override protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) { return 1f; }
}
