package dev.logos.dimension.client.ultimate;

import dev.logos.dimension.ultimate.UltimateDef;
import dev.logos.dimension.ultimate.UltimatePayloads;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 占位的亮相（配服务端的 {@code StandInUltimate}），也是新写法（docs/ULTIMATES.md 第三节「亮相」）最小的用法：一镜到底，
 * 镜头从她腰前慢慢升到脸，同时绕到她右前方、稍稍拉开；画面四角轻轻压暗；交还前绕到主人那一边，从那里往外退回玩家视角。
 */
public final class StandInShow implements UltimateShow {
    /** 占位的亮相。 */
    public static final UltimateShow.Factory POSE = cast -> {
        float pose = cast.pose();
        UltimateFilm film = UltimateFilm.of(cast)
                .grade(0, pose, 8, .1f, .12f, 0xFFFFFF, 0, .5f)
                .take(s -> {
                    // 前六成从腰升到脸，同时慢慢绕到她右前方；交还前几刻起绕到主人那一边，从那里往外退回玩家视角
                    float rise = s.between(0, pose * .6f), settle = s.between(0, pose - UltimateDef.HANDOFF);
                    float back = s.between(pose - UltimateDef.HANDOFF - 6, pose);
                    Vec3 center = s.lerp(s.body(.45f), s.body(.85f), rise);
                    Vec3 look = s.lerp(s.body(.5f), s.body(.9f), rise);
                    float yaw = s.lerp(s.lerp(30, 70, settle), UltimateFilm.Shot.arc(70, s.home()), back);
                    return s.look(s.orbit(center, yaw, s.lerp(1.5f, 2.1f, settle) + back * .6f, 0), look, 0, 50);
                });
        return film.play() ? new StandInShow(film) : null;
    };

    private final UltimateFilm film;

    private StandInShow(UltimateFilm film) {
        this.film = film;
    }

    @Override
    public boolean tick(UltimatePayloads.Cast cast, int age) {
        return age < cast.length();
    }

    @Override
    public void end(UltimatePayloads.Cast cast, boolean interrupted) {
        if (interrupted) film.stop();
    }

    /** 测试用。 */
    public @Nullable UltimateFilm film() {
        return film;
    }
}
