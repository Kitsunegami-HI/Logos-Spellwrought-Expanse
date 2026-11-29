package dev.logos.dimension.companion;

import dev.logos.dimension.ultimate.PosedUltimate;
import dev.logos.dimension.ultimate.UltimateCast;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 琥珀奥义的亮相（docs/KOHAKU_COMPANION.md 第 20 节；docs/ULTIMATES.md 第三节「亮相」）：终末地式的一个姿势，{@link #POSE} 刻，一镜到底。
 * <ol>
 *   <li>长杖举到胸前，左手掌心朝上，指尖凝出一小块琥珀（第 {@link #CONDENSE}–{@link #FORMED} 刻）；</li>
 *   <li>轻轻往上一抛（第 {@link #TOSS} 刻），抬头看着它转着飞起来，落回来接住（第 {@link #CATCH} 刻）；</li>
 *   <li>慵懒地一笑，长杖放回身侧拄着，左手把琥珀托到下巴前、竖起一指（{@link #POISED}–{@link #SETTLED} 刻）——停在指尖要弹出去的那一下，
 *       镜头这时才开始交还。</li>
 * </ol>
 * 动作是她动画文件里的 {@code ult_pose}（tools/kohaku_ultimate_pose.py），播完停在最后一帧，和后面那一段开头的 {@code cutin} 接得上；
 * 琥珀是特效（客户端 {@code KohakuUltimateFx}），按这里的时刻画。开演时一下子转向目标，之后每刻按住朝向（镜头按开演时的朝向摆）。
 * 不打人、不位移；后面那一段（{@link KohakuUltimate#AFTER_POSE}）在玩家视角里弹出琥珀、炸开星辰花。
 */
public final class KohakuUltimatePose implements PosedUltimate.Posing {
    /** 亮相几刻（3 秒，和 {@code ult_pose} 一样长）。 */
    public static final int POSE = 60;
    /** 琥珀凝出来的那几刻：光点往指尖聚（{@code CONDENSE}–{@code FORMED}）。 */
    public static final int CONDENSE = 3, FORMED = 12;
    /** 抛起、接住（和 {@code ult_pose} 里左手往上一扬、往下一沉对齐：0.7 秒、1.3 秒）。 */
    public static final int TOSS = 14, CATCH = 26;
    /** 托到下巴前、竖起一指：从这一刻起（1.5 秒）到 {@link #SETTLED}（1.9 秒）抬上去，之后停着，镜头再开始交还。 */
    public static final int POISED = 30, SETTLED = 38;

    @Override
    public void start(UltimateCast cast) {
        if (!(cast.companion() instanceof KohakuCompanion k)) return;
        // 坐着、趴着打盹的时候被叫起来：直接站起来（同来了敌人）
        k.life.rise(cast.level(), cast.level().getGameTime(), true);
        k.magic.cancel();
        k.moves.cancel();
        k.mood.cut();
        // 表情用整身姿势那一层摆着：当成小动作播的话长杖会收起来
        k.mood.pose("face_focus");
        k.getNavigation().stop();
        KohakuUltimate.face(k, target(cast));
        k.setMove("ult_pose|" + cast.level().getGameTime() + "|1|false");
        sound(cast.level(), k.position(), SoundEvents.AMETHYST_BLOCK_CHIME, .8f, 1.6f);
    }

    @Override
    public void tick(UltimateCast cast, int t) {
        if (!(cast.companion() instanceof KohakuCompanion k)) return;
        ServerLevel level = cast.level();
        Vec3 at = target(cast);
        k.getNavigation().stop();
        k.getLookControl().setLookAt(at.x, at.y + 1.2, at.z, 360, 360);
        KohakuUltimate.face(k, at);
        if (t == CONDENSE + 2) sound(level, k.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, .6f, 1.7f);
        if (t == TOSS) sound(level, k.position(), SoundEvents.AMETHYST_BLOCK_STEP, .7f, 1.8f);
        if (t == CATCH) {
            sound(level, k.position(), SoundEvents.AMETHYST_CLUSTER_HIT, .6f, 1.6f);
            // 接住了：慵懒地一笑
            k.mood.pose("face_smug");
        }
        if (t == SETTLED) sound(level, k.position(), SoundEvents.AMETHYST_BLOCK_CHIME, .6f, 1.9f);
    }

    private static Vec3 target(UltimateCast cast) {
        LivingEntity t = cast.target();
        return t != null ? t.position() : cast.aim();
    }

    private static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.NEUTRAL, volume, pitch);
    }
}
