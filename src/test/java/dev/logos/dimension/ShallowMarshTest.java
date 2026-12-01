package dev.logos.dimension;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 浅水泽原（docs/SHALLOW_MARSH.md）的气候盒子、压平遮罩和含水层。
 *
 * <p>第一版的盒子取不到，泽原靠奇异度全范围在盒子外面抢地，九成以上铺在没压平的原地形上；
 * 第二版的遮罩只和格点比，泽原旁边的长风草原被压平淹进水里。这里钉住修好以后的几条规矩。
 */
class ShallowMarshTest {
    private static final String BIOME = "logos_dimension:cloudsea_shallow_marsh";
    private static final String[] AXES = {"temperature", "humidity", "continentalness", "erosion", "weirdness"};

    private JsonElement data(String path) throws IOException {
        try (var input = getClass().getResourceAsStream("/data/logos_dimension/" + path)) {
            return JsonParser.parseReader(new InputStreamReader(Objects.requireNonNull(input, path), StandardCharsets.UTF_8));
        }
    }

    private JsonArray climate() throws IOException {
        return data("dimension/cloudsea.json").getAsJsonObject().getAsJsonObject("generator")
                .getAsJsonObject("biome_source").getAsJsonArray("biomes");
    }

    private static double[] range(JsonElement value) {
        return value.isJsonArray()
                ? new double[]{value.getAsJsonArray().get(0).getAsDouble(), value.getAsJsonArray().get(1).getAsDouble()}
                : new double[]{value.getAsDouble(), value.getAsDouble()};
    }

    private static boolean isRange(JsonObject p) {
        for (String axis : AXES) if (p.get(axis).isJsonArray()) return true;
        return false;
    }

    private static boolean surface(JsonObject p) {
        return !p.has("depth") || (!p.get("depth").isJsonArray() && p.get("depth").getAsDouble() == 0);
    }

    private JsonObject marsh() throws IOException {
        for (var e : climate()) {
            var entry = e.getAsJsonObject();
            if (entry.get("biome").getAsString().equals(BIOME)) return entry.getAsJsonObject("parameters");
        }
        return fail("浅水泽原不在气候表里");
    }

    /** 和长风草原一样：盒子离每个单值格点至少 0.3，也不和其他区间相交。 */
    @Test void marshKeepsRoomFromEveryClimatePoint() throws IOException {
        var box = marsh();
        int points = 0;
        for (var e : climate()) {
            var entry = e.getAsJsonObject();
            var p = entry.getAsJsonObject("parameters");
            if (entry.get("biome").getAsString().equals(BIOME) || !surface(p)) continue;
            double squared = 0;
            boolean overlap = true;
            for (String axis : AXES) {
                double[] a = range(box.get(axis)), b = range(p.get(axis));
                double gap = Math.max(0, Math.max(a[0] - b[1], b[0] - a[1]));
                squared += gap * gap;
                overlap &= gap == 0;
            }
            if (isRange(p)) assertFalse(overlap, "浅水泽原和区间条目相交：" + entry.get("biome"));
            else {
                points++;
                assertTrue(Math.sqrt(squared) >= .3, "浅水泽原的盒子贴得离格点太近：" + entry);
            }
        }
        assertTrue(points > 1000, "气候表里应有完整的单值格点");
    }

    /** 区间条目在别的轴上距离为 0，奇异度取全范围或不加 offset，就会在盒子外面大片抢地。 */
    @Test void marshDoesNotReachForEveryWeirdness() throws IOException {
        var box = marsh();
        double[] weirdness = range(box.get("weirdness"));
        assertTrue(weirdness[1] - weirdness[0] <= 1, "奇异度不能取全范围");
        assertTrue(box.get("offset").getAsDouble() > .2, "需要 offset 把泽原限制在离格点足够远的地方");
    }

    /** 遮罩要和每一个区间条目各比一次，否则泽原旁边的长风草原会被当成泽原压平。 */
    @Test void flatteningMaskWeighsEveryRangeEntry() throws IOException {
        int ranges = 0;
        for (var e : climate()) {
            var entry = e.getAsJsonObject();
            var p = entry.getAsJsonObject("parameters");
            if (!entry.get("biome").getAsString().equals(BIOME) && surface(p) && isRange(p)) ranges++;
        }
        int clamps = count(data("worldgen/density_function/shallow_marsh/region.json"), "minecraft:clamp");
        assertEquals(1 + ranges, clamps, "遮罩应有一项格点、每个区间条目一项；加了区间条目后重跑 tools/shallow_marsh.py");
    }

    /** 原版含水层只在「预估地表 + 8」处还在海平面以下时才按海平面灌水。 */
    @Test void preliminarySurfaceLetsTheAquiferFlood() throws IOException {
        int sea = data("worldgen/noise_settings/journey.json").getAsJsonObject().get("sea_level").getAsInt();
        var target = data("worldgen/density_function/shallow_marsh/surface.json").getAsJsonObject()
                .getAsJsonObject("argument").getAsJsonObject("argument2").getAsJsonObject("argument2");
        assertEquals("minecraft:add", target.get("type").getAsString(), target.toString());
        double base = target.get("argument1").getAsDouble();
        double swing = target.getAsJsonObject("argument2").get("argument1").getAsDouble();
        assertTrue(base + swing + 8 < sea, "预估地表最高 " + (base + swing) + "，加 8 不低于海平面 " + sea + "，泽原灌不上水");
    }

    /** mul 只在第一个参数为 0 时跳过第二个：权重放前面，泽原外不算泽原的地形噪声。 */
    @Test void terrainSkipsTheMarshNoiseOutsideTheMarsh() throws IOException {
        var terrain = data("worldgen/density_function/shallow_marsh/terrain.json").getAsJsonObject();
        var marshPart = terrain.getAsJsonObject("argument2");
        assertEquals("minecraft:mul", marshPart.get("type").getAsString());
        assertEquals(0, count(marshPart.get("argument1"), "minecraft:noise"), "遮罩要放在 mul 的第一个参数");
        assertEquals(1, count(marshPart.get("argument2"), "minecraft:noise"));
    }

    /** 和原版沼泽一样只管预估地表以上，下面洞穴的地面不铺草皮和泥巴。 */
    @Test void surfaceRuleStaysAboveThePreliminarySurface() throws IOException {
        for (var e : data("worldgen/noise_settings/journey.json").getAsJsonObject().getAsJsonObject("surface_rule").getAsJsonArray("sequence")) {
            var rule = e.getAsJsonObject();
            var condition = rule.getAsJsonObject("if_true");
            if (condition == null || !condition.get("type").getAsString().equals("minecraft:biome")
                    || !condition.getAsJsonArray("biome_is").contains(new JsonPrimitive(BIOME))) continue;
            var inner = rule.getAsJsonObject("then_run");
            assertEquals("minecraft:above_preliminary_surface", inner.getAsJsonObject("if_true").get("type").getAsString());
            return;
        }
        fail("没有浅水泽原的地表规则");
    }

    private static int count(JsonElement node, String type) {
        if (node.isJsonObject()) {
            var object = node.getAsJsonObject();
            int n = object.has("type") && object.get("type").isJsonPrimitive() && object.get("type").getAsString().equals(type) ? 1 : 0;
            for (var entry : object.entrySet()) n += count(entry.getValue(), type);
            return n;
        }
        if (node.isJsonArray()) {
            int n = 0;
            for (var part : node.getAsJsonArray()) n += count(part, type);
            return n;
        }
        return 0;
    }
}
