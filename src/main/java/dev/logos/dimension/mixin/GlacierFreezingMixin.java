package dev.logos.dimension.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.logos.dimension.glacier.Glacier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 将冰川里的原版解冻分支改为累积结霜，不伪造细雪方块接触，也不另加伤害或减速。 */
@Mixin(LivingEntity.class)
abstract class GlacierFreezingMixin {
    /** 在原版检查减速与冻伤之前消霜，避免刚获得保护时还挨一次伤害；细雪里也一样。 */
    @Inject(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;removeFrost()V"))
    private void logos_dimension$warm(CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer player && Glacier.inBiome(player) && Glacier.protectedFromCold(player)) {
            player.setTicksFrozen(0);
        }
    }

    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;setTicksFrozen(I)V"))
    private void logos_dimension$glacier(LivingEntity entity, int thawed, Operation<Void> original) {
        if (entity instanceof ServerPlayer player && Glacier.exposed(player)) {
            original.call(entity, Math.min(entity.getTicksRequiredToFreeze(), entity.getTicksFrozen() + 1));
        } else {
            original.call(entity, thawed);
        }
    }
}
