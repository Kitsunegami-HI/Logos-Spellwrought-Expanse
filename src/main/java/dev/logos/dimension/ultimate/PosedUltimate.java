package dev.logos.dimension.ultimate;

import org.jspecify.annotations.Nullable;

/**
 * 新写法最省事的做法（docs/ULTIMATES.md 第三节「亮相」）：前面接一段亮相，后面原样演她已有的那一段（出手、特效、伤害、馈赠都沿用）。
 * 前 {@code pose} 刻由 {@link Posing} 摆姿势，之后把刻数减去 {@code pose} 交给 {@code action}：它的第 0 刻就是镜头交还的那一刻，
 * 它的 {@code impact()} 往后挪 {@code pose} 刻。
 *
 * <p>{@code action} 里要用传进来的 {@code t}，不要用 {@code cast.age()}（那是从亮相算起的）。它看到的 {@code cast.condensed()} 总是 false。
 *
 * @param pose   亮相几刻（{@link UltimateDef#HANDOFF}–{@link UltimateDef#MAX_POSE}）
 * @param posing 亮相里每刻做什么：摆动作、转向、手上的光
 * @param action 亮相以后在玩家视角里演的那一段
 */
public record PosedUltimate(int pose, Posing posing, UltimateScript action) implements UltimateScript {
    /** 亮相里的这几刻。 */
    public interface Posing {
        /** 开演（第 0 刻之前）：一下子转向目标、换表情、拿出武器。亮相里她别再转身，镜头是按开演时的朝向摆的。 */
        default void start(UltimateCast cast) {}

        /** 第 {@code t} 刻（0 到 {@code pose - 1}）。 */
        void tick(UltimateCast cast, int t);
    }

    public PosedUltimate {
        if (pose <= 0) throw new IllegalArgumentException("亮相要有几刻");
    }

    @Override
    public int length() {
        return pose + action.length();
    }

    @Override
    public int impact() {
        return pose + action.impact();
    }

    @Override
    public void start(UltimateCast cast) {
        posing.start(cast);
    }

    @Override
    public void tick(UltimateCast cast, int t) {
        if (t < pose) {
            posing.tick(cast, t);
            return;
        }
        if (t == pose) action.start(cast);
        action.tick(cast, t - pose);
    }

    @Override
    public void end(UltimateCast cast, boolean interrupted) {
        // 亮相里被打断时后面那一段还没开始，不用收
        if (cast.age() > pose) action.end(cast, interrupted);
    }

    @Override
    public @Nullable RelayGift gift(UltimateCast cast) {
        return action.gift(cast);
    }
}
