package dev.logos.dimension.client;

import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.*;
import dev.logos.dimension.client.camera.CameraDirector;
import dev.logos.dimension.client.companion.CrimsonOnBone;
import dev.logos.dimension.client.companion.LacertaUltimateFx;
import dev.logos.dimension.client.companion.LacertaUltimatePoseShow;
import dev.logos.dimension.client.ultimate.UltimateFilm;
import dev.logos.dimension.companion.CompanionDef;
import dev.logos.dimension.companion.CompanionEntity;
import dev.logos.dimension.companion.Companions;
import dev.logos.dimension.companion.LacertaCompanion;
import dev.logos.dimension.companion.LacertaUltimate;
import dev.logos.dimension.companion.LacertaUltimatePose;
import dev.logos.dimension.dragonfire.Dragonfire;
import dev.logos.dimension.ultimate.PosedUltimate;
import dev.logos.dimension.ultimate.UltimateCast;
import dev.logos.dimension.ultimate.UltimateChain;
import dev.logos.dimension.ultimate.Ultimates;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 实际客户端检查拉塞塔的奥义「绯穹裁决 · 炽龙裂地破」（docs/LACERTA_COMPANION.md 第 22 节），一组 {@code lacerta_ultimate}：
 * <ul>
 * <li>{@code lacerta_ultimate_pose}：她一个人放，靶子和周围几只尸壳。亮相里主人不受伤、靶子被定住还没挨打、她摆着亮相的动作、剑上的龙炎燃起来；
 *     镜头交还以后保护放开，她在玩家视角里冲阵、坠斩，打中靶子，碎岩崩飞，跳满高度、一刻都没卡进方块。再放一次，放慢到每秒 3 刻
 *     逐刻截帧（{@code lacerta_pose_NNN}），拿 tools/frames_to_gif.py 拼成动图看亮相的镜头和交还；</li>
 * <li>{@code lacerta_ultimate_indoor}：头顶 4 格就是天花板的屋里照样放：亮相、交还，跳的高度压低，她不顶进天花板、不卡墙，照样打中；</li>
 * <li>{@code lacerta_ultimate_relay}：白梅先放，连携里第二位的她演的也是同一段亮相（没有缩短版），交还以后打中；</li>
 * <li>{@code lacerta_ultimate_gift}：她先放，交出「龙炎碎甲」；白梅接着打中带碎甲的靶子时吃到穿甲、再缠一层龙炎，玩家的最后一击也吃到。</li>
 * </ul>
 */
public abstract class LacertaUltimateViews extends UltimateViews {
    /** 她站在玩家和靶子之间偏右，冲阵要冲五六格。 */
    static final Vec3 LACERTA_SPOT = new Vec3(2.5, FLOOR + 1, -1.5), SHIRAUME_SPOT = new Vec3(-2.5, FLOOR + 1, 1);
    /** 室内：天花板在这一层（地面往上 4 格空着）。 */
    static final int CEILING = FLOOR + 5;
    static final List<Mob> extras = new ArrayList<>();

    @Override
    public void configure(ScenarioOptions o) {
        o.tags("lacerta_ultimate").defaultTimeoutMs(90_000).scenarioTimeoutMs(300_000);
    }

    /** 叫出这几位（按给的顺序站位）。 */
    static void callOnly(ServerPlayer p, CompanionDef... defs) {
        dismissAll(p);
        for (int i = 0; i < defs.length; i++) {
            Companions.wake(p, defs[i]);
            Companions.grantPact(p, defs[i]);
            Companions.summon(p, defs[i], defs[i] == Companions.LACERTA_DEF ? LACERTA_SPOT : SHIRAUME_SPOT);
        }
    }

    static @Nullable CompanionEntity lacerta(ServerPlayer p) {
        return Companions.out(p, Companions.LACERTA_DEF);
    }

    static @Nullable UltimateCast lacertaCast(ServerPlayer p) {
        CompanionEntity c = lacerta(p);
        return c == null ? null : Ultimates.cast(c);
    }

    /** 这一段演的是她的亮相加完整的那一段（不是缩短版）。 */
    static boolean posedFull(@Nullable UltimateCast cast) {
        return cast != null && !cast.condensed() && cast.pose() == LacertaUltimatePose.POSE && cast.script() instanceof PosedUltimate p
                && p.action() instanceof LacertaUltimate u && !u.beats().condensed();
    }

