package dev.logos.dimension.client.ultimate;

import dev.logos.dimension.ultimate.UltimatePayloads;
import org.jspecify.annotations.Nullable;

/**
 * 配服务端的 {@code PosedUltimate}（docs/ULTIMATES.md 第三节「亮相」）：亮相的画面（一镜到底，{@link UltimateFilm#take}）演到
 * {@code cast.pose()} 刻，之后把她原来的画面接上，刻数减去亮相、看到的 {@code Cast} 也挪过：长度、出手的刻都从镜头交还那一刻算，
 * 亮相是 0（它自己的旧过场不会再放），不是缩短版。她原来画面里世界里的特效照旧，跟着演的人走。
 */
public final class PosedShow implements UltimateShow {
    private final @Nullable UltimateShow pose;
    private final UltimateShow.Factory actionFactory;
    private UltimatePayloads.@Nullable Cast shifted;
    private @Nullable UltimateShow action;
    private boolean started;

    private PosedShow(@Nullable UltimateShow pose, UltimateShow.Factory actionFactory) {
        this.pose = pose;
        this.actionFactory = actionFactory;
    }

    /** 亮相的画面是 {@code pose}，之后接 {@code action}（她原来的画面）。 */
    public static UltimateShow.Factory of(UltimateShow.Factory pose, UltimateShow.Factory action) {
        return cast -> new PosedShow(pose.begin(cast), action);
    }

    /** 亮相以后那一段看到的 {@code Cast}。 */
    static UltimatePayloads.Cast after(UltimatePayloads.Cast c) {
        int p = c.pose();
        return new UltimatePayloads.Cast(c.performer(), c.owner(), c.key(), c.target(), c.aim(), c.stage(), c.finisher(), false, 0, c.members(),
                c.seed(), Math.max(1, c.length() - p), Math.max(0, c.impact() - p));
    }

    @Override
    public boolean tick(UltimatePayloads.Cast cast, int age) {
        int p = cast.pose();
        if (age < p) {
            if (pose != null) pose.tick(cast, age);
            return true;
        }
        if (!started) {
            started = true;
            if (pose != null) pose.end(cast, false);
            shifted = after(cast);
            action = actionFactory.begin(shifted);
        }
        return action != null && shifted != null ? action.tick(shifted, age - p) : age < cast.length();
    }

    @Override
    public void frame(UltimatePayloads.Cast cast, float age) {
        if (!started) {
            if (pose != null) pose.frame(cast, age);
        } else if (action != null && shifted != null) action.frame(shifted, age - cast.pose());
    }

    @Override
    public void screen(UltimatePayloads.Cast cast, float age) {
        if (!started && pose != null) pose.screen(cast, age);
    }

    @Override
    public void end(UltimatePayloads.Cast cast, boolean interrupted) {
        if (!started) {
            if (pose != null) pose.end(cast, interrupted);
        } else if (action != null && shifted != null) action.end(shifted, interrupted);
    }
}
