package dev.logos.dimension.ultimate;

import dev.logos.dimension.companion.CompanionEntity;
import net.minecraft.util.Mth;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 占位的奥义，也是新写法（docs/ULTIMATES.md 第三节「亮相」）最小的样子：亮相 {@link #POSE} 刻——开演时一下子转向目标，站定不动；
 * 镜头交还以后第 {@link #IMPACT} 刻在玩家视角里打一下（她的攻击 × {@link #SCALE}，再乘连携倍率），冒一团横扫和光点。
 * 现在只有测试用它（{@link Ultimates#standIns}），客户端配 {@code StandInShow#POSE}。
 */
public final class StandInUltimate implements UltimateScript {
    static final int POSE = 50, IMPACT = POSE + 4, LENGTH = POSE + 20;
    static final float SCALE = 4;

    @Override
    public int length() {
        return LENGTH;
    }

    @Override
    public int impact() {
        return IMPACT;
    }

    @Override
    public int pose() {
        return POSE;
    }

    @Override
    public void start(UltimateCast cast) {
        CompanionEntity c = cast.companion();
        if (c != null) face(c, cast.target() != null ? cast.target().position() : cast.aim());
    }

    /** 一下子转向 {@code at}（身子、头一起）：亮相的镜头按开演时的朝向摆，亮相里别再转。 */
    static void face(LivingEntity c, Vec3 at) {
        Vec3 d = at.subtract(c.position());
        if (d.x * d.x + d.z * d.z < 1e-4) return;
        float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90;
        c.setYRot(yaw);
        c.yBodyRot = yaw;
        c.yBodyRotO = yaw;
        c.setYHeadRot(yaw);
        c.yHeadRotO = yaw;
    }

    @Override
    public void tick(UltimateCast cast, int t) {
        CompanionEntity c = cast.companion();
        LivingEntity target = cast.target();
        if (c != null) {
            // 每刻都按住朝向：她的看向控制会把头、身子慢慢拧回主人那边
            c.getNavigation().stop();
            Vec3 to = target != null ? target.position() : cast.aim();
            c.getLookControl().setLookAt(to.x, to.y + 1.2, to.z, 360, 360);
            face(c, to);
        }
        if (t != IMPACT) return;
        Vec3 at = target != null ? target.position().add(0, target.getBbHeight() / 2, 0) : cast.aim().add(0, .5, 0);
        var level = cast.level();
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, at.x, at.y, at.z, 3, .4, .3, .4, 0);
        level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 24, .2, .2, .2, .25);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.NEUTRAL, 1, .8f);
        if (target != null && c != null) cast.hit(target, c.attack() * SCALE);
    }
}
