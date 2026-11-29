package dev.logos.dimension.client;

import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.*;
import dev.logos.dimension.client.camera.CameraDirector;
import dev.logos.dimension.client.ultimate.UltimateClient;
import dev.logos.dimension.client.ultimate.UltimateFilm;
import dev.logos.dimension.companion.CompanionEntity;
import dev.logos.dimension.companion.ShiraumeCompanion;
import dev.logos.dimension.companion.ShiraumeUltimate;
import dev.logos.dimension.companion.ShiraumeUltimatePose;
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
 * 实际客户端检查白梅的奥义「狐嫁入 · 水镜形代断」（docs/SHIRAUME_COMPANION.md 第 11 节），一组 {@code shiraume_ultimate}。
 * 同 {@link UltimateViews} 的白瓷台：靶子在台子后面，旁边再站两只不动的尸壳（被纸形代贴住、吃溅射）。
 * <ul>
 * <li>{@code shiraume_ultimate_pose}：只有她一位，单人放一次：亮相里主人不受伤、靶子定住、还没挨打，她摆着居合架势、刀在腰间凝出来；
 *     镜头交还以后保护放开，她在玩家视角里拔刀、收刀，因果斩打中靶子、两边吃到溅射，单人不挂印。再放一次，放慢到每秒 3 刻逐刻截帧
 *     （{@code shiraume_pose_NNN}），拿 tools/frames_to_gif.py 拼成动图看镜头稳不稳、交还顺不顺。</li>
 * <li>{@code shiraume_ultimate_second}：她和精灵公主，公主先放、她排在后面，是连携第二段：演的是同一段亮相（不是缩短版）。</li>
 * <li>{@code shiraume_ultimate_relay}：她先放，出手时把「狐火蚀骨」交出去（靶子身上转着残樱狐印），接着公主放：
 *     打中带印的靶子时伤害 ×1.25、二次引爆，印散了。</li>
 * </ul>
 */
public abstract class ShiraumeUltimateViews extends UltimateViews {
    /** 靶子两边各一只，都在溅射范围里。 */
    static final List<Vec3> SIDES = List.of(new Vec3(-1.4, FLOOR + 1, 5.6), new Vec3(2.3, FLOOR + 1, 5.4));
    static final List<Husk> sides = new ArrayList<>();
    static float[] sideHealth = new float[0];

    @Override
    public void configure(ScenarioOptions o) {
        o.tags("shiraume_ultimate").defaultTimeoutMs(90_000).scenarioTimeoutMs(300_000);
    }

    static void spawnSides(ServerPlayer p) {
        removeSides();
        for (Vec3 at : SIDES) {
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
            sides.add(h);
        }
        sideHealth = new float[sides.size()];
        for (int i = 0; i < sides.size(); i++) sideHealth[i] = sides.get(i).getHealth();
    }

    static void removeSides() {
        for (Husk h : sides) h.discard();
        sides.clear();
    }

    /** 旁边的每一只都掉血了（吃到溅射）。 */
    static boolean sidesHurt() {
        if (sides.isEmpty()) return false;
        for (int i = 0; i < sides.size(); i++) if (sides.get(i).getHealth() >= sideHealth[i]) return false;
        return true;
    }

    static @Nullable UltimateCast castOf(ServerPlayer p, int index) {
        CompanionEntity c = out(p, index);
        return c == null ? null : Ultimates.cast(c);
    }

    static ScenarioBuilder shiraumeTeardown(ScenarioBuilder s) {
        s.teardown("清掉两边的靶子", ctx -> ctx.server().execute(ShiraumeUltimateViews::removeSides));
        return ultimateTeardown(s);
    }

    @LDLRegisterClient(name = "shiraume_ultimate_pose", group = "shiraume_ultimate", registry = UIScenario.REGISTRY, environment = RegistrationEnvironment.DEV_ONLY)
    public static class Pose extends ShiraumeUltimateViews {
        private float health0;

