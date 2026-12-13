package dev.logos.dimension.glacier;

import dev.logos.dimension.LogosDimension;
import dev.logos.runtime.Effects;
import dev.logos.runtime.SpellInstance;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** 冰川环境只提供寒源；结霜、减速、伤害与皮革保暖全部交给原版冻结流程。 */
public final class Glacier {
    public static final TagKey<Biome> BIOMES = TagKey.create(Registries.BIOME, LogosDimension.id("glacial_biomes"));
    public static final TagKey<Block> HEAT_SOURCES = TagKey.create(Registries.BLOCK, LogosDimension.id("glacier_heat_sources"));
    public static final int FIRE_TICKS = 100;
    public static final double WARM_RADIUS = 2;
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, LogosDimension.ID);
    private static final Supplier<AttachmentType<Warmth>> WARMTH = ATTACHMENTS.register("glacier_warmth", () -> AttachmentType.builder(Warmth::new).build());
    private static final Set<SpellInstance> FIRED = Collections.newSetFromMap(new WeakHashMap<>());

    /** 只有五秒余温与短期热源扫描缓存，不存储温度，也不发 HUD 数据包。 */
    private static final class Warmth {
        long fireUntil = Long.MIN_VALUE;
        long checkedAt = Long.MIN_VALUE;
        BlockPos checkedFrom;
        boolean heat;
    }

    private Glacier() {}

    public static void register(IEventBus bus) { ATTACHMENTS.register(bus); }

    public static boolean inBiome(ServerPlayer player) {
        return player.level().dimension().equals(LogosDimension.CLOUDSEA)
                && player.level().getBiome(player.blockPosition()).is(BIOMES);
    }

    /** 任意一件原版保暖装备即可免冻，不能用护甲总值或抗火效果替代皮革判定。 */
    public static boolean exposed(ServerPlayer player) {
        return player.isAlive() && !player.isCreative() && !player.isSpectator()
                && player.canFreeze() && inBiome(player) && !protectedFromCold(player);
    }

    /** 只有仍有吸收值的 Logos 法术护盾才保暖，拿着实体盾牌或护盾破碎后的残留属性不算。 */
    public static boolean protectedFromCold(ServerPlayer player) {
        return player.isOnFire() || player.isInLava()
                || (player.getAbsorptionAmount() > 0 && Effects.shielded(player))
                || player.level().getGameTime() < player.getData(WARMTH).fireUntil
                || nearHeat(player);
    }

    /** 两格热源每半秒扫描一次；跨过方块边界时提前更新，不加载未生成的区块。 */
    private static boolean nearHeat(ServerPlayer player) {
        Warmth w = player.getData(WARMTH);
        long now = player.level().getGameTime();
        BlockPos pos = player.blockPosition();
        if (w.checkedFrom == null || !pos.equals(w.checkedFrom) || now - w.checkedAt >= 10 || now < w.checkedAt) {
            w.checkedAt = now;
            w.checkedFrom = pos.immutable();
            w.heat = hasHeat(player);
        }
        return w.heat;
    }

    /** 距离按玩家脚点到方块盒子的最近点计算；熄灭的营火、炉子、蜡烛和灯不供暖。 */
    public static boolean hasHeat(ServerPlayer player) {
        var level = player.level();
        Vec3 at = player.position();
        BlockPos origin = player.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-3, -3, -3), origin.offset(3, 3, 3))) {
            double dx = Math.max(0, Math.max(pos.getX() - at.x, at.x - pos.getX() - 1));
            double dy = Math.max(0, Math.max(pos.getY() - at.y, at.y - pos.getY() - 1));
            double dz = Math.max(0, Math.max(pos.getZ() - at.z, at.z - pos.getZ() - 1));
            if (dx * dx + dy * dy + dz * dz > WARM_RADIUS * WARM_RADIUS || !level.hasChunkAt(pos)) continue;
            var state = level.getBlockState(pos);
            if (state.is(HEAT_SOURCES) && (!state.hasProperty(BlockStateProperties.LIT) || state.getValue(BlockStateProperties.LIT))) return true;
        }
        return false;
    }

    /** 火元素节点实际求值后才触发；同一条术式的重复、命中和延迟回调最多给一次五秒余温。 */
    public static void fireNode(SpellInstance spell) {
        if (!(spell.caster instanceof ServerPlayer caster) || !FIRED.add(spell)) return;
        for (ServerPlayer player : caster.level().getPlayers(p -> p.distanceToSqr(caster) <= WARM_RADIUS * WARM_RADIUS)) {
            player.getData(WARMTH).fireUntil = player.level().getGameTime() + FIRE_TICKS;
            if (inBiome(player)) player.setTicksFrozen(0);
        }
    }
}
