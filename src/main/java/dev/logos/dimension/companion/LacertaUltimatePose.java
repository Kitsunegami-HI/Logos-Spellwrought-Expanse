package dev.logos.dimension.companion;

import dev.logos.dimension.ultimate.PosedUltimate;
import dev.logos.dimension.ultimate.UltimateCast;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 拉塞塔奥义的亮相（docs/LACERTA_COMPANION.md 第 22 节「亮相」，docs/ULTIMATES.md 第三节）：终末地式的一个姿势，{@link #POSE} 刻。
 * <ol>
 *   <li>第 0 刻一下子转向目标，剑在手上凝出来；双翼慢慢展开，炽焰长剑往上举；</li>
 *   <li>第 22 刻剑竖在右肩前、剑尖朝天，龙炎顺着剑身从护手燃到剑尖（客户端画）；</li>
 *   <li>第 36 刻起转身、压低重心、剑锋前指，第 48 刻定住：冲出去前的那一下；</li>
 *   <li>最后 16 刻她蓄着势不动，镜头绕到主人那一边交还；交还的那一刻她原来那一段（{@link LacertaUltimate}）从冲阵开始。</li>
 * </ol>
 * 动作是她动画文件里的 {@code ultimate_pose}（tools/lacerta_ultimate_pose.py 用已有的几段取样拼的），放在契印的那个控制器上：
 * 盖在所有动画上面，播完自己停，亮相里被打断也不会卡在这个姿势。不打人、不挪位置（镜头按开演时她站的地方摆）。
 */
public final class LacertaUltimatePose implements PosedUltimate.Posing {
    /** 亮相几刻。 */
    public static final int POSE = 64;
    /** 动画名；剑举起来、龙炎燃起、开始转身、定住在第几刻（动画里的 1.10、1.75、2.40 秒附近）。 */
    public static final String CLIP = "ultimate_pose";
    public static final int OVERHEAD = 22, IGNITE = 22, LOWER = 36, SET = 48;

    @Override
    public void start(UltimateCast cast) {
        if (!(cast.companion() instanceof LacertaCompanion c)) return;
        ServerLevel level = cast.level();
        if (c.isDragonForm()) c.dragon.revert(level, cast.owner());
        c.rest.rise(level, true);
        c.flight.land();
        c.blade.drop();
        c.seal.stopBreath(level);
        c.setSitting(false);
        c.getNavigation().stop();
        c.setDeltaMovement(Vec3.ZERO);
        face(c, aim(cast));
        c.setSwordShown(true);
        c.mood.play("face_battle", POSE + 2);
        c.playSeal(CLIP, 0, POSE + 2, 0);
    }

    @Override
    public void tick(UltimateCast cast, int t) {
        if (!(cast.companion() instanceof LacertaCompanion c)) return;
        ServerLevel level = cast.level();
        c.getNavigation().stop();
        Vec3 v = c.getDeltaMovement();
        c.setDeltaMovement(0, Math.min(0, v.y), 0);
        // 看向控制会把她慢慢拧回主人那边：每刻按住开演时的朝向
        c.setYRot(yaw);
        c.yBodyRot = yaw;
        c.yBodyRotO = yaw;
        c.setYHeadRot(yaw);
        c.yHeadRotO = yaw;
        Vec3 at = c.position();
        if (t == 4 || t == 13) sound(level, at, SoundEvents.ENDER_DRAGON_FLAP, .45f, 1.35f);
        if (t == 10) sound(level, at, SoundEvents.ARMOR_EQUIP_NETHERITE.value(), .6f, 1.1f);
        if (t == IGNITE) {
            sound(level, at, SoundEvents.FIRECHARGE_USE, .6f, .8f);
            sound(level, at, SoundEvents.BLAZE_SHOOT, .35f, .7f);
        }
        if (t == LOWER) sound(level, at, SoundEvents.ENDER_DRAGON_FLAP, .55f, 1.1f);
        if (t == SET) sound(level, at, SoundEvents.ENDER_DRAGON_GROWL, .22f, 1.7f);
    }

    private float yaw;

    /** 一下子转向 {@code at}（亮相里不再转身）。 */
    private void face(LivingEntity c, Vec3 at) {
        Vec3 d = at.subtract(c.position());
        yaw = d.horizontalDistanceSqr() < 1e-4 ? c.getYRot() : (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90;
        c.setYRot(yaw);
        c.yBodyRot = yaw;
        c.yBodyRotO = yaw;
        c.setYHeadRot(yaw);
        c.yHeadRotO = yaw;
    }

    private static Vec3 aim(UltimateCast cast) {
        LivingEntity t = cast.target();
        return t != null ? t.position() : cast.aim();
    }

    private static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.NEUTRAL, volume, pitch);
    }
}
