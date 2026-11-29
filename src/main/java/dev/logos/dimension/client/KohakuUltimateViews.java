package dev.logos.dimension.client;

import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.*;
import dev.logos.dimension.client.camera.CameraDirector;
import dev.logos.dimension.client.companion.KohakuUltimateFx;
import dev.logos.dimension.client.ultimate.UltimateFilm;
import dev.logos.dimension.companion.CompanionDef;
import dev.logos.dimension.companion.CompanionEntity;
import dev.logos.dimension.companion.Companions;
import dev.logos.dimension.companion.KohakuSeal;
import dev.logos.dimension.companion.KohakuUltimate;
import dev.logos.dimension.companion.KohakuUltimatePose;
import dev.logos.dimension.item.LogosNatureBridge;
import dev.logos.dimension.ultimate.PosedUltimate;
import dev.logos.dimension.ultimate.UltimateCast;
import dev.logos.dimension.ultimate.UltimateChain;
import dev.logos.dimension.ultimate.Ultimates;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 实际客户端检查琥珀的奥义「星辰花炼成 · 凝时琥珀」（docs/KOHAKU_COMPANION.md 第 20 节），一组 {@code kohaku_ultimate}。
 * 白瓷台上琥珀站在左前方，台子后面三只不动的尸壳当敌群，玩家对准它们：
 * <ul>
 * <li>{@code kohaku_ultimate_pose}：只有她一位。先全速放一次：亮相里主人不受伤、靶子定住、还没挨打、指尖的琥珀画着；亮相以后保护放开，
 *     镜头交还给玩家，她在玩家视角里弹出琥珀、星辰花打中靶子，阵里三只都被凝时；再放一次，放慢到每秒 3 刻逐刻截帧
 *     （{@code kohaku_ult_pose_NNN}，拿 tools/frames_to_gif.py 拼成动图看镜头稳不稳、她面朝镜头、从主人那边交还、交还后才打中）；</li>
 * <li>{@code kohaku_ultimate_second}：白梅先放，她第二位接上，演的还是同一段亮相（没有缩短版）；</li>
 * <li>{@code kohaku_ultimate_relay}：她第一位放，出手时炼金回流返还主人 280 的四成（112）；凝时时间到了也被按着，白梅接上打中被封着的靶子，
 *     琥珀壳碎开一下；白梅演完就放开。</li>
 * </ul>
 */
public abstract class KohakuUltimateViews extends UltimateViews {
    /** 她站在台子左前方；敌群在台子后面。 */
    static final Vec3 KOHAKU = new Vec3(-1.5, FLOOR + 1, 1.2), SHIRAUME = new Vec3(2.6, FLOOR + 1, 1.2);
    static final List<Vec3> CROWD = List.of(new Vec3(-1.6, FLOOR + 1, 6.2), new Vec3(2.4, FLOOR + 1, 6.6));
    static final List<Husk> extra = new ArrayList<>();

    @Override
    public void configure(ScenarioOptions o) {
        o.tags("kohaku_ultimate").defaultTimeoutMs(60_000).scenarioTimeoutMs(300_000);
    }

    /** 清掉四位，再按顺序叫出 {@code defs}（琥珀站在左前方，白梅右前方）。 */
    static void callParty(ServerPlayer p, CompanionDef... defs) {
        dismissAll(p);
        for (CompanionDef d : defs) {
            Companions.wake(p, d);
            Companions.grantPact(p, d);
            Companions.summon(p, d, d == Companions.KOHAKU_DEF ? KOHAKU : SHIRAUME);
        }
    }

    /** 靶子加上两只同样不动的尸壳：一小群。 */
    static void spawnCrowd(ServerPlayer p) {
        spawnFoe(p);
        removeCrowd();
        for (Vec3 at : CROWD) {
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
            extra.add(h);
        }
    }

    static void removeCrowd() {
        for (Husk h : extra) h.discard();
        extra.clear();
    }

    static @Nullable CompanionEntity kohaku(ServerPlayer p) {
        return Companions.out(p, Companions.KOHAKU_DEF);
    }

    static @Nullable UltimateCast kohakuCast(ServerPlayer p) {
        CompanionEntity k = kohaku(p);
        return k == null ? null : Ultimates.cast(k);
    }

    /** 她身上播的是亮相的动作 {@code ult_pose}（不是坐着、趴着打盹的那几段）。 */
    static boolean posing(ServerPlayer p) {
        CompanionEntity k = kohaku(p);
        var move = k == null ? null : k.npcCombatMove();
        return move != null && "ult_pose".equals(move.animation());
    }

    static ScenarioBuilder kohakuTeardown(ScenarioBuilder s) {
        s.teardown("清掉敌群", ctx -> ctx.server().execute(KohakuUltimateViews::removeCrowd));
        return ultimateTeardown(s);
    }

