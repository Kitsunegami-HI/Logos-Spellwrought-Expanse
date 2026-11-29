package dev.logos.dimension.client;

import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.*;
import dev.logos.dimension.client.camera.CameraDirector;
import dev.logos.dimension.client.companion.PrincessUltimateFx;
import dev.logos.dimension.client.ultimate.UltimateClient;
import dev.logos.dimension.client.ultimate.UltimateFilm;
import dev.logos.dimension.client.ultimate.UltimateFilmRenderer;
import dev.logos.dimension.companion.CompanionEntity;
import dev.logos.dimension.companion.Companions;
import dev.logos.dimension.companion.PrincessUltimate;
import dev.logos.dimension.companion.PrincessUltimatePlan;
import dev.logos.dimension.item.LogosNatureBridge;
import dev.logos.dimension.ultimate.PosedUltimate;
import dev.logos.dimension.ultimate.UltimateCast;
import dev.logos.dimension.ultimate.UltimateChain;
import dev.logos.dimension.ultimate.Ultimates;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 实际客户端检查精灵公主的奥义「万分之一 · 世界树祈愿矢」（docs/ELF_PRINCESS_COMPANION.md 第 11 节），一组 {@code princess_ultimate}。
 * 白瓷台上她站在玩家左前方，十格外站着三只不动的尸壳（中间那只是主目标）：
 * <ul>
 * <li>{@code princess_ultimate_pose}：只有她，主人受了伤、中了毒。先全速放一次：亮相里主人不受伤、尸壳定住、还没挨打；
 *     莲华绽开时主人回血、清毒、挂上护盾；亮相完保护放开，镜头交还以后光矢和圣箭在玩家视角里打中三只尸壳，挂上生命易伤 II。
 *     再放一次，放慢到每秒 3 刻、从下令起每刻截一张（{@code princess_ultimate_pose_NNN}，亮相加交还后的放箭、贯地），
 *     拿 tools/frames_to_gif.py 拼成动图看镜头稳不稳、交还顺不顺；</li>
 * <li>{@code princess_ultimate_chain}：白梅先放，她第二位接上，演的也是同一段亮相（没有缩短版）；</li>
 * <li>{@code princess_ultimate_gift}：她先放，白梅接上：白梅这一段吃到森之加护（威力 × 1.3、耗魔 × 0.75）；凑齐、汇流、
 *     放最后一击，命中时荡开全队治愈脉冲。</li>
 * </ul>
 */
public abstract class PrincessUltimateViews extends UltimateViews {
    /** 她站的地方；三只尸壳围着的中心。 */
    static final Vec3 HER = new Vec3(-1.5, FLOOR + 1, 1), CENTER = new Vec3(.5, FLOOR + 1, 10.5);
    static final List<Vec3> FOES = List.of(CENTER, CENTER.add(-2.6, 0, 1.2), CENTER.add(2.4, 0, -.8));
    static final List<Husk> husks = new ArrayList<>();
    /** 截帧时游戏放慢到每秒几刻（docs/ULTIMATES.md 第五节「测试」）。 */
    static final int RATE = 3;
    /** 截几张：亮相，加交还以后的放箭、莲华化雨、贯地。 */
    static final int FRAMES = PrincessUltimatePlan.POSE + PrincessUltimatePlan.POSED.impact() + 6;

    @Override
    public void configure(ScenarioOptions o) {
        o.tags("princess_ultimate").defaultTimeoutMs(90_000).scenarioTimeoutMs(300_000);
    }

    /** 清掉四位，只叫她出来。 */
    static void princess(ServerPlayer p) {
        dismissAll(p);
        Companions.wake(p, Companions.PRINCESS_DEF);
        Companions.grantPact(p, Companions.PRINCESS_DEF);
        Companions.summon(p, Companions.PRINCESS_DEF, HER);
    }

