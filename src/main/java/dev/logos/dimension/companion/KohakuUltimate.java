package dev.logos.dimension.companion;

import dev.logos.dimension.camera.CameraPoint;
import dev.logos.dimension.item.LogosNatureBridge;
import dev.logos.dimension.screenfx.ScreenEffects;
import dev.logos.dimension.screenfx.ScreenFlash;
import dev.logos.dimension.ultimate.RelayGift;
import dev.logos.dimension.ultimate.UltimateCast;
import dev.logos.dimension.ultimate.UltimateChain;
import dev.logos.dimension.ultimate.UltimateDef;
import dev.logos.dimension.ultimate.UltimateHit;
import dev.logos.dimension.ultimate.UltimateScript;
import dev.logos.lang.Element;
import dev.logos.runtime.Effects;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import org.jspecify.annotations.Nullable;

/**
 * 琥珀的奥义「星辰花炼成 · 凝时琥珀」（docs/KOHAKU_COMPANION.md 第 20 节；分镜稿 {@code kohaku_ult_storyboard.md}）。
 * 服务端这一半：她的动作、声音、世界里的粒子、出手那一拍的伤害、凝时、冲击帧，以及交给下一位的「炼金回流」。
 * 画面（分镜运镜、画面凝进琥珀、碎镜、星辰花）在客户端的 {@code KohakuUltimateShow}，按同一张 {@link Beats} 走。
 *
 * <p>完整版八镜 106 刻：举杖吟唱 → 敌群凝时 → 画面坍缩凝进琥珀 → 急拉成掌中琥珀 → 指尖轻弹 → 全屏碎镜 → 星辰花爆破（出手，第 75 刻）→ 碎晶擦镜。
 * 缩短版 42 刻：凝时一瞬 → 掌中琥珀 → 轻弹 → 碎镜 → 爆破（第 26 刻）→ 擦镜。两版的伤害和馈赠一样。
 */
public final class KohakuUltimate implements UltimateScript {
    /**
     * 一版的节拍（刻）：开演以后第几刻进哪一镜。
     *
     * @param length   一共多少刻
     * @param impact   出手：星辰花炸开、结算伤害和凝时、交出馈赠
     * @param stop     切到敌群、时间停住（反色、色散、波纹，这时抓下那一帧画面）
     * @param collapse 画面坍缩进琥珀
     * @param palm     急拉：琥珀悬在她手边
     * @param flick    极近的特写
     * @param touch    指尖碰到晶面（星芒、裂纹）
     * @param shatter  全屏碎镜
     * @param wipe     碎晶擦镜
     * @param chant    有没有起手的举杖吟唱（缩短版没有，第 0 刻就是凝时）
     */
    public record Beats(int length, int impact, int stop, int collapse, int palm, int flick, int touch, int shatter, int wipe, boolean chant) {
        /** 抓那一帧画面的时刻：切到敌群以后稍等一下（第一帧可能还是上一镜）。 */
        public float capture() {
            return stop + 1.5f;
        }
    }

    /** 完整版（分镜稿的八镜；旧的整段过场用，现在不放，留着）。 */
    public static final Beats FULL = new Beats(106, 75, 14, 27, 43, 55, 58, 65, 91, true);
    /** 缩短版（旧写法连携里第二位起；现在不放，留着）：留凝时、掌中琥珀、轻弹碎镜和爆破，再擦镜。 */
    public static final Beats CONDENSED = new Beats(42, 26, 0, 6, 10, 16, 17, 22, 32, false);
    /**
     * 亮相以后在玩家视角里演的那一段（{@link KohakuUltimatePose} 接在它前面）：亮相停在她左手指尖托着琥珀、要弹出去的那一下，
     * 所以一开始就是那个样子（{@code cutin}）。交还的那一刻敌群脚下转开凝时的大阵，第 6 刻指尖一弹，第 9 刻琥珀碎开、
     * 一道琥珀色的光飞向阵心，第 12 刻星辰花炸开（伤害、凝时、交出馈赠），第 22 刻她得意地收手。
     * 旧的两版是给整段过场排的拍子（坍缩、碎镜都是全屏后期），在玩家视角里会空等三秒多，所以另排了这一版。
     */
    public static final Beats AFTER_POSE = new Beats(34, 12, 0, 0, 0, 0, 6, 9, 22, false);
    /** 炼成阵的半径（格）：阵里的都挨打。 */
    public static final double RADIUS = 7.5;
    /** 普通敌怪凝时多久（3.5 秒）；Boss 改成同样久的缓慢 IV。 */
    public static final int SEAL_TICKS = 70;
    /** 每只的基础奥秘伤害；Logos 再乘她的法术强度，框架再乘连携倍率和馈赠。 */
    public static final float DAMAGE = 24;
    /** 炼金回流：返还主人这一次实际花掉的魔力的几成。 */
    public static final double REFLUX = .4;