    @LDLRegisterClient(name = "kohaku_ultimate_pose", group = "kohaku_ultimate", registry = UIScenario.REGISTRY, environment = RegistrationEnvironment.DEV_ONLY)
    public static class Pose extends KohakuUltimateViews {
        private float health0;

        @Override
        public void define(ScenarioBuilder s) {
            ultimateStage(s).server("琥珀一位、三只尸壳", ctx -> {
                        callParty(ctx.player(), Companions.KOHAKU_DEF);
                        spawnCrowd(ctx.player());
                    })
                    .waitUntilServer("站好了", ctx -> arrived(ctx.player(), 1)).ticks(10)
                    .server("下令", ctx -> {
                        health0 = foeHealth();
                        Ultimates.order(ctx.player(), "");
                    })
                    .checkServer("她在亮相：60 刻，交还以后第 12 刻出手", ctx -> {
                        UltimateCast cast = kohakuCast(ctx.player());
                        return cast != null && cast.posing() && cast.pose() == KohakuUltimatePose.POSE && !cast.condensed()
                                && cast.script() instanceof PosedUltimate p && p.action() instanceof KohakuUltimate k && k.beats() == KohakuUltimate.AFTER_POSE
                                && cast.script().impact() == KohakuUltimatePose.POSE + KohakuUltimate.AFTER_POSE.impact();
                    })
                    .waitUntilServer("亮相里靶子被定住", ctx -> foe != null && Ultimates.frozen(foe))
                    .checkServer("亮相里主人不受伤，靶子还没挨打", ctx -> {
                        float health = ctx.player().getHealth();
                        ctx.player().hurtServer(ctx.player().level(), ctx.player().damageSources().generic(), 4);
                        return ctx.player().getHealth() == health && Ultimates.cinematic(ctx.player()) && foeHealth() == health0;
                    })
                    .waitUntil("镜头在她身上，指尖的琥珀画着", ctx -> UltimateFilm.playing() != null && CameraDirector.active()
                            && KohakuUltimateFx.posing() > 0)
                    .checkServer("她站着摆亮相的动作", ctx -> posing(ctx.player()))
                    .waitUntilServer("亮相刚完", ctx -> {
                        UltimateCast cast = kohakuCast(ctx.player());
                        return cast != null && !cast.posing();
                    })
                    .checkServer("她还在出手，保护已经放开、靶子能动、还没挨打", ctx -> kohakuCast(ctx.player()) != null && !Ultimates.cinematic(ctx.player())
                            && foe != null && !Ultimates.frozen(foe) && foeHealth() == health0)
                    .waitUntil("镜头交还给玩家", ctx -> UltimateFilm.playing() == null && !CameraDirector.active())
                    .waitUntilServer("在玩家视角里打中靶子", ctx -> foeHealth() < health0)
                    .checkServer("阵里的三只都被凝时", ctx -> foe != null && KohakuSeal.sealed(foe) && extra.stream().allMatch(KohakuSeal::sealed))
                    .check("身上画着琥珀晶壳", ctx -> KohakuUltimateFx.shells() >= 3)
                    .waitUntilServer("演完回到常态", ctx -> Ultimates.phase(ctx.player()) == UltimateChain.Phase.IDLE && kohakuCast(ctx.player()) == null)
                    .waitUntilServer("凝时 3.5 秒以后放开", ctx -> foe != null && !KohakuSeal.sealed(foe) && extra.stream().noneMatch(KohakuSeal::sealed))
                    .server("再放一次，慢放截帧", ctx -> {
                        Ultimates.reset(ctx.player());
                        Ultimates.order(ctx.player(), "");
                    })
                    .waitUntil("镜头在她身上", ctx -> UltimateFilm.playing() != null)
                    // 主人站着不动好一阵了，她多半已经凑过来坐下、趴着打盹：一下令就要站起来摆亮相
                    .checkServer("她从闲着的样子里站起来摆亮相", ctx -> posing(ctx.player()));
            // 亮相 60 刻 + 交还以后出手 34 刻，多截几张看收尾
            film(s, "kohaku_ult_pose", 100, 3)
                    .waitUntilServer("演完回到常态", ctx -> Ultimates.phase(ctx.player()) == UltimateChain.Phase.IDLE);
            kohakuTeardown(s);
        }
    }

