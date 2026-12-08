package dev.logos.dimension.cloudsea;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 魔力泡泡：靛潮海天湖的「湖壁」，一层裹着水的薄膜。规则见 docs/MANA_SEA.md 第十一节。
 *
 * <ul>
 *   <li>泡泡里面就是水：流体状态是水源，所以实体进来按原版的水处理——游泳、浮力、鱼都照常，不另写游泳逻辑；
 *       唯独不耗氧，见 {@link ManaBubbleBreathing}。</li>
 *   <li>对实体没有碰撞（玩家、掉落物、箭都能穿过）；不带实体的查询（原版流体扩散判断「隔墙」用的就是这种）看到的是整格，
 *       所以水既流不进泡泡、也不会把泡泡当成相邻水源去造新水源，湖里的水被兜住，泡泡外面的水也不受影响。</li>
 *   <li>流体不能替换它（{@link #canBeReplaced(BlockState, Fluid)} 恒为 false）；玩家放方块时可以顶掉它（属性 replaceable）。</li>
 *   <li>空手一碰就破（instabreak），不掉落。破掉时原版 removeBlock 会留下它的流体状态，也就是一格水源，
 *       被兜住的水连同这一格一起照常往下流。</li>
 * </ul>
 * 不改任何原版方块的行为。
 */
public class ManaBubbleBlock extends Block {
    public static final MapCodec<ManaBubbleBlock> CODEC = simpleCodec(ManaBubbleBlock::new);
    /** 破、放、碰都用原版气泡破裂声；没有碰撞，踩踏和落地声实际不会响。 */
    public static final SoundType SOUND = new SoundType(1.0f, 1.2f, SoundEvents.BUBBLE_POP, SoundEvents.BUBBLE_POP,
            SoundEvents.BUBBLE_POP, SoundEvents.BUBBLE_POP, SoundEvents.BUBBLE_POP);

    public ManaBubbleBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        // 有实体的上下文（移动、投射物、放置检查）一律穿过；CollisionContext.empty() 这类没有实体的查询（流体扩散、支撑面）看到整格。
        return context instanceof EntityCollisionContext entityContext && entityContext.getEntity() != null
                ? Shapes.empty() : Shapes.block();
    }

    @Override
    protected VoxelShape getVisualShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return Fluids.WATER.getSource(false);
    }

    @Override
    protected boolean canBeReplaced(BlockState state, Fluid fluid) {
        return false;
    }

    @Override
    protected boolean skipRendering(BlockState state, BlockState adjacent, Direction direction) {
        // 泡泡与泡泡之间、泡泡朝着水的那一面都不画，只在朝空气的外表面看到一层膜。
        return adjacent.is(this) || adjacent.getFluidState().is(FluidTags.WATER) || super.skipRendering(state, adjacent, direction);
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1.0f;
    }
}