    private final Beats beats;
    private @Nullable Reflux gift;
    private final List<LivingEntity> sealed = new ArrayList<>();
    private int struck;

    private KohakuUltimate(Beats beats) {
        this.beats = beats;
    }

    /** 完整版。 */
    public static KohakuUltimate full() {
        return new KohakuUltimate(FULL);
    }

    /** 缩短版。 */
    public static KohakuUltimate condensed() {
        return new KohakuUltimate(CONDENSED);
    }

    /** 亮相以后的那一段（她档案里用的）。 */
    public static KohakuUltimate afterPose() {
        return new KohakuUltimate(AFTER_POSE);
    }

    /** 客户端按 {@code Cast} 里的长度认出是哪一版（三版长度不同）。 */
    public static Beats beats(int length) {
        for (Beats b : new Beats[]{AFTER_POSE, CONDENSED, FULL}) if (b.length == length) return b;
        return length <= AFTER_POSE.length ? AFTER_POSE : length <= CONDENSED.length ? CONDENSED : FULL;
    }

    public Beats beats() {
        return beats;
    }

    /** 出手时打中了几只（测试用）。 */
    public int struck() {
        return struck;
    }

    /** 出手时封住的（测试用）。 */
    public List<LivingEntity> sealed() {
        return List.copyOf(sealed);
    }

    @Override
    public int length() {
        return beats.length;
    }

    @Override
    public int impact() {
        return beats.impact;
    }

    // ---------------------------------------------------------------- 每刻

    @Override
    public void start(UltimateCast cast) {
        if (!(cast.companion() instanceof KohakuCompanion k)) return;
        // 坐着、趴着打盹的时候被叫起来：直接站起来（同来了敌人）
        k.life.rise(cast.level(), cast.level().getGameTime(), true);
        k.magic.cancel();
        k.moves.cancel();
        k.mood.cut();
        // 竖瞳一直亮到收手。表情用整身姿势那一层摆着：当成小动作播的话长杖会收起来
        k.mood.pose("face_focus");
        long now = cast.level().getGameTime();
        face(k, cast.aim());
        // 完整版：长杖举到胸前往地上一拄；缩短版直接是抬手托着琥珀的那个样子
        k.setMove(beats.chant ? "cast_ward|" + now + "|1|false" : "cutin|" + now + "|1|true");
        if (beats.chant) sound(cast.level(), k.position(), SoundEvents.AMETHYST_BLOCK_CHIME, .9f, 1.5f);
    }