    /** 三只不动、不怕晒、血很厚的尸壳；中间那只记成 {@link UltimateViews#foe}（主目标，玩家对准它）。 */
    static void spawnFoes(ServerPlayer p) {
        removeFoes();
        for (Vec3 at : FOES) {
            Husk h = EntityType.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
            if (h == null) continue;
            h.setNoAi(true);
            h.setPersistenceRequired();
            h.setSilent(true);
            var hp = h.getAttribute(Attributes.MAX_HEALTH);
            if (hp != null) hp.setBaseValue(FOE_HEALTH);
            h.setHealth(FOE_HEALTH);
            h.snapTo(at.x, at.y, at.z, 180, 0);
            p.level().addFreshEntity(h);
            husks.add(h);
        }
        foe = husks.isEmpty() ? null : husks.getFirst();
    }

    static void removeFoes() {
        for (Husk h : husks) h.discard();
        husks.clear();
        foe = null;
    }

    /** 每只尸壳都掉了血（跟它自己的生命上限比：原版把生命上限夹在 1024，FOE_HEALTH 设不上去）。 */
    static boolean allHit() {
        return !husks.isEmpty() && husks.stream().allMatch(h -> h.getHealth() < h.getMaxHealth());
    }

    /** 一只都还没挨打。 */
    static boolean noneHit() {
        return !husks.isEmpty() && husks.stream().allMatch(h -> h.getHealth() >= h.getMaxHealth());
    }

    /** 每只尸壳都挂着生命易伤 II。 */
    static boolean allVulnerable() {
        var effect = LogosNatureBridge.lifeVulnerability();
        return effect.isPresent() && !husks.isEmpty() && husks.stream().allMatch(h -> {
            MobEffectInstance v = h.getEffect(effect.get());
            return v != null && v.getAmplifier() == PrincessUltimatePlan.VULNERABILITY_LEVEL;
        });
    }

    static ScenarioBuilder princessStage(ScenarioBuilder s) {
        return ultimateStage(s).server("对准中间那只尸壳", ctx -> aim(ctx.player(), EYE, CENTER.add(0, 1, 0)))
                .step("客户端也对准", ctx -> aimClient(CENTER.add(0, 1, 0)));
    }

    static ScenarioBuilder princessTeardown(ScenarioBuilder s) {
        s.teardown("清掉尸壳", ctx -> ctx.server().execute(PrincessUltimateViews::removeFoes));
        return ultimateTeardown(s);
    }

    /** 撤掉主人和她身上的护盾（截帧前：上一次留下的护盾球会挡住镜头）。 */
    static void clearShields(ServerPlayer p) {
        CompanionEntity c = her(p);
        for (var e : c == null ? List.<net.minecraft.world.entity.LivingEntity>of(p) : List.of(p, c)) {
            e.setAbsorptionAmount(0);
            var max = e.getAttribute(Attributes.MAX_ABSORPTION);
            if (max != null) max.removeModifier(net.minecraft.resources.Identifier.fromNamespaceAndPath("logos", "shield"));
        }
    }

    static @Nullable CompanionEntity her(ServerPlayer p) {
        return Companions.out(p, Companions.PRINCESS_DEF);
    }

    static @Nullable UltimateCast herCast(ServerPlayer p) {
        CompanionEntity c = her(p);
        return c == null ? null : Ultimates.cast(c);
    }

    /** 她这一段是亮相接她原来那一段（亮相 {@link PrincessUltimatePlan#POSE} 刻，后面是亮相以后的那一版），不是缩短版。 */
    static boolean posed(@Nullable UltimateCast cast) {
        return cast != null && !cast.condensed() && cast.pose() == PrincessUltimatePlan.POSE && cast.script() instanceof PosedUltimate p
                && p.action() instanceof PrincessUltimate u && u.plan() == PrincessUltimatePlan.POSED;
    }

    @LDLRegisterClient(name = "princess_ultimate_pose", group = "princess_ultimate", registry = UIScenario.REGISTRY, environment = RegistrationEnvironment.DEV_ONLY)
    public static class Pose extends PrincessUltimateViews {
        private Ultimates.Outcome outcome;
        private long passes, fx;
        private float health;

