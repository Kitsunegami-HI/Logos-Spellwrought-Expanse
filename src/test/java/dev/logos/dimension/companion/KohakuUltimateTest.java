package dev.logos.dimension.companion;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.logos.dimension.client.companion.KohakuUltimateLook;
import dev.logos.dimension.ultimate.PosedUltimate;
import dev.logos.dimension.ultimate.UltimateChain;
import dev.logos.dimension.ultimate.UltimateDef;
import io.netty.buffer.Unpooled;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 琥珀奥义的纯逻辑（docs/KOHAKU_COMPANION.md 第 20 节）：档案是亮相加出手（{@code problems} 为空）、亮相的时间表、亮相以后那一版的拍子；
 * 旧过场的节拍和全屏后期的时间表（代码留着）、耗魔和回流、光敏、凝时的包、用到的动画。
 */
class KohakuUltimateTest {
    @Test void beatsFollowTheStoryboard() {
        KohakuUltimate.Beats f = KohakuUltimate.FULL;
        // 分镜稿：106 刻，Cut 7（第 75 刻）星辰花炸开时结算
        assertEquals(106, f.length());
        assertEquals(75, f.impact());
        assertTrue(f.length() <= UltimateDef.MAX_FULL);
        assertEquals(List.of(14, 27, 43, 55, 65, 75, 91), List.of(f.stop(), f.collapse(), f.palm(), f.flick(), f.shatter(), f.impact(), f.wipe()));
        for (KohakuUltimate.Beats b : List.of(KohakuUltimate.FULL, KohakuUltimate.CONDENSED)) {
            assertTrue(b.stop() < b.collapse() && b.collapse() < b.palm() && b.palm() < b.flick() && b.flick() <= b.touch()
                    && b.touch() < b.shatter() && b.shatter() < b.impact() && b.impact() < b.wipe() && b.wipe() < b.length(), b.toString());
            assertTrue(b.capture() >= b.stop() && b.capture() < b.collapse(), "抓帧在凝时那一镜里");
        }
        KohakuUltimate.Beats c = KohakuUltimate.CONDENSED;
        assertTrue(c.length() <= UltimateDef.MAX_CONDENSED, "缩短版约 2 秒");
        assertFalse(c.chant());
    }

    @Test void archiveIsThePoseThenTheAction() {
        UltimateDef d = KohakuCompanion.ULTIMATE;
        assertEquals(700, d.cooldown());
        assertEquals(280, d.mana());
        for (int stage = 0; stage < 4; stage++) {
            // 连携里每一位都演同一段：亮相 60 刻，交还以后第 12 刻出手
            var s = d.script(new UltimateChain.Stage(stage, false, 4));
            assertInstanceOf(PosedUltimate.class, s);
            PosedUltimate posed = (PosedUltimate) s;
            assertEquals(KohakuUltimatePose.POSE, s.pose());
            assertInstanceOf(KohakuUltimatePose.class, posed.posing());
            assertEquals(KohakuUltimate.AFTER_POSE, ((KohakuUltimate) posed.action()).beats());
            assertEquals(List.of(), UltimateDef.problems(s), "第 " + stage + " 段");
            assertEquals(60 + 12, s.impact());
            assertEquals(60 + 34, s.length());
        }
    }

    @Test void poseSettlesBeforeTheCameraLeaves() {
        // 凝出 → 抛起 → 接住 → 抬到下巴前；摆好以后镜头才开始往主人那边绕（交还前 6 刻）
        assertTrue(KohakuUltimatePose.CONDENSE < KohakuUltimatePose.FORMED && KohakuUltimatePose.FORMED < KohakuUltimatePose.TOSS
                && KohakuUltimatePose.TOSS < KohakuUltimatePose.CATCH && KohakuUltimatePose.CATCH < KohakuUltimatePose.POISED
                && KohakuUltimatePose.POISED < KohakuUltimatePose.SETTLED);
        assertTrue(KohakuUltimatePose.SETTLED <= KohakuUltimatePose.POSE - UltimateDef.HANDOFF - 6);
        assertTrue(KohakuUltimatePose.POSE >= 40 && KohakuUltimatePose.POSE <= 70, "一般 40–70 刻");
    }