        @Override
        public void define(ScenarioBuilder s) {
            ultimateStage(s).server("白梅一位、三只靶子", ctx -> {
                        call(ctx.player(), 1);
                        spawnFoe(ctx.player());
                        spawnSides(ctx.player());
                    })
                    .waitUntilServer("站好了", ctx -> arrived(ctx.player(), 1)).ticks(10)
                    .server("下令", ctx -> {
                        health0 = foeHealth();
                        Ultimates.order(ctx.player(), "");
                    })
                    .checkServer("新写法：亮相 60 刻，交还以后第 16 刻出手，单人", ctx -> {
                        UltimateCast cast = castOf(ctx.player(), 0);
                        return cast != null && cast.pose() == ShiraumeUltimatePose.POSE && !cast.condensed()
                                && cast.script().impact() == ShiraumeUltimatePose.POSE + ShiraumeUltimate.POSED.impact()
                                && Ultimates.phase(ctx.player()) == UltimateChain.Phase.SINGLE;
                    })
                    .waitUntilServer("亮相里靶子被定住", ctx -> foe != null && Ultimates.frozen(foe))
                    .checkServer("亮相里主人不受伤，靶子还没挨打", ctx -> {
                        float health = ctx.player().getHealth();
                        ctx.player().hurtServer(ctx.player().level(), ctx.player().damageSources().generic(), 4);
                        return ctx.player().getHealth() == health && Ultimates.cinematic(ctx.player()) && foeHealth() == health0;
                    })
                    .waitUntil("镜头在她身上", ctx -> UltimateFilm.playing() != null && CameraDirector.active())
                    .waitUntilServer("流火在腰间凝出来了，摆着居合的架势", ctx -> {
                        UltimateCast cast = castOf(ctx.player(), 0);
                        return out(ctx.player(), 0) instanceof ShiraumeCompanion c && c.bladeShown() && cast != null && cast.posing();
                    })
                    .waitUntilServer("亮相刚完", ctx -> {
                        UltimateCast cast = castOf(ctx.player(), 0);
                        return cast != null && !cast.posing();
                    })
                    .checkServer("她还在出手，保护已经放开、靶子能动、还没挨打", ctx -> performing(ctx.player(), 0) && !Ultimates.cinematic(ctx.player())
                            && foe != null && !Ultimates.frozen(foe) && foeHealth() == health0)
                    .waitUntil("镜头交还给玩家", ctx -> UltimateFilm.playing() == null && !CameraDirector.active())
                    .waitUntilServer("在玩家视角里打中靶子，两边的也吃到溅射", ctx -> foeHealth() < health0 && sidesHurt())
                    .waitUntilServer("演完回到常态", ctx -> Ultimates.phase(ctx.player()) == UltimateChain.Phase.IDLE)
                    .checkServer("单人奥义不交馈赠：靶子身上没有残樱狐印", ctx -> foe != null && !ShiraumeUltimate.marked(foe))
                    .server("再放一次，慢放截帧", ctx -> {
                        Ultimates.reset(ctx.player());
                        Ultimates.order(ctx.player(), "");
                    })
                    .waitUntil("镜头在她身上", ctx -> UltimateFilm.playing() != null);
            film(s, "shiraume_pose", ShiraumeUltimatePose.POSE + ShiraumeUltimate.POSED.length() + 4, 3)
                    .waitUntil("放完，镜头回来了", ctx -> UltimateFilm.playing() == null && !CameraDirector.active() && UltimateClient.showing() == 0);
            shiraumeTeardown(s);
        }
    }

    @LDLRegisterClient(name = "shiraume_ultimate_second", group = "shiraume_ultimate", registry = UIScenario.REGISTRY, environment = RegistrationEnvironment.DEV_ONLY)
    public static class Second extends ShiraumeUltimateViews {
        private float health0;

        @Override
        public void define(ScenarioBuilder s) {
            ultimateStage(s).server("白梅和精灵公主、一个靶子", ctx -> {
                        call(ctx.player(), 2);
                        spawnFoe(ctx.player());
                    })
                    .waitUntilServer("都站好了", ctx -> arrived(ctx.player(), 2)).ticks(10)
                    .server("公主先放，白梅排在后面", ctx -> {
                        Ultimates.order(ctx.player(), "elf_princess");
                        Ultimates.order(ctx.player(), "shiraume");
                    })
                    .checkServer("白梅排上了", ctx -> Ultimates.queued(ctx.player()).equals(List.of("shiraume")))
                    .waitUntilServer("轮到白梅：连携第二段，演的是同一段亮相", ctx -> {
                        UltimateCast cast = castOf(ctx.player(), 0);
                        if (cast == null) return false;
                        health0 = foeHealth();
                        return cast.stage().index() == 1 && !cast.condensed() && cast.pose() == ShiraumeUltimatePose.POSE
                                && cast.script().length() == ShiraumeUltimatePose.POSE + ShiraumeUltimate.POSED.length();
                    })
                    .waitUntil("她的亮相在本机放", ctx -> UltimateFilm.playing() != null && CameraDirector.active())
                    .waitUntilServer("打中靶子", ctx -> foeHealth() < health0);
            shiraumeTeardown(s);
        }
    }

    @LDLRegisterClient(name = "shiraume_ultimate_relay", group = "shiraume_ultimate", registry = UIScenario.REGISTRY, environment = RegistrationEnvironment.DEV_ONLY)
    public static class Relay extends ShiraumeUltimateViews {
        private int corroded;

        @Override
        public void define(ScenarioBuilder s) {
            ultimateStage(s).server("白梅和精灵公主、一个靶子", ctx -> {
                        call(ctx.player(), 2);
                        spawnFoe(ctx.player());
                    })
                    .waitUntilServer("都站好了", ctx -> arrived(ctx.player(), 2)).ticks(10)
                    .server("白梅先放", ctx -> {
                        corroded = ShiraumeUltimate.corroded();
                        Ultimates.order(ctx.player(), "shiraume");
                    })
                    .waitUntilServer("出手：靶子身上挂上残樱狐印", ctx -> foe != null && ShiraumeUltimate.marked(foe))
                    .screenshot("shiraume_ult_marked")
                    .waitUntilServer("白梅演完", ctx -> !performing(ctx.player(), 0))
                    .server("接精灵公主", ctx -> Ultimates.order(ctx.player(), "elf_princess"))
                    .waitUntilServer("公主打中带印的靶子：加伤、二次引爆，印散了", ctx -> ShiraumeUltimate.corroded() > corroded
                            && foe != null && !ShiraumeUltimate.marked(foe))
                    .screenshot("shiraume_ult_corroded");
            shiraumeTeardown(s);
        }
    }
}