    @Override
    public void tick(UltimateCast cast, int t) {
        if (!(cast.companion() instanceof KohakuCompanion k)) return;
        ServerLevel level = cast.level();
        long now = level.getGameTime();
        Vec3 aim = cast.aim();
        k.getNavigation().stop();
        k.getLookControl().setLookAt(aim.x, aim.y + 1, aim.z, 30, 30);
        // 每刻按住朝向：看向控制会把她慢慢拧回主人那边
        face(k, aim);
        if (beats.chant && t < beats.stop) chant(level, k, t);
        if (t == beats.stop) {
            // 「嗡——咔」：真空一样的凝结声
            sound(level, aim, SoundEvents.BEACON_DEACTIVATE, 1.2f, .6f);
            sound(level, aim, SoundEvents.AMETHYST_BLOCK_RESONATE, 1, .7f);
        }
        // 往里吸的声音配全屏的坍缩；亮相以后那一版没有坍缩
        if (t == beats.collapse && beats.collapse > beats.stop) sound(level, cast.owner().position(), SoundEvents.RESPAWN_ANCHOR_CHARGE, .8f, 1.5f);
        if (t == beats.palm) {
            k.setMove("cutin|" + now + "|1|true");
            sound(level, k.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, .7f, 1.4f);
        }
        if (t == beats.touch) {
            // 指尖一碰：清脆到头皮发麻的一声
            sound(level, k.position(), SoundEvents.AMETHYST_BLOCK_BREAK, 1, 1.9f);
            sound(level, k.position(), SoundEvents.AMETHYST_CLUSTER_HIT, .8f, 2f);
        }
        if (t >= beats.shatter && t < beats.impact && (t - beats.shatter) % 3 == 0)
            sound(level, cast.owner().position(), SoundEvents.GLASS_BREAK, .6f, 1.5f + .1f * (t - beats.shatter) / 3f);
        if (t == beats.impact) strike(cast, k, level, aim);
        if (t > beats.impact && t < beats.impact + 12 && (t - beats.impact) % 2 == 0) bloom(level, aim, t - beats.impact);
        if (t == beats.wipe) {
            k.setMove("");
            k.mood.pose("face_smug");
            sound(level, k.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 1, 1.2f);
            sound(level, k.position(), SoundEvents.AMETHYST_BLOCK_CHIME, .8f, 1.7f);
        }
    }

    @Override
    public void end(UltimateCast cast, boolean interrupted) {
        if (!(cast.companion() instanceof KohakuCompanion k)) return;
        String move = k.move();
        if (move.startsWith("cutin") || move.startsWith("cast_ward") || move.startsWith("ult_pose")) k.setMove("");
        k.mood.pose(null);
        if (interrupted) k.mood.cut();
    }

    @Override
    public @Nullable RelayGift gift(UltimateCast cast) {
        gift = new Reflux(cast.stage().index(), paid(cast));
        return gift;
    }

    /** 主人这一次实际花了多少魔力：基准 × 第几段的折扣 × 前面交过来的馈赠的折扣（同 {@code Ultimates} 收的）；创造模式没花。 */
    static int paid(UltimateCast cast) {
        if (cast.owner().hasInfiniteMaterials()) return 0;
        UltimateDef def = cast.def() != null ? cast.def().ultimate() : KohakuCompanion.ULTIMATE;
        double gifts = 1;
        for (RelayGift g : cast.gifts()) gifts *= g.manaFactor(cast.stage());
        return cost(def.mana(), cast.stage().index(), gifts);
    }

    /** 第 {@code stage} 段（0 起）、馈赠折扣 {@code gifts} 时要花的魔力。 */
    public static int cost(int base, int stage, double gifts) {
        return (int) Math.round(base * UltimateChain.manaFactor(stage) * gifts);
    }

    /** 炼金回流返还多少。 */
    public static int refund(int paid) {
        return (int) Math.round(paid * REFLUX);
    }

    /** 最近一次炼金回流返还了多少（测试用）。 */
    public static int lastRefund() {
        return Reflux.last;
    }

    /** 下一段打中被她封着的一共几次（测试用）。 */
    public static int cracks() {
        return Reflux.cracks;
    }

    // ---------------------------------------------------------------- 举杖吟唱

