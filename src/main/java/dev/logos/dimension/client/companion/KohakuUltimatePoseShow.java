package dev.logos.dimension.client.companion;

import dev.logos.dimension.client.ultimate.UltimateFilm;
import dev.logos.dimension.client.ultimate.UltimateShow;
import dev.logos.dimension.companion.KohakuUltimatePose;
import dev.logos.dimension.ultimate.UltimateDef;
import dev.logos.dimension.ultimate.UltimatePayloads;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 琥珀奥义亮相的画面（docs/KOHAKU_COMPANION.md 第 20 节；docs/ULTIMATES.md 第三节「亮相」）：一镜到底，60 刻。
 * <ul>
 *   <li>镜头从她左前方、腰的高度起，慢慢升到脸，同时往左前方再绕开一点、退一点（洛茜那样从腰升到脸）；</li>
 *   <li>她抛起琥珀时，看的那一点跟着往上抬一下，接住时回来；</li>
 *   <li>最后停在她托着琥珀、竖起一指的那一下；交还前几刻绕到主人那一边（{@code home}），从那里往外退回玩家视角。</li>
 * </ul>
 * 只轻轻压暗、带一点暖色的暗角；不切镜、不抖、不定格，没有速度线、模糊、擦镜、冲击帧。
 * 指尖的那一小块琥珀所有看得见她的人都看得到（{@link KohakuUltimateFx#startPose}）；镜头只接管下令的玩家。
 */
public final class KohakuUltimatePoseShow implements UltimateShow {
    private final @Nullable UltimateFilm film;

    private KohakuUltimatePoseShow(@Nullable UltimateFilm film) {
        this.film = film;
    }

    /** {@code PosedShow.of} 的亮相那一半。 */
    public static @Nullable UltimateShow begin(UltimatePayloads.Cast cast) {
        KohakuUltimateShow.face(cast);
        KohakuUltimateFx.startPose(cast);
        UltimateFilm film = film(cast);
        return new KohakuUltimatePoseShow(film.play() ? film : null);
    }

    /** 一镜到底。 */
    static UltimateFilm film(UltimatePayloads.Cast cast) {
        float pose = cast.pose();
        float handoff = pose - UltimateDef.HANDOFF;
        return UltimateFilm.of(cast)
                .grade(0, pose, 8, .1f, .14f, KohakuUltimateFx.AMBER, .06f, .5f)
                .take(s -> {
                    // 前六成从腰升到脸，同时慢慢往她左前方绕开、退一点；交还前几刻起绕到主人那一边，从那里往外退回玩家视角
                    float rise = s.between(0, pose * .6f), settle = s.between(0, handoff);
                    float back = s.between(handoff - 6, pose);
                    // 抛起时看的那一点往上抬一下，接住时回来
                    float lift = s.between(KohakuUltimatePose.TOSS - 2, (KohakuUltimatePose.TOSS + KohakuUltimatePose.CATCH) / 2f)
                            - s.between((KohakuUltimatePose.TOSS + KohakuUltimatePose.CATCH) / 2f, KohakuUltimatePose.CATCH + 3);
                    Vec3 center = s.lerp(s.body(.45f), s.body(.8f), rise);
                    Vec3 look = s.lerp(s.body(.52f), s.body(.86f), rise).add(0, .3 * lift, 0);
                    float yaw = s.lerp(s.lerp(-18, -40, settle), UltimateFilm.Shot.arc(-40, s.home()), back);
                    return s.look(s.orbit(center, yaw, s.lerp(1.55f, 2.05f, settle) + back * .6f, 0), look, 0, s.lerp(50, 46, settle));
                });
    }

    /** 测试用。 */
    public @Nullable UltimateFilm film() {
        return film;
    }

    @Override
    public boolean tick(UltimatePayloads.Cast cast, int age) {
        KohakuUltimateShow.face(cast);
        return age < cast.pose();
    }

    @Override
    public void end(UltimatePayloads.Cast cast, boolean interrupted) {
        if (!interrupted) return;
        if (film != null) film.stop();
        KohakuUltimateFx.stop(cast.performer());
    }
}