    /** 她正摆着亮相的动作。 */
    static boolean posing(ServerPlayer p) {
        return lacerta(p) instanceof LacertaCompanion c && LacertaUltimatePose.CLIP.equals(c.sealClip());
    }

    /** 客户端看到她剑上的龙炎燃满了（剑身发光到顶、剑的位置记下来了）。 */
    static boolean flaring() {
        var level = Minecraft.getInstance().level;
        if (level == null) return false;
        for (var e : level.entitiesForRendering())
            if (e instanceof LacertaCompanion c && LacertaUltimatePoseShow.flare(c, 0) >= .99f && CrimsonOnBone.blade(c.getId()) != null) return true;
        return false;
    }

    /** 亮相里：主人挨一下不掉血，靶子被定住、还没挨打。 */
    static boolean shielded(ServerPlayer p, float foeHealth0) {
        float health = p.getHealth();
        p.hurtServer(p.level(), p.damageSources().generic(), 4);
        return p.getHealth() == health && Ultimates.cinematic(p) && foe != null && Ultimates.frozen(foe) && foeHealth() == foeHealth0;
    }

    /** 靶子周围几只会被定住、被拉、被挑飞的尸壳（血不厚，路上的轻伤打不死）。 */
    static void spawnExtras(ServerPlayer p) {
        removeExtras();
        double[][] at = {{-3.5, 4}, {3.8, 6}, {-1.5, 8.5}, {4.5, 2.5}};
        for (double[] xz : at) {
            Husk h = EntityType.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
            if (h == null) continue;
            h.setPersistenceRequired();
            h.setSilent(true);
            var hp = h.getAttribute(Attributes.MAX_HEALTH);
            if (hp != null) hp.setBaseValue(120);
            h.setHealth(120);
            h.snapTo(xz[0] + .5, FLOOR + 1, xz[1], 180, 0);
            p.level().addFreshEntity(h);
            extras.add(h);
        }
    }

    static void removeExtras() {
        extras.forEach(Mob::discard);
        extras.clear();
    }

    static ScenarioBuilder lacertaTeardown(ScenarioBuilder s, boolean ceiling) {
        s.teardown("清掉尸壳和天花板", ctx -> ctx.server().execute(() -> {
            removeExtras();
            if (ceiling) roof(ctx.server().overworld(), false);
        }));
        return ultimateTeardown(s);
    }