        @Override
        public void define(ScenarioBuilder s) {
            princessStage(s).server("只有她、三只尸壳", ctx -> {
                        princess(ctx.player());
                        spawnFoes(ctx.player());
                    })
                    .waitUntilServer("站好了", ctx -> arrived(ctx.player(), 1)).ticks(10)
                    .step("记下叠层和世界里的画画了几次", ctx -> {
                        passes = UltimateFilmRenderer.passes();
                        fx = PrincessUltimateFx.frames();
                    })
                    .server("主人受了伤、中了毒，下令", ctx -> {
                        ServerPlayer p = ctx.player();
                        p.setHealth(8);
                        p.addEffect(new MobEffectInstance(MobEffects.POISON, 400, 0));
                        health = p.getHealth();
                        outcome = Ultimates.order(p, "");
                    })
                    .checkServer("单人奥义，演亮相", ctx -> outcome == Ultimates.Outcome.STARTED
                            && Ultimates.phase(ctx.player()) == UltimateChain.Phase.SINGLE && posed(herCast(ctx.player())))
                    .waitUntilServer("亮相里尸壳被定住", ctx -> husks.stream().allMatch(Ultimates::frozen))
                    .checkServer("亮相里主人不受伤，尸壳还没挨打", ctx -> {
                        ServerPlayer p = ctx.player();
                        float now = p.getHealth();
                        p.hurtServer(p.level(), p.damageSources().generic(), 4);
                        return p.getHealth() == now && Ultimates.cinematic(p) && noneHit();
                    })
                    .waitUntil("镜头在她身上", ctx -> UltimateFilm.playing() != null && CameraDirector.active())
                    .waitUntilServer("莲华绽开：主人回了血、中毒清掉了", ctx -> {
                        ServerPlayer p = ctx.player();
                        return p.getHealth() > health && !p.hasEffect(MobEffects.POISON);
                    })
                    .checkServer("护盾等镜头交还以后才上（亮相里她不罩在护盾的球里）", ctx -> !PrincessUltimate.shielded(ctx.player()))
                    .checkServer("还在亮相里，还没打人", ctx -> {
                        UltimateCast cast = herCast(ctx.player());
                        return cast != null && cast.posing() && noneHit();
                    })
                    .waitUntilServer("亮相刚完", ctx -> {
                        UltimateCast cast = herCast(ctx.player());
                        return cast != null && !cast.posing();
                    })
                    .checkServer("保护放开、尸壳能动，箭还没落下", ctx -> !Ultimates.cinematic(ctx.player())
                            && husks.stream().noneMatch(Ultimates::frozen) && noneHit())
                    .waitUntilServer("交还以后主人挂上她的护盾", ctx -> ctx.player().getAbsorptionAmount() > 0 && PrincessUltimate.shielded(ctx.player()))
                    .waitUntil("镜头交还给玩家", ctx -> UltimateFilm.playing() == null && !CameraDirector.active())
                    .waitUntilServer("在玩家视角里，光矢和圣箭打中三只尸壳、挂上生命易伤 II", ctx -> allHit() && allVulnerable())
                    .check("叠层和世界里的画都画了", ctx -> UltimateFilmRenderer.passes() > passes && PrincessUltimateFx.frames() > fx)
                    .waitUntilServer("演完回到常态", ctx -> Ultimates.phase(ctx.player()) == UltimateChain.Phase.IDLE)
                    .server("护盾撤掉（第一次留下的球会挡住镜头），再放一次，慢放截帧", ctx -> {
                        clearShields(ctx.player());
                        Ultimates.reset(ctx.player());
                        Ultimates.order(ctx.player(), "");
                    })
                    .waitUntil("镜头在她身上", ctx -> UltimateFilm.playing() != null);
            film(s, "princess_ultimate_pose", FRAMES, RATE)
                    .waitUntilServer("演完回到常态", ctx -> Ultimates.phase(ctx.player()) == UltimateChain.Phase.IDLE)
                    .screenshot("princess_ultimate_after");
            princessTeardown(s);
        }
    }