    @Test void afterPoseBeatsReadInThePlayersView() {
        KohakuUltimate.Beats a = KohakuUltimate.AFTER_POSE;
        // 交还那一刻凝时（大阵转开），弹出、碎开、炸开、收手，比旧的两版都短
        assertEquals(0, a.stop());
        assertEquals(0, a.palm());
        assertTrue(a.touch() < a.shatter() && a.shatter() < a.impact() && a.impact() < a.wipe() && a.wipe() < a.length());
        assertTrue(a.length() <= UltimateDef.MAX_AFTER);
        assertFalse(a.chant());
        // 客户端按长度认出是哪一版
        assertEquals(KohakuUltimate.AFTER_POSE, KohakuUltimate.beats(a.length()));
        assertEquals(KohakuUltimate.CONDENSED, KohakuUltimate.beats(KohakuUltimate.CONDENSED.length()));
        assertEquals(KohakuUltimate.FULL, KohakuUltimate.beats(KohakuUltimate.FULL.length()));
    }

    @Test void refluxReturnsFortyPercentOfWhatWasPaid() {
        // 第一段：280 全价，回 112
        assertEquals(280, KohakuUltimate.cost(280, 0, 1));
        assertEquals(112, KohakuUltimate.refund(KohakuUltimate.cost(280, 0, 1)));
        // 第二段 85%：238，回 95
        assertEquals(238, KohakuUltimate.cost(280, 1, 1));
        assertEquals(95, KohakuUltimate.refund(238));
        // 前面有森之加护（再 × 0.75）：179，回 72
        assertEquals(179, KohakuUltimate.cost(280, 1, .75));
        assertEquals(72, KohakuUltimate.refund(179));
        assertEquals(0, KohakuUltimate.refund(0));
    }

    @Test void screenFollowsTheBeats() {
        KohakuUltimate.Beats f = KohakuUltimate.FULL;
        assertFalse(KohakuUltimateLook.at(f, 5, false).active(), "吟唱时没有自己的后期（只有过场的调色）");
        // 凝时第一拍反色；开了隐藏闪烁不反；缩短版不反
        assertEquals(1, KohakuUltimateLook.at(f, f.stop() + .2f, false).invert());
        assertEquals(0, KohakuUltimateLook.at(f, f.stop() + .2f, true).invert());
        assertEquals(0, KohakuUltimateLook.at(f, f.stop() + 1, false).invert());
        assertEquals(0, KohakuUltimateLook.at(KohakuUltimate.CONDENSED, .2f, false).invert());
        assertTrue(KohakuUltimateLook.at(f, f.stop() + .2f, true).ripple() >= 0, "不反色时波纹和色散照旧");
        // 抓帧以后用那一帧
        assertFalse(KohakuUltimateLook.at(f, f.stop() + .5f, false).frozen());
        assertTrue(KohakuUltimateLook.at(f, f.capture() + .1f, false).frozen());
        // 坍缩、晶石、裂纹、碎镜、飞散
        KohakuUltimateLook collapse = KohakuUltimateLook.at(f, f.collapse() + 8, false);
        assertTrue(collapse.collapse() > 0 && collapse.collapse() < 1 && collapse.centered());
        KohakuUltimateLook palm = KohakuUltimateLook.at(f, f.palm() + 2, false);
        assertEquals(1, palm.gem());
        assertFalse(palm.centered(), "掌中琥珀在她手边");
        assertFalse(palm.frozen(), "晶石后面是活的画面");
        assertEquals(0, palm.crack());
        assertTrue(KohakuUltimateLook.at(f, f.touch() + 3, false).crack() > 0);
        assertTrue(KohakuUltimateLook.at(f, f.touch() + .1f, false).glint() > .9f);
        assertEquals(1, KohakuUltimateLook.at(f, f.shatter() + 1, false).shatter());
        float burst = KohakuUltimateLook.at(f, f.impact() + 2, false).burst();
        assertTrue(burst > 0 && burst < 1);
        assertFalse(KohakuUltimateLook.at(f, f.impact() + KohakuUltimateLook.burstTicks(f), false).active(), "碎片飞散完就收");
        assertFalse(KohakuUltimateLook.at(f, f.wipe(), false).active());
    }