    /** 杖尖亮起来，几道小光环和炼金符号绕着长杖往上升。 */
    private static void chant(ServerLevel level, KohakuCompanion k, int t) {
        Vec3 f = Vec3.directionFromRotation(0, k.getYRot()).multiply(1, 0, 1).normalize(), right = new Vec3(-f.z, 0, f.x);
        Vec3 tip = k.position().add(right.scale(.35)).add(f.scale(.2)).add(0, 1.9, 0);
        if (t % 3 == 0) level.sendParticles(new DustParticleOptions(KohakuCompanion.AMBER, .6f), tip.x, tip.y, tip.z, 2, .06, .06, .06, 0);
        // 一圈符号绕着杖升起来：每刻转一点
        double a = t * .55;
        for (int i = 0; i < 2; i++) {
            double b = a + i * Math.PI, r = .55;
            Vec3 p = k.position().add(right.scale(.35)).add(Math.cos(b) * r, .4 + t * .09, Math.sin(b) * r);
            level.sendParticles(ParticleTypes.ENCHANT, p.x, p.y, p.z, 1, 0, 0, 0, 0);
        }
        if (t == 6) sound(level, tip, SoundEvents.AMETHYST_BLOCK_RESONATE, .6f, 1.8f);
    }

    // ---------------------------------------------------------------- 出手

