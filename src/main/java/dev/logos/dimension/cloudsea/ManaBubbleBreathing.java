package dev.logos.dimension.cloudsea;

import dev.logos.dimension.LogosDimension;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;

/**
 * 在魔力泡泡里不耗氧：眼睛所在的格子是泡泡时，算作能呼吸，但不回气——气泡值既不下降也不上涨，不会溺水受伤。
 * 游泳、浮力仍按水处理（泡泡的流体状态是水），这里只管氧气。离开泡泡后不改事件，原版照常耗氧或回气。
 * 原版的气泡柱用的是同一个钩子（眼睛在气泡柱里算能呼吸）。见 docs/MANA_SEA.md 第十一节。
 */
@EventBusSubscriber(modid = LogosDimension.ID)
public final class ManaBubbleBreathing {
    @SubscribeEvent
    static void breathe(LivingBreatheEvent event) {
        LivingEntity entity = event.getEntity();
        // 每个生物每刻都会触发；不在水里（泡泡的流体状态是水）就不用查方块。
        if (!entity.isInWater()) return;
        var eye = BlockPos.containing(entity.getX(), entity.getEyeY(), entity.getZ());
        if (!(entity.level().getBlockState(eye).getBlock() instanceof ManaBubbleBlock)) return;
        event.setCanBreathe(true);
        event.setRefillAirAmount(0);
    }

    private ManaBubbleBreathing() {}
}