    @LDLRegisterClient(name = "princess_ultimate_chain", group = "princess_ultimate", registry = UIScenario.REGISTRY, environment = RegistrationEnvironment.DEV_ONLY)
    public static class Chain extends PrincessUltimateViews {
        @Override
        public void define(ScenarioBuilder s) {
            princessStage(s).server("白梅和她、三只尸壳", ctx -> {
                        call(ctx.player(), 2);
                        spawnFoes(ctx.player());
                    })
                    .waitUntilServer("都站好了", ctx -> arrived(ctx.player(), 2)).ticks(10)
                    .server("下令：白梅先放", ctx -> Ultimates.order(ctx.player(), "shiraume"))
                    .waitUntilServer("白梅演完了", ctx -> Ultimates.phase(ctx.player()) == UltimateChain.Phase.WINDOW && !performing(ctx.player(), 0))
                    .ticks(2)
                    .server("她第二位接上", ctx -> Ultimates.order(ctx.player(), "elf_princess"))
                    .checkServer("第二段演的也是同一段亮相", ctx -> {
                        UltimateCast cast = herCast(ctx.player());
                        return cast != null && cast.stage().index() == 1 && posed(cast);
                    })
                    .waitUntil("镜头在她身上", ctx -> UltimateFilm.playing() != null)
                    .waitUntilServer("交还以后打中三只尸壳", ctx -> allHit() && allVulnerable())
                    .waitUntil("两位都放完，放连携切入", ctx -> dev.logos.dimension.client.cutin.ChainCutinRenderer.active());
            princessTeardown(s);
        }
    }

    @LDLRegisterClient(name = "princess_ultimate_gift", group = "princess_ultimate", registry = UIScenario.REGISTRY, environment = RegistrationEnvironment.DEV_ONLY)
    public static class Gift extends PrincessUltimateViews {
        private double mana;
        private double power = -1;
        private int pulses;

        @Override
        public void define(ScenarioBuilder s) {
            princessStage(s).server("白梅和她、三只尸壳", ctx -> {
                        call(ctx.player(), 2);
                        spawnFoes(ctx.player());
                    })
                    .waitUntilServer("都站好了", ctx -> arrived(ctx.player(), 2)).ticks(10)
                    .server("下令：她先放", ctx -> Ultimates.order(ctx.player(), "elf_princess"))
                    .waitUntilServer("她出手，交出森之加护", ctx -> Ultimates.phase(ctx.player()) == UltimateChain.Phase.WINDOW && !performing(ctx.player(), 1))
                    .ticks(2)
                    .server("白梅接上", ctx -> {
                        LogosNatureBridge.mana(ctx.player(), 1000);
                        Ultimates.order(ctx.player(), "shiraume");
                        mana = LogosNatureBridge.mana(ctx.player());
                        CompanionEntity c = out(ctx.player(), 0);
                        UltimateCast cast = c == null ? null : Ultimates.cast(c);
                        power = cast == null ? -1 : cast.power();
                        pulses = PrincessUltimate.pulses();
                    })
                    .checkServer("白梅这一段：耗魔 260 × 0.85 × 0.75，威力 1.25 × 1.3", ctx -> Math.abs(1000 - mana - Math.round(260 * .85 * .75)) < .01
                            && Math.abs(power - 1.25 * 1.3) < 1e-6)
                    .waitUntilServer("凑齐、进汇流", ctx -> Ultimates.phase(ctx.player()) == UltimateChain.Phase.CONVERGED)
                    .waitUntil("客户端在汇流", ctx -> UltimateClient.status().chainPhase() == UltimateChain.Phase.CONVERGED);
            press(s, "放最后一击")
                    .waitUntilServer("最后一击打中，回到常态", ctx -> Ultimates.phase(ctx.player()) == UltimateChain.Phase.IDLE)
                    .checkServer("命中时荡开了一次全队治愈脉冲", ctx -> PrincessUltimate.pulses() == pulses + 1);
            princessTeardown(s);
        }
    }
}
