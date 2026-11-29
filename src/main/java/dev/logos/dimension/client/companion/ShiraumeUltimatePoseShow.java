package dev.logos.dimension.client.companion;

import dev.logos.dimension.client.ultimate.UltimateFilm;
import dev.logos.dimension.client.ultimate.UltimateShow;
import dev.logos.dimension.companion.ShiraumeUltimatePose;
import dev.logos.dimension.ultimate.UltimateDef;
import dev.logos.dimension.ultimate.UltimatePayloads;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 白梅奥义的亮相画面（docs/SHIRAUME_COMPANION.md 第 11 节，docs/ULTIMATES.md 第三节「亮相」）：一镜到底。
 * 镜头贴着她左前方、腰那么高，先看腰间那把刀（第 8 刻流火在那里凝出来、燃起淡粉狐火），一边慢慢升到她胸口、一边往她正前方绕、拉开；
 * 停在她压低重心、拔刀前一刻的半身（腰间的刀和脸都在画里）；最后 16 刻绕到主人那一边，从那里往外退回玩家视角。画面四角轻轻压暗。
 * 不切镜、不抖、不定格，没有速度线、模糊、擦镜和冲击帧。
 */
public final class ShiraumeUltimatePoseShow implements UltimateShow {
    /** 镜头：起点在她左前方几度、离刀多远；停下时在几度、离胸口多远；交还时再退开多远；停下时看她身上多高（0.5 腰、0.9 脸）。 */
    static final float YAW_FROM = -55, YAW_TO = -24, NEAR = 1.3f, FAR = 2.05f, BACK = .7f, HOLD = .72f;

    private final UltimateFilm film;

    private ShiraumeUltimatePoseShow(UltimateFilm film) {
        this.film = film;
    }

    /** 开演：不是本机玩家下的令时没有画面（别人照常看世界里的她摆姿势）。 */
    public static @Nullable UltimateShow begin(UltimatePayloads.Cast cast) {
        float pose = cast.pose();
        float handoff = pose - UltimateDef.HANDOFF;
        UltimateFilm film = UltimateFilm.of(cast)
                .grade(0, pose, 8, .12f, .1f, 0xFFFFFF, 0, .5f)
                .take(s -> {
                    // 前段从腰间的刀升到胸口；同时从左前方绕向正前方、拉开；交还前绕到主人那一边，从那里往外退
                    float rise = s.between(6, pose * .6f), settle = s.between(0, handoff);
                    float back = s.between(handoff - 6, pose);
                    Entity her = s.performer();
                    double height = her == null ? 1.5 : her.getBbHeight();
                    Vec3 hilt = ShiraumeUltimatePose.sheath(s.feet(), s.facing(), height, .3);
                    Vec3 center = s.lerp(hilt, s.body(HOLD), rise);
                    Vec3 look = s.lerp(ShiraumeUltimatePose.sheath(s.feet(), s.facing(), height, .2), s.body(HOLD + .02f), rise);
                    float yaw = s.lerp(s.lerp(YAW_FROM, YAW_TO, settle), UltimateFilm.Shot.arc(YAW_TO, s.home()), back);
                    return s.look(s.orbit(center, yaw, s.lerp(NEAR, FAR, settle) + back * BACK, .05f * rise), look, 0, s.lerp(44, 48, settle));
                });
        return film.play() ? new ShiraumeUltimatePoseShow(film) : null;
    }

    @Override
    public boolean tick(UltimatePayloads.Cast cast, int age) {
        return age < cast.pose();
    }

    @Override
    public void end(UltimatePayloads.Cast cast, boolean interrupted) {
        if (interrupted) film.stop();
    }

    /** 测试用。 */
    public UltimateFilm film() {
        return film;
    }
}
