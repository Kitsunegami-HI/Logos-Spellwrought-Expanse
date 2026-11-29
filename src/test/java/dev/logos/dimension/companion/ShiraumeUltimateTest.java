package dev.logos.dimension.companion;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.logos.dimension.ryuka.FoxMarks;
import dev.logos.dimension.ultimate.UltimateChain;
import dev.logos.dimension.ultimate.UltimateDef;
import dev.logos.dimension.ultimate.UltimateScript;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 白梅的奥义「狐嫁入 · 水镜形代断」（docs/SHIRAUME_COMPANION.md 第 11 节）的纯逻辑：现在的写法是居合亮相接在玩家视角里的出手前面，
 * 合亮相的规矩（{@code UltimateDef.problems} 是空的）、连携里第几位都是同一段、亮相和出手的时间表；旧过场两版的节拍还对得上分镜稿；
 * 横斩、逆袈裟的接触落在居合那一刻；伤害和狐火蚀骨的算术；用到的动作都在她的动画文件里；名字中英文都改了。
 */
class ShiraumeUltimateTest {
    private static JsonObject read(String path) throws Exception {
        try (var in = ShiraumeUltimateTest.class.getResourceAsStream(path)) {
            assertNotNull(in, path);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test void poseFollowsTheRules() {
        for (int index = 0; index < 4; index++) {
            UltimateScript s = ShiraumeCompanion.ULTIMATE.script(new UltimateChain.Stage(index, false, 4));
            assertEquals(List.of(), UltimateDef.problems(s), "第 " + index + " 段");
            assertEquals(ShiraumeUltimatePose.POSE, s.pose(), "连携里每一位都演同一段亮相");
            assertEquals(ShiraumeUltimatePose.POSE + ShiraumeUltimate.POSED.impact(), s.impact());
            assertEquals(ShiraumeUltimatePose.POSE + ShiraumeUltimate.POSED.length(), s.length());
        }
    }

    @Test void poseTimeline() {
        int pose = ShiraumeUltimatePose.POSE;
        // 一般 40–70 刻；刀在交还以前好好凝出来、沉到底以后还停得住一阵
        assertTrue(pose >= 40 && pose <= 70, "亮相 " + pose + " 刻");
        assertTrue(ShiraumeUltimatePose.IGNITE + CompanionBlade.MANIFEST < ShiraumeUltimatePose.SETTLED);
        assertTrue(pose - UltimateDef.HANDOFF - ShiraumeUltimatePose.SETTLED >= 15, "沉到底以后停住至少 15 刻再交还");
        ShiraumeUltimate.Beats b = ShiraumeUltimate.POSED;
        assertTrue(b.posed() && b.condensed());
        // 交还以后：一交还就贴纸牵丝，拔刀、收刀，因果在收刀后落下
        assertTrue(b.bound() == 0 && 0 < b.release() && b.release() < b.slash() && b.slash() < b.sheathe() && b.sheathe() < b.impact());
        assertTrue(b.impact() - b.sheathe() <= 4, "收刀「咔哒」以后马上落下");
        assertTrue(b.impact() < b.wipe() && b.wipe() < b.length());
    }

    @Test void theRisingDrawLandsOnTheIaidoBeat() {
        // 逆袈裟（ryuka_gyaku）的接触在动作 0.58 秒；从 0.4 秒接着播
        ShiraumeUltimate.Beats b = ShiraumeUltimate.POSED;
        double contact = b.release() + (.58 - ShiraumeUltimate.GYAKU_FROM) / ShiraumeUltimate.GYAKU_RATE * 20;
        assertEquals(b.slash(), contact, .5);
    }

    @Test void poseClipMatchesTheServer() throws Exception {
        JsonObject clip = read("/assets/logos_dimension/geckolib/animations/entity/shiraume_companion.animation.json").getAsJsonObject("animations")
                .getAsJsonObject(ShiraumeUltimatePose.ANIMATION);
        assertNotNull(clip);
        assertEquals(ShiraumeUltimatePose.POSE / 20.0, clip.get("animation_length").getAsDouble(), 1e-6);
        assertEquals("hold_on_last_frame", clip.get("loop").getAsString());
        JsonObject bones = clip.getAsJsonObject("bones");
        for (String bone : List.of("Weapon", "RightArm", "LeftArm", "AllBody", "Tail", "Plume01_01", "Plume09_01")) assertTrue(bones.has(bone), bone);
    }

    @Test void sheathRunsBackFromHerLeftHip() {
        Vec3 feet = new Vec3(0, 64, 0), south = new Vec3(0, 0, 1);
        Vec3 hilt = ShiraumeUltimatePose.sheath(feet, south, 1.5, 0), tip = ShiraumeUltimatePose.sheath(feet, south, 1.5, 1);
        // 面朝南，左手边是东（x 大）；刀尖在刀柄后面、更低
        assertTrue(hilt.x > 0 && tip.z < hilt.z && tip.y < hilt.y, hilt + " " + tip);
    }

    @Test void fullFollowsTheStoryboard() {
        ShiraumeUltimate.Beats b = ShiraumeUltimate.FULL;
        // 分镜稿：107 刻，Cut 7 第 78 刻结算；各镜的起点
        assertEquals(107, b.length());
        assertEquals(78, b.impact());
        assertEquals(List.of(13, 28, 41, 55, 67, 78, 93), List.of(b.dive(), b.blow(), b.bind(), b.draw(), b.burn(), b.impact(), b.wipe()));
        assertTrue(b.length() <= UltimateDef.MAX_FULL);
        assertFalse(b.condensed());
    }

    @Test void condensedKeepsTheMirrorTheCutTheShatterAndTheSlash() {
        ShiraumeUltimate.Beats b = ShiraumeUltimate.CONDENSED;
        assertTrue(b.length() <= UltimateDef.MAX_CONDENSED);
        assertTrue(b.condensed());
        assertEquals(-1, b.blowAt());
        // 没有吹纸、封影：形代一进斩纸那一镜就贴着
        assertEquals(b.draw(), b.bound());
        assertTrue(b.wipe() - b.impact() >= 8, "因果斩那一镜至少 8 刻");
        assertTrue(b.length() - b.wipe() >= 8, "擦镜至少 8 刻");
    }

    @Test void beatsAreInOrder() {
        for (ShiraumeUltimate.Beats b : List.of(ShiraumeUltimate.FULL, ShiraumeUltimate.CONDENSED)) {
            assertTrue(0 < b.drop() && b.drop() < b.dive(), b.toString());
            assertTrue(b.dive() < b.rolled() && b.rolled() <= b.draw(), b.toString());
            if (!b.condensed()) assertTrue(b.rolled() <= b.blow() && b.blow() < b.blowAt() && b.blowAt() < b.bind() && b.bind() < b.bound()
                    && b.bound() < b.draw(), b.toString());
            assertTrue(b.manifest() > b.dive() && b.manifest() + CompanionBlade.MANIFEST < b.slash(), "流火在居合之前凝好：" + b);
            assertTrue(b.draw() <= b.slash() && b.slash() < b.burn() && b.burn() < b.sheathe(), b.toString());
            assertTrue(b.sheathe() < b.impact() && b.impact() - b.sheathe() >= 5, "破镜至少 5 刻：" + b);
            assertTrue(b.impact() < b.wipe() && b.wipe() < b.length(), b.toString());
        }
    }

    @Test void theHorizontalCutLandsOnTheIaidoBeat() {
        // 横斩（ryuka_yoko）的接触在动作 0.79 秒，按 2.2 倍播
        for (ShiraumeUltimate.Beats b : List.of(ShiraumeUltimate.FULL, ShiraumeUltimate.CONDENSED)) {
            double contact = b.swing() + .79 * 20 / CompanionBlade.ATTACK_SPEED;
            assertEquals(b.slash(), contact, .5, b.toString());
        }
    }

    @Test void damage() {
        // 五段居合：一刀 × 5 × 0.8
        assertEquals(20, ShiraumeUltimate.slashes(5), 1e-4);
        // 满印引爆至少是平常五枚印爆开的那一下
        assertEquals(FoxMarks.BURST, ShiraumeUltimate.burst(5), 1e-4);
        assertEquals(60, ShiraumeUltimate.burst(20), 1e-4);
        assertEquals(7.5f, ShiraumeUltimate.splash(5), 1e-4);
        // 狐火蚀骨 +25%
        assertEquals(125, ShiraumeUltimate.corroded(100), 1e-3);
        assertTrue(ShiraumeUltimate.MARK_LIFE > dev.logos.dimension.ultimate.UltimateChain.WINDOW, "残樱狐印挂得比接力窗口久");
    }

    @Test void handAndPuddleAreInFrontOfHer() {
        Vec3 feet = new Vec3(10, 64, -3), south = new Vec3(0, 0, 1);
        Vec3 hand = ShiraumeUltimate.handOf(feet, south, 1.5);
        assertTrue(hand.z > feet.z && hand.y > feet.y + .8 && hand.y < feet.y + 1.5, hand.toString());
        // 面朝南，右手边是西（x 小）
        assertTrue(hand.x < feet.x, hand.toString());
        Vec3 puddle = ShiraumeUltimate.puddleOf(feet, south);
        assertEquals(feet.y, puddle.y, 1e-9);
        assertEquals(1.35, puddle.z - feet.z, 1e-9);
    }

    @Test void movesExistInHerAnimationFile() throws Exception {
        JsonObject anims = read("/assets/logos_dimension/geckolib/animations/entity/shiraume_companion.animation.json").getAsJsonObject("animations");
        for (String name : List.of("face_kitsune", "act_proud", "cast_foxfire_r", "ryuka_idle", "ryuka_yoko", "ryuka_gyaku", ShiraumeUltimatePose.ANIMATION))
            assertTrue(anims.has(name), name);
    }

    @Test void nameIsRenamed() throws Exception {
        assertEquals("狐嫁入 · 水镜形代断", read("/assets/logos_dimension/lang/zh_cn.json").get("ultimate.logos_dimension.shiraume.name").getAsString());
        assertTrue(read("/assets/logos_dimension/lang/en_us.json").get("ultimate.logos_dimension.shiraume.name").getAsString().startsWith("Fox's Wedding"));
    }
}