    /**
     * 星辰花炸开：阵里（{@link #RADIUS} 格）每一只受奥秘伤害；普通敌怪凝时 {@link #SEAL_TICKS} 刻，Boss 改成缓慢 IV 加打断，再推一下。
     * 主人、主人的使魔和宠物、别的同伴她本来就伤不到（{@link CompanionEntity#canHarm}）。
     */
    private void strike(UltimateCast cast, KohakuCompanion k, ServerLevel level, Vec3 center) {
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(RADIUS + 1, 4, RADIUS + 1),
                e -> e != k && e.isAlive() && k.canHarm(e) && (e instanceof Enemy || k.hostileTo(e)))) {
            double dx = e.getX() - center.x, dz = e.getZ() - center.z;
            if (Math.sqrt(dx * dx + dz * dz) > RADIUS + e.getBbWidth() / 2) continue;
            cast.hit(e, DAMAGE, (target, amount) -> Effects.damage(k, target, amount, Element.ARCANE));
            struck++;
            if (!e.isAlive()) continue;
            if (e.is(Tags.EntityTypes.BOSSES)) {
                e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, SEAL_TICKS, 3, false, true, true), k);
                e.stopUsingItem();
                if (e instanceof Mob m) m.getNavigation().stop();
                Vec3 out = new Vec3(dx, 0, dz);
                if (out.lengthSqr() > 1e-4) e.knockback(.8, -out.x, -out.z);
            } else {
                KohakuSeal.seal(e, SEAL_TICKS);
                sealed.add(e);
                if (gift != null) gift.hold(e);
            }
        }
        // 冲击帧：一次，短的两拍（满规格的四拍留给玩家的最后一击）
        if (cast.posing()) ScreenEffects.flash(cast.owner(), ScreenFlash.at(CameraPoint.world(center.add(0, 1.2, 0)))
                .frames(ScreenFlash.Frame.GLOW, ScreenFlash.Frame.SILHOUETTE));
        sound(level, center, SoundEvents.GENERIC_EXPLODE.value(), 1.2f, .55f);
        sound(level, center, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.4f, .5f);
        sound(level, center, SoundEvents.AMETHYST_BLOCK_BREAK, 1, .7f);
        level.sendParticles(ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFE6B0), center.x, center.y + 1.2, center.z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.END_ROD, center.x, center.y + 1, center.z, 60, 1.2, .8, 1.2, .35);
        level.sendParticles(new DustParticleOptions(KohakuCompanion.AMBER, 1.6f), center.x, center.y + .6, center.z, 80, RADIUS * .5, .4, RADIUS * .5, 0);
    }

    /** 爆开以后几刻：琥珀碎屑从阵心往外喷。 */
    private static void bloom(ServerLevel level, Vec3 center, int after) {
        double r = 1 + after * .5;
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6 + after * .3;
            Vec3 p = center.add(Math.cos(a) * r, .3 + Mth.sin(after * .4f) * .2, Math.sin(a) * r);
            level.sendParticles(new DustParticleOptions(i % 3 == 0 ? 0xFFF3D6 : KohakuCompanion.AMBER, 1.3f), p.x, p.y, p.z, 1, .1, .1, .1, 0);
        }
    }

    /**
     * 奥义演完、被打断以后把她摆回去（{@link KohakuCompanion} 每刻调）：奥义里的表情摆在整身姿势那一层、动作是 {@code ult_pose} / {@code cutin}，
     * 亮相里被打断时没有收尾的回调（{@code PosedUltimate} 只收后面那一段），所以不在演的时候看到它们就收起来。
     */
    static void settle(KohakuCompanion k) {
        String face = k.mood.pose();
        if (!"face_focus".equals(face) && !"face_smug".equals(face) || dev.logos.dimension.ultimate.Ultimates.performing(k)) return;
        k.mood.pose(null);
        String move = k.move();
        if (move.startsWith("ult_pose") || move.startsWith("cutin")) k.setMove("");
    }

    /** 一下子转向 {@code at}（身子、头一起）。 */
    static void face(KohakuCompanion k, Vec3 at) {
        double dx = at.x - k.getX(), dz = at.z - k.getZ();
        if (dx * dx + dz * dz < 1e-4) return;
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90;
        k.setYRot(yaw);
        k.setYBodyRot(yaw);
        k.yBodyRotO = yaw;
        k.setYHeadRot(yaw);
        k.yHeadRotO = yaw;
    }

    private static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.NEUTRAL, volume, pitch);
    }

    // ---------------------------------------------------------------- 炼金回流

    /**
     * 接力馈赠「炼金回流」：交出时立刻返还主人这一次实际花掉的魔力的 {@link #REFLUX}；她封住的目标一直按着（时间到了也不放），
     * 直到下一段演完，保证下一段打得着。下一段打中一只被封着的，琥珀壳先碎开一下。
     */
    static final class Reflux implements RelayGift {
        private final int from, paid;
        private final Set<UUID> held = new HashSet<>(), cracked = new HashSet<>();
        private boolean released;
        /** 下一段打中被封着的一共几次、最近一次返还了多少（测试用）。 */
        static int cracks, last;

        Reflux(int from, int paid) {
            this.from = from;
            this.paid = paid;
        }

        void hold(LivingEntity e) {
            if (released || !held.add(e.getUUID())) return;
            KohakuSeal.hold(e.getUUID());
        }

        @Override
        public void handed(UltimateCast cast) {
            ServerPlayer owner = cast.owner();
            int back = refund(paid);
            last = back;
            if (back <= 0) return;
            LogosNatureBridge.mana(owner, Math.min(LogosNatureBridge.maxMana(owner), LogosNatureBridge.mana(owner) + back));
            owner.level().playSound(null, owner.getX(), owner.getY(), owner.getZ(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, .5f, 1.4f);
        }

        @Override
        public void hit(UltimateCast cast, UltimateHit hit) {
            LivingEntity t = hit.target();
            if (!held.contains(t.getUUID()) || !cracked.add(t.getUUID())) return;
            cracks++;
            if (!(t.level() instanceof ServerLevel level)) return;
            Vec3 c = t.position().add(0, t.getBbHeight() / 2, 0);
            level.sendParticles(new DustParticleOptions(KohakuCompanion.AMBER, 1.4f), c.x, c.y, c.z, 24, t.getBbWidth() / 2, t.getBbHeight() / 3,
                    t.getBbWidth() / 2, 0);
            level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 8, .3, .4, .3, .12);
            level.playSound(null, c.x, c.y, c.z, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.NEUTRAL, .8f, 1.3f);
        }

        @Override
        public boolean keep(UltimateChain.Stage done) {
            // 只管交出之后的那一段：它演完就放开按着的
            if (done.index() > from) release();
            return false;
        }

        @Override
        public void cleared(ServerLevel level) {
            release();
        }

        private void release() {
            if (released) return;
            released = true;
            for (UUID id : held) KohakuSeal.release(id);
        }
    }
}