    @Test void atMostThreeFullScreenFlipsInAnySecond() {
        for (KohakuUltimate.Beats b : List.of(KohakuUltimate.FULL, KohakuUltimate.CONDENSED)) {
            for (boolean gentle : new boolean[]{false, true}) {
                float[] flips = KohakuUltimateLook.luminanceFlips(b, gentle);
                for (float from = 0; from <= b.length(); from += .5f) {
                    int n = 0;
                    for (float t : flips) if (t >= from && t < from + 20) n++;
                    assertTrue(n <= 3, b + " 第 " + from + " 刻起的一秒里 " + n + " 次");
                }
            }
        }
    }

    @Test void sealPayloadRoundTrips() {
        for (int ticks : new int[]{KohakuSeal.HELD, 0, 1, 70, 400}) {
            var buf = Unpooled.buffer();
            KohakuSeal.Payload.CODEC.encode(buf, new KohakuSeal.Payload(1234, ticks));
            assertEquals(new KohakuSeal.Payload(1234, ticks), KohakuSeal.Payload.CODEC.decode(buf));
        }
    }

    @Test void animationsSheUsesExist() throws Exception {
        try (var in = KohakuUltimateTest.class.getResourceAsStream("/assets/logos_dimension/geckolib/animations/entity/kohaku_companion.animation.json")) {
            assertNotNull(in);
            JsonObject anims = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("animations");
            for (String name : List.of("cast_ward", "cutin", "face_focus", "face_smug", "ult_pose")) assertTrue(anims.has(name), name);
            assertTrue(anims.getAsJsonObject("cutin").get("loop").getAsBoolean(), "托着琥珀的姿势要一直摆着");
            // 亮相：和亮相一样长，播完停住；左手在抛起、接住、摆好那几刻有关键帧；最后一帧接得上后面那一段的 cutin 和拄杖
            JsonObject pose = anims.getAsJsonObject("ult_pose");
            assertFalse(pose.get("loop").getAsBoolean());
            assertEquals(KohakuUltimatePose.POSE / 20.0, pose.get("animation_length").getAsDouble(), 1e-6);
            JsonObject bones = pose.getAsJsonObject("bones");
            JsonObject left = bones.getAsJsonObject("LeftArm").getAsJsonObject("rotation");
            for (int tick : new int[]{KohakuUltimatePose.TOSS, KohakuUltimatePose.CATCH, KohakuUltimatePose.SETTLED})
                assertTrue(left.keySet().stream().anyMatch(k -> Math.abs(Double.parseDouble(k) * 20 - tick) < 1e-6), "LeftArm 第 " + tick + " 刻");
            assertEquals(last(anims.getAsJsonObject("cutin").getAsJsonObject("bones").getAsJsonObject("LeftArm").get("rotation")), last(left));
            JsonObject hold = anims.getAsJsonObject("hold_mainhand#logos_dimension:companion_staffs").getAsJsonObject("bones");
            for (String bone : List.of("RightArm", "RightForeArm", "RightHand"))
                assertEquals(last(hold.getAsJsonObject(bone).get("rotation")), last(bones.getAsJsonObject(bone).get("rotation")), bone);
        }
    }

    /** 一条轨道最后一帧的角度（只有一个值的轨道就是它）。 */
    private static List<Double> last(com.google.gson.JsonElement channel) {
        com.google.gson.JsonArray v;
        if (channel.isJsonArray()) {
            v = channel.getAsJsonArray();
        } else {
            JsonObject keys = channel.getAsJsonObject();
            String end = keys.keySet().stream().max(java.util.Comparator.comparingDouble(Double::parseDouble)).orElseThrow();
            var k = keys.get(end);
            v = k.isJsonArray() ? k.getAsJsonArray() : k.getAsJsonObject().getAsJsonArray("post");
        }
        List<Double> out = new java.util.ArrayList<>();
        for (var e : v) out.add(Math.round(e.getAsDouble() * 1000) / 1000.0 + 0.0);
        return out;
    }
}
