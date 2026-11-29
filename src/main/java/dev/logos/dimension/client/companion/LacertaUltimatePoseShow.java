package dev.logos.dimension.client.companion;

import dev.logos.dimension.client.foxfire.FoxfireClient;
import dev.logos.dimension.client.ultimate.UltimateClient;
import dev.logos.dimension.client.ultimate.UltimateFilm;
import dev.logos.dimension.client.ultimate.UltimateShow;
import dev.logos.dimension.companion.LacertaCompanion;
import dev.logos.dimension.companion.LacertaUltimatePose;
import dev.logos.dimension.foxfire.FoxfireFlame;
import dev.logos.dimension.ultimate.UltimateDef;
import dev.logos.dimension.ultimate.UltimatePayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 拉塞塔奥义的亮相在客户端的画面（docs/LACERTA_COMPANION.md 第 22 节「亮相」）：一镜到底（{@link UltimateFilm#take}），
 * 配服务端的 {@link LacertaUltimatePose}。
 * <ul>
 *   <li>第一帧挑一边（右前、左前，都挡着就更靠侧面）：镜头和她之间别隔着敌人；</li>
 *   <li>镜头从她前方斜侧腰的高度起，随着双翼展开、剑竖起来慢慢升到脸和剑，稍稍退开把翅膀收进画面；</li>
 *   <li>她转身压低时镜头跟着沉到胸口，停在她蓄势的那一下；</li>
 *   <li>最后 {@link UltimateDef#HANDOFF} 刻绕到主人那一边，从那里往外退回玩家视角（不从她和翅膀上穿过去）。</li>
 * </ul>
 * 不切、不抖、不定格，没有速度线和模糊，只轻轻压暗、加一点暖色的暗角。
 * 世界里的龙炎（所有看得见她的人都看得到）：剑竖起来以后，龙炎从护手顺着剑身燃到剑尖，剑身发光变亮偏金（{@link #flare}），
 * 一直烧到她这一段奥义演完。
 */
public final class LacertaUltimatePoseShow implements UltimateShow {
    /** 龙炎从护手烧到剑尖用几刻。 */
    static final int BURN = 12;
    /** 镜头：起手、蓄势时在她哪个方位（度，0 在她和目标之间、90 在她右手边；在她左前方时取负），离她多远（格），视角。 */
    static final float YAW_FROM = 28, YAW_TO = 42, DIST_FROM = 2.3f, DIST_TO = 2.8f, FOV = 50;
    /** 镜头比看的那一点低多少（格）：稍稍仰拍。 */
    static final float LOW = .25f;
    /** 第一帧挑镜头在哪一边：右前、左前，都挡着就更靠侧面；挑镜头到她胸口之间挡着的生物最少的那一边。 */
    static final float[] SIDES = {35, -35, 60, -60};

    private final UltimatePayloads.Cast cast;
    private final @Nullable UltimateFilm film;
    private final RandomSource random;

    private LacertaUltimatePoseShow(UltimatePayloads.Cast cast) {
        this.cast = cast;
        this.random = RandomSource.create(cast.seed() ^ 0x5EA1L);
        UltimateFilm f = take(cast);
        this.film = f.play() ? f : null;
    }

    /** {@code CompanionStyle.LACERTA} 里放的：每次开演新开一个。不是本机下的令时也开（剑上的龙炎大家都看得见），只是不接管镜头。 */
    public static UltimateShow begin(UltimatePayloads.Cast cast) {
        return new LacertaUltimatePoseShow(cast);
    }

    static UltimateFilm take(UltimatePayloads.Cast cast) {
        float pose = cast.pose(), handoff = UltimateDef.HANDOFF;
        float[] side = {Float.NaN};
        return UltimateFilm.of(cast)
                .grade(0, pose, 8, .12f, .1f, 0xFFB070, .05f, .5f)
                .take(s -> {
                    // 她面前多半是敌人：第一帧挑一边，镜头和她之间别隔着谁，之后不变（一镜到底不换边）
                    if (Float.isNaN(side[0])) side[0] = clearest(s);
                    float sign = side[0] < 0 ? -1 : 1, wide = Math.abs(side[0]) > 45 ? 18 : 0;
                    // 剑举起来、翅膀展开时从腰升到脸和剑；转身压低时沉回胸口；交还前几刻绕到主人那一边往外退
                    float rise = s.between(0, LacertaUltimatePose.OVERHEAD + 8), lower = s.between(LacertaUltimatePose.LOWER, LacertaUltimatePose.SET);
                    float settle = s.between(0, pose - handoff), back = s.between(pose - handoff - 6, pose);
                    float high = Mth.lerp(rise, .45f, 1.0f), height = Mth.lerp(lower, high, .7f);
                    Vec3 center = s.body(height);
                    Vec3 look = s.body(Mth.lerp(lower, Mth.lerp(rise, .5f, 1.25f), .75f));
                    float from = sign * (YAW_FROM + wide), to = sign * (YAW_TO + wide);
                    float yaw = s.lerp(s.lerp(from, to, settle), UltimateFilm.Shot.arc(to, s.home()), back);
                    float dist = s.lerp(DIST_FROM, DIST_TO, settle) + back * .8f;
                    return s.look(s.orbit(center, yaw, dist, -LOW * (1 - back)), look, 0, FOV);
                });
    }

    /** 第一帧：在 {@link #SIDES} 里挑镜头到她胸口之间挡着的生物（她自己、本机玩家不算）最少的那一边，一样少就按先后。 */
    static float clearest(UltimateFilm.Shot s) {
        var level = Minecraft.getInstance().level;
        Entity her = s.performer(), me = Minecraft.getInstance().player;
        if (level == null) return SIDES[0];
        Vec3 chest = s.body(.6f);
        float best = SIDES[0];
        int fewest = Integer.MAX_VALUE;
        for (float yaw : SIDES) {
            Vec3 cam = s.orbit(chest, Math.signum(yaw) * (Math.abs(yaw) > 45 ? YAW_TO + 18 : YAW_TO), DIST_TO, 0);
            int n = 0;
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(cam, chest).inflate(1), e -> e != her && e != me))
                if (e.getBoundingBox().inflate(.3).clip(cam, chest).isPresent()) n++;
            if (n < fewest) {
                fewest = n;
                best = yaw;
            }
        }
        return best;
    }

    /**
     * 剑上的龙炎燃到几成（0–1）：亮相里剑举起来以后 {@link #BURN} 刻燃满；镜头交还以后她还在演这一段时一直是 1。没在演是 0。
     * 她的渲染器每帧按它把剑身的发光调亮、偏金。
     */
    public static float flare(LacertaCompanion c, float partialTick) {
        float age = c.sealAge(LacertaUltimatePose.CLIP, partialTick);
        if (age >= 0) return Mth.clamp((age - LacertaUltimatePose.IGNITE) / BURN, 0, 1);
        return UltimateClient.show(c.getId()) != null ? 1 : 0;
    }

    @Override
    public boolean tick(UltimatePayloads.Cast cast, int age) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(cast.performer()) instanceof LacertaCompanion c) burn(c, age);
        return age < cast.pose();
    }

    /** 龙炎顺着剑身往上烧：烧到的那一段冒火舌和熔金火星，烧到的最前面一团更亮。 */
    private void burn(LacertaCompanion c, int age) {
        if (age < LacertaUltimatePose.IGNITE) return;
        Vec3[] blade = CrimsonOnBone.blade(c.getId());
        if (blade == null) return;
        Vec3 hilt = blade[0], tip = blade[1], along = tip.subtract(hilt);
        float lit = Mth.clamp((age - LacertaUltimatePose.IGNITE + 1f) / BURN, 0, 1);
        // 贴着剑身的一层小火舌（几乎不飘，留在剑上），偶尔一股往上窜
        for (int i = 0; i < 3; i++) {
            Vec3 at = hilt.add(along.scale(.12 + (lit - .12) * random.nextFloat())).add(jitter(.03));
            FoxfireClient.ember(FoxfireFlame.DRAGON, false, at, jitter(.008).add(0, .012, 0), 3 + random.nextInt(2), .09f + random.nextFloat() * .05f);
        }
        if (random.nextFloat() < .35f) {
            Vec3 at = hilt.add(along.scale(lit * random.nextFloat()));
            FoxfireClient.jet(FoxfireFlame.DRAGON, at, new Vec3(0, .04, 0).add(jitter(.01)), 4, .12f);
        }
        if (lit < 1) {
            Vec3 front = hilt.add(along.scale(lit));
            FoxfireClient.ember(FoxfireFlame.DRAGON, false, front, Vec3.ZERO, 4, .2f);
        }
        if (random.nextFloat() < .6f) {
            Vec3 at = hilt.add(along.scale(lit * random.nextFloat()));
            FoxfireClient.ember(FoxfireFlame.DRAGON, true, at, jitter(.05).add(0, .08, 0), 10 + random.nextInt(6), .05f + random.nextFloat() * .03f);
        }
    }

    private Vec3 jitter(double r) {
        return new Vec3((random.nextDouble() - .5) * 2 * r, (random.nextDouble() - .5) * 2 * r, (random.nextDouble() - .5) * 2 * r);
    }

    @Override
    public void end(UltimatePayloads.Cast cast, boolean interrupted) {
        if (interrupted && film != null) film.stop();
    }

    /** 测试用：这一次的镜头（不是本机下的令时是 null）。 */
    public @Nullable UltimateFilm film() {
        return film;
    }
}