    @LDLRegisterClient(name = "kohaku_ultimate_second", group = "kohaku_ultimate", registry = UIScenario.REGISTRY, environment = RegistrationEnvironment.DEV_ONLY)
    public static class Second extends KohakuUltimateViews {
        @Override
        public void define(ScenarioBuilder s) {
            ultimateStage(s).server("白梅和琥珀、三只尸壳", ctx -> {
                        callParty(ctx.player(), Companions.SHIRAUME_DEF, Companions.KOHAKU_DEF);
                        spawnCrowd(ctx.player());
                    })
                    .waitUntilServer("都站好了", ctx -> arrived(ctx.player(), 2)).ticks(10)
                    .server("白梅先放", ctx -> Ultimates.order(ctx.player(), "shiraume"))
                    .waitUntilServer("白梅演完", ctx -> {
                        CompanionEntity w = Companions.out(ctx.player(), Companions.SHIRAUME_DEF);
                        return w != null && !Ultimates.performing(w);
                    })
                    .waitUntilServer("接力窗口开着", ctx -> Ultimates.phase(ctx.player()) == UltimateChain.Phase.WINDOW)
                    .server("接琥珀", ctx -> Ultimates.order(ctx.player(), "kohaku"))
                    .checkServer("琥珀第二位接上，演的还是同一段亮相", ctx -> {
                        UltimateCast cast = kohakuCast(ctx.player());
                        return cast != null && cast.stage().index() == 1 && !cast.condensed() && cast.posing()
                                && cast.pose() == KohakuUltimatePose.POSE && cast.script() instanceof PosedUltimate;
                    })
                    .waitUntil("本机在放她的亮相", ctx -> UltimateFilm.playing() != null && KohakuUltimateFx.posing() > 0)
                    .waitUntilServer("两位都放完，进连携切入", ctx -> Ultimates.phase(ctx.player()) == UltimateChain.Phase.CUTIN
                            || Ultimates.phase(ctx.player()) == UltimateChain.Phase.CONVERGED);
            kohakuTeardown(s);
        }
    }

    @LDLRegisterClient(name = "kohaku_ultimate_relay", group = "kohaku_ultimate", registry = UIScenario.REGISTRY, environment = RegistrationEnvironment.DEV_ONLY)
    public static class Relay extends KohakuUltimateViews {
        private double manaPaid, manaBefore, manaAfter;
        private int ageBefore, cracks;
        private float health;

        @Override
        public void define(ScenarioBuilder s) {
            int impact = KohakuUltimatePose.POSE + KohakuUltimate.AFTER_POSE.impact();
            ultimateStage(s).server("琥珀和白梅、三只尸壳", ctx -> {
                        callParty(ctx.player(), Companions.SHIRAUME_DEF, Companions.KOHAKU_DEF);
                        spawnCrowd(ctx.player());
                    })
                    .waitUntilServer("都站好了", ctx -> arrived(ctx.player(), 2)).ticks(10)
                    .server("魔力 1000，琥珀第一位放", ctx -> {
                        LogosNatureBridge.mana(ctx.player(), 1000);
                        Ultimates.order(ctx.player(), "kohaku");
                        manaPaid = 1000 - LogosNatureBridge.mana(ctx.player());
                    })
                    .checkServer("扣了 280", ctx -> Math.abs(manaPaid - 280) < .01 && kohakuCast(ctx.player()) != null)
                    // 出手前后各读一次魔力：放慢到每秒两刻，两次正好落在出手那一刻的前后（不然中间会混进几刻自然回魔）
                    .runCommand("tick rate 2")
                    .waitUntilServer("下一刻出手", ctx -> {
                        UltimateCast cast = kohakuCast(ctx.player());
                        return cast != null && cast.age() >= impact;
                    })
                    .server("记下出手前的魔力", ctx -> {
                        UltimateCast cast = kohakuCast(ctx.player());
                        ageBefore = cast == null ? -1 : cast.age();
                        manaBefore = LogosNatureBridge.mana(ctx.player());
                    })
                    .waitUntilServer("出手了", ctx -> {
                        UltimateCast cast = kohakuCast(ctx.player());
                        return cast == null || cast.age() > impact;
                    })
                    .server("记下出手后的魔力", ctx -> manaAfter = LogosNatureBridge.mana(ctx.player()))
                    .runCommand("tick rate 20")
                    .checkServer("炼金回流：返还 280 的四成（112）", ctx -> ageBefore == impact && KohakuUltimate.lastRefund() == 112
                            && manaAfter - manaBefore >= 111 && manaAfter - manaBefore < 125)
                    .waitUntilServer("她演完了", ctx -> kohakuCast(ctx.player()) == null)
                    // 凝时是出手后 70 刻；她出手后还演 22 刻，再等 60 刻就过了
                    .ticks(60)
                    .checkServer("凝时 3.5 秒早过了，还被馈赠按着", ctx -> foe != null && KohakuSeal.sealed(foe))
                    .check("客户端的晶壳也还在", ctx -> KohakuUltimateFx.shells() >= 1)
                    .screenshot("kohaku_ult_held")
                    .server("记下", ctx -> {
                        cracks = KohakuUltimate.cracks();
                        health = foeHealth();
                    });
            press(s, "接白梅")
                    .checkServer("白梅接上：第二段", ctx -> Ultimates.released(ctx.player()).equals(List.of("kohaku", "shiraume")))
                    .waitUntilServer("白梅打中被封着的靶子，琥珀壳碎开", ctx -> KohakuUltimate.cracks() > cracks && foeHealth() < health)
                    .waitUntilServer("白梅演完，放开", ctx -> foe != null && !KohakuSeal.sealed(foe));
            kohakuTeardown(s);
        }
    }
}
