package dev.logos.dimension.companion;

import dev.logos.dimension.foxfire.FoxfireFlame;
import dev.logos.dimension.ultimate.PosedUltimate;
import dev.logos.dimension.ultimate.UltimateCast;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 白梅奥义「狐嫁入 · 水镜形代断」的亮相（docs/SHIRAUME_COMPANION.md 第 11 节，docs/ULTIMATES.md 第三节「亮相」）：
 * 居合的架势。开演时一下子转向目标（太远就先化作狐火闪过去），右手横过身前握住左腰的刀柄，重心压低、右脚在前，九尾炸开成扇面；
 * 第 {@link #IGNITE} 刻流火在腰间凝出来，刀身上燃着淡粉狐火，一直燃到镜头交还。停在拔刀前一刻。
 *
 * <p>动作是她动画文件里的 {@code ult_iai}（tools/shiraume_ultimate_pose.py 解出来的），这里只按时刻凝刀、放粒子和声音、按住朝向。
 * 镜头在客户端的 {@code ShiraumeUltimatePoseShow}。亮相以后接 {@link ShiraumeUltimate#posed()}：从腰间拔刀上撩、收刀、因果斩落下。
 */
public final class ShiraumeUltimatePose implements PosedUltimate.Posing {
    /** 亮相几刻（3 秒，含最后 16 刻交还镜头）。 */
    public static final int POSE = 60;
    /** 第几刻右手握到刀柄、流火在腰间凝出来（动作 0.4 秒）；第几刻沉到底（动作 0.9 秒）。 */
    public static final int IGNITE = 8, SETTLED = 18;
    /** 亮相的动作（她动画文件里的名字）。 */
    public static final String ANIMATION = "ult_iai";

    @Override
    public void start(UltimateCast cast) {
        if (!(cast.companion() instanceof ShiraumeCompanion c) || !(c.level() instanceof ServerLevel level)) return;
        ShiraumeUltimate.prepare(cast, c);
        c.setMove(ANIMATION + "|" + level.getGameTime() + "|1.0|false");
    }

    @Override
    public void tick(UltimateCast cast, int t) {
        if (!(cast.companion() instanceof ShiraumeCompanion c)) return;
        ServerLevel level = cast.level();
        LivingEntity target = cast.target();
        c.getNavigation().stop();
        c.setDeltaMovement(0, c.getDeltaMovement().y, 0);
        ShiraumeUltimate.hold(c, target != null ? target.position() : cast.aim());
        Vec3 feet = c.position(), forward = ShiraumeUltimate.forward(c);
        double height = c.getBbHeight();
        if (t == 0) sound(level, feet, SoundEvents.AMETHYST_BLOCK_CHIME, .6f, 1.4f);
        // 尾巴炸开时身后飘起几片樱瓣（在她身后，不挡镜头）
        if (t >= 2 && t < SETTLED && t % 3 == 0) {
            Vec3 back = feet.add(forward.scale(-.45)).add(0, height * .5, 0);
            level.sendParticles(ParticleTypes.CHERRY_LEAVES, back.x, back.y, back.z, 2, .5, .3, .3, .02);
        }
        if (t == IGNITE) {
            c.setBladeShown(true);
            Vec3 hilt = sheath(feet, forward, height, 0);
            sound(level, hilt, SoundEvents.FIRECHARGE_USE, .45f, 1.6f);
            sound(level, hilt, SoundEvents.AMETHYST_BLOCK_RESONATE, .7f, 1.4f);
        }
        // 刀身上燃着淡粉狐火：从刀柄往刀尖燃过去，之后一直燃着
        if (t >= IGNITE) {
            var r = c.getRandom();
            float reach = Math.min(1, (t - IGNITE + 1) / (float) CompanionBlade.MANIFEST);
            var core = new DustParticleOptions(FoxfireFlame.SHIRAUME.core, .75f);
            var bright = new DustParticleOptions(FoxfireFlame.SHIRAUME.bright, .5f);
            for (int i = 0; i < 2; i++) {
                Vec3 p = sheath(feet, forward, height, r.nextDouble() * reach);
                level.sendParticles(i == 0 ? core : bright, p.x, p.y + .04, p.z, 1, .03, .03, .03, 0);
            }
        }
        if (t == SETTLED) sound(level, feet, SoundEvents.ARMOR_EQUIP_IRON.value(), .45f, 1.8f);
        // 拔刀前一刻：一声低低的小鼓
        if (t == POSE - 8) sound(level, feet, SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 1, .5f);
    }

    /**
     * 腰间那把流火上的一点（{@code along} 0 是刀柄、1 是刀尖）：刀柄在左胯前，刀身贴着左胯往后斜下，同动作 {@code ult_iai}。
     * 客户端的镜头也看这里。
     */
    public static Vec3 sheath(Vec3 feet, Vec3 forward, double height, double along) {
        Vec3 left = new Vec3(forward.z, 0, -forward.x);
        Vec3 hilt = feet.add(0, height * .44, 0).add(left.scale(.16)).add(forward.scale(.14));
        Vec3 tip = hilt.add(forward.scale(-.78)).add(left.scale(.24)).add(0, -.28, 0);
        return hilt.lerp(tip, along);
    }

    private static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.NEUTRAL, volume, pitch);
    }
}