    /** 台子上方的天花板（铺满整个台子）。 */
    static void roof(ServerLevel level, boolean on) {
        for (int x = -14; x <= 15; x++)
            for (int z = -14; z <= 15; z++) level.setBlock(new BlockPos(x, CEILING, z), (on ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2);
    }

    @LDLRegisterClient(name = "lacerta_ultimate_pose", group = "lacerta_ultimate", registry = UIScenario.REGISTRY, environment = RegistrationEnvironment.DEV_ONLY)
    public static class Pose extends LacertaUltimateViews {
        private float health0;
        private int rocks0;
        private boolean posed;

        @Override
        public void define(ScenarioBuilder s) {
            ultimateStage(s).server("拉塞塔一个人、一个靶子", ctx -> {
                        callOnly(ctx.player(), Companions.LACERTA_DEF);
                        spawnFoe(ctx.player());
                    })
                    .waitUntilServer("站好了", ctx -> arrived(ctx.player(), 1)).ticks(10)
                    .step("记下碎岩", ctx -> rocks0 = LacertaUltimateFx.rocksSpawned())
                    .server("周围几只尸壳，下令", ctx -> {
                        spawnExtras(ctx.player());
                        health0 = foeHealth();
                        Ultimates.order(ctx.player(), "");
                        posed = posedFull(lacertaCast(ctx.player()));
                    })
                    .checkServer("单人奥义：亮相加完整的那一段", ctx -> posed && Ultimates.phase(ctx.player()) == UltimateChain.Phase.SINGLE)
                    .waitUntilServer("亮相里靶子被定住", ctx -> foe != null && Ultimates.frozen(foe))
                    .checkServer("亮相里主人不受伤、靶子还没挨打，她摆着亮相的动作", ctx -> shielded(ctx.player(), health0) && posing(ctx.player()))
                    .waitUntil("镜头在她身上", ctx -> UltimateFilm.playing() != null && CameraDirector.active())
                    .waitUntil("剑上的龙炎燃起来", ctx -> flaring())
                    .checkServer("还在亮相里，靶子没挨打", ctx -> {
                        UltimateCast cast = lacertaCast(ctx.player());
                        return cast != null && cast.posing() && foeHealth() == health0;
                    })
                    .waitUntilServer("亮相刚完", ctx -> {
                        UltimateCast cast = lacertaCast(ctx.player());
                        return cast != null && !cast.posing();
                    })
                    .checkServer("她还在出手，保护已经放开、靶子能动", ctx -> lacertaCast(ctx.player()) != null && !Ultimates.cinematic(ctx.player())
                            && foe != null && !Ultimates.frozen(foe))
                    .waitUntil("镜头交还给玩家", ctx -> UltimateFilm.playing() == null && !CameraDirector.active())
                    .waitUntilServer("在玩家视角里打中靶子", ctx -> foeHealth() < health0)
                    .waitUntilServer("演完回到常态", ctx -> Ultimates.phase(ctx.player()) == UltimateChain.Phase.IDLE)
                    .checkServer("露天跳满高度、一刻都没卡进方块", ctx -> LacertaUltimate.lastLift() >= 6.9 && LacertaUltimate.stuckTicks() == 0)
                    .check("碎岩崩了四五十块", ctx -> {
                        int rocks = LacertaUltimateFx.rocksSpawned() - rocks0;
                        return rocks >= 40 && rocks <= 60;
                    })
                    .server("她回到起手的地方，尸壳重新摆好，再放一次，慢放截帧", ctx -> {
                        Ultimates.reset(ctx.player());
                        CompanionEntity c = lacerta(ctx.player());
                        if (c != null) c.snapTo(LACERTA_SPOT.x, LACERTA_SPOT.y, LACERTA_SPOT.z, 0, 0);
                        spawnExtras(ctx.player());
                    })
                    .ticks(10)
                    .server("下令", ctx -> Ultimates.order(ctx.player(), ""))
                    .waitUntil("镜头在她身上", ctx -> UltimateFilm.playing() != null);
            film(s, "lacerta_pose", LacertaUltimatePose.POSE + 20, 3)
                    .waitUntilServer("演完回到常态", ctx -> Ultimates.phase(ctx.player()) == UltimateChain.Phase.IDLE)
                    .screenshot("lacerta_pose_after");
            lacertaTeardown(s, false);
        }
    }

    @LDLRegisterClient(name = "lacerta_ultimate_indoor", group = "lacerta_ultimate", registry = UIScenario.REGISTRY, environment = RegistrationEnvironment.DEV_ONLY)
    public static class Indoor extends LacertaUltimateViews {
        private float health0;

        @Override
        public void define(ScenarioBuilder s) {
            ultimateStage(s).server("头顶 4 格就是天花板；拉塞塔一个人、一个靶子", ctx -> {
                        roof(ctx.server().overworld(), true);
                        callOnly(ctx.player(), Companions.LACERTA_DEF);
                        spawnFoe(ctx.player());
                    })
                    .waitUntilServer("站好了", ctx -> arrived(ctx.player(), 1)).ticks(10)
                    .server("下令", ctx -> {
                        health0 = foeHealth();
                        Ultimates.order(ctx.player(), "");
                    })
                    .waitUntilServer("亮相定在蓄势的那一下", ctx -> {
                        UltimateCast cast = lacertaCast(ctx.player());
                        return cast != null && cast.age() >= LacertaUltimatePose.SET;
                    })
                    .screenshot("lacerta_pose_indoor_set")
                    .waitUntilServer("登穹到顶", ctx -> {
                        UltimateCast cast = lacertaCast(ctx.player());
                        return cast != null && cast.age() >= LacertaUltimatePose.POSE + LacertaUltimate.Beats.FULL.apex() + 1;
                    })
                    .screenshot("lacerta_pose_indoor_apex")
                    .waitUntilServer("演完", ctx -> Ultimates.phase(ctx.player()) == UltimateChain.Phase.IDLE)
                    .checkServer("压低了跳的高度，头顶没顶进天花板，一刻都没卡进方块", ctx -> LacertaUltimate.lastLift() > 0
                            && LacertaUltimate.lastLift() < 3 && LacertaUltimate.peakHead() <= CEILING + 1e-3 && LacertaUltimate.stuckTicks() == 0)
                    .checkServer("照样打中了靶子", ctx -> foeHealth() < health0)
                    .waitUntil("镜头回来了", ctx -> UltimateFilm.playing() == null && !CameraDirector.active());
            lacertaTeardown(s, true);
        }
    }

    @LDLRegisterClient(name = "lacerta_ultimate_relay", group = "lacerta_ultimate", registry = UIScenario.REGISTRY, environment = RegistrationEnvironment.DEV_ONLY)
    public static class Relay extends LacertaUltimateViews {
        private float health0;

        @Override
        public void define(ScenarioBuilder s) {
            ultimateStage(s).server("白梅和拉塞塔、一个靶子", ctx -> {
                        callOnly(ctx.player(), Companions.SHIRAUME_DEF, Companions.LACERTA_DEF);
                        spawnFoe(ctx.player());
                    })
                    .waitUntilServer("都站好了", ctx -> arrived(ctx.player(), 2)).ticks(10)
                    .server("白梅先放，拉塞塔排在后面", ctx -> {
                        Ultimates.order(ctx.player(), "shiraume");
                        Ultimates.order(ctx.player(), "lacerta");
                    })
                    .waitUntilServer("轮到拉塞塔：第二段，演的也是亮相加完整的那一段", ctx -> {
                        UltimateCast cast = lacertaCast(ctx.player());
                        if (cast == null) return false;
                        health0 = foeHealth();
                        return cast.stage().index() == 1 && posedFull(cast);
                    })
                    .waitUntilServer("她摆着亮相的动作", ctx -> posing(ctx.player()))
                    .waitUntil("本机放她的亮相", ctx -> {
                        UltimateFilm f = UltimateFilm.playing();
                        return f != null && "lacerta".equals(f.cast().key());
                    })
                    .screenshot("lacerta_pose_relay")
                    .waitUntilServer("她演完", ctx -> lacertaCast(ctx.player()) == null)
                    .checkServer("交还以后照样打中了靶子", ctx -> foeHealth() < health0);
            lacertaTeardown(s, false);
        }
    }

    @LDLRegisterClient(name = "lacerta_ultimate_gift", group = "lacerta_ultimate", registry = UIScenario.REGISTRY, environment = RegistrationEnvironment.DEV_ONLY)
    public static class Gift extends LacertaUltimateViews {
        private int pierced0, pierced1;

        @Override
        public void define(ScenarioBuilder s) {
            ultimateStage(s).server("拉塞塔和白梅、一个靶子", ctx -> {
                        callOnly(ctx.player(), Companions.LACERTA_DEF, Companions.SHIRAUME_DEF);
                        spawnFoe(ctx.player());
                    })
                    .waitUntilServer("都站好了", ctx -> arrived(ctx.player(), 2)).ticks(10)
                    .server("拉塞塔先放，白梅排在后面", ctx -> {
                        pierced0 = LacertaUltimate.Sunder.pierced();
                        Ultimates.order(ctx.player(), "lacerta");
                        Ultimates.order(ctx.player(), "shiraume");
                    })
                    .waitUntilServer("裂地打中了，靶子缠着龙炎", ctx -> foe != null && Dragonfire.burning(foe) && Ultimates.phase(ctx.player()) == UltimateChain.Phase.WINDOW)
                    .waitUntilServer("白梅接上并打中：吃到碎甲（穿甲、再缠一层龙炎）", ctx -> LacertaUltimate.Sunder.pierced() > pierced0)
                    .server("记下", ctx -> pierced1 = LacertaUltimate.Sunder.pierced())
                    .waitUntilServer("凑齐，进汇流", ctx -> Ultimates.phase(ctx.player()) == UltimateChain.Phase.CONVERGED)
                    // 按奥义键放最后一击由 ultimate_chain 测；这里只看碎甲管不管得到最后一击，直接在服务端下令
                    .server("放最后一击", ctx -> Ultimates.order(ctx.player(), ""))
                    .waitUntilServer("最后一击也吃到碎甲", ctx -> LacertaUltimate.Sunder.pierced() > pierced1)
                    .waitUntilServer("回到常态", ctx -> Ultimates.phase(ctx.player()) == UltimateChain.Phase.IDLE);
            lacertaTeardown(s, false);
        }
    }
}
