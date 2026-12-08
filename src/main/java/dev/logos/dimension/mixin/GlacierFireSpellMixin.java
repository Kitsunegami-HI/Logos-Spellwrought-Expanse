package dev.logos.dimension.mixin;

import dev.logos.dimension.glacier.Glacier;
import dev.logos.lang.Element;
import dev.logos.lang.Category;
import dev.logos.lang.Node;
import dev.logos.runtime.Ctx;
import dev.logos.runtime.Interp;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 仅监听实际执行的火元素节点，不把编译、蓄力、未执行的分支当成施法。 */
@Mixin(value = Interp.class, remap = false)
abstract class GlacierFireSpellMixin {
    @Inject(method = "eval", at = @At("RETURN"))
    private static void logos_dimension$fire(Node node, Ctx context, CallbackInfoReturnable<Object> result) {
        // 火球、射线的伤害节点可能要命中后才执行；实际展开火焰形体时就应得到余温。
        if (result.getReturnValue() == Element.FIRE || node != null && node.kind == Node.Kind.CALL
                && node.rune.category == Category.FORM && node.element == Element.FIRE) Glacier.fireNode(context.inst());
    }
}
