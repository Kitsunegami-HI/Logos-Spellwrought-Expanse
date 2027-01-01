package dev.logos.dimension;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** 冰川沿用气候格点，不能吞掉温带群系；冰层与动画使用原版数据格式。 */
class GlacierDataTest {
    private static final String BIOME = "logos_dimension:cloudsea_frost_spires";

    private JsonObject json(String path) throws Exception {
        try (var in = getClass().getResourceAsStream("/" + path)) {
            assertNotNull(in, path);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test void frozenCoastUsesExistingColdClimatePoints() throws Exception {
        var generator = json("data/logos_dimension/dimension/cloudsea.json").getAsJsonObject("generator");
        assertEquals("minecraft:noise", generator.get("type").getAsString());
        var points = new HashSet<String>();
        int coast = 0;
        for (var e : generator.getAsJsonObject("biome_source").getAsJsonArray("biomes")) {
            var row = e.getAsJsonObject();
            var p = row.getAsJsonObject("parameters");
            assertTrue(points.add(p.toString()), "重复气候参数：" + p);
            if (p.get("temperature").isJsonArray()) continue;
            if (p.get("temperature").getAsDouble() == -.8 && p.get("continentalness").getAsDouble() == -.6) {
                assertEquals("logos_dimension:glacier_coast", row.get("biome").getAsString());
                coast++;
            }
            if (row.get("biome").getAsString().equals(BIOME)) {
                assertTrue(p.get("temperature").getAsDouble() <= -.4, "冰川占到温带");
            }
        }
        assertEquals(75, coast, "最冷海域必须连片分配，不能按湿度或山脊切成碎块");
        var preset = json("fixtures/journey-world-preset.json");
        assertEquals(generator, preset.getAsJsonObject("dimensions").getAsJsonObject("logos_dimension:cloudsea").getAsJsonObject("generator"));
    }

    @Test void icebergsAndIceSeamsStayNativeAndBiomeBound() throws Exception {
        var b = json("data/logos_dimension/worldgen/biome/glacier_coast.json");
        var features = b.getAsJsonArray("features");
        assertEquals("minecraft:iceberg_packed", features.get(2).getAsJsonArray().get(0).getAsString());
        assertEquals("minecraft:iceberg_blue", features.get(2).getAsJsonArray().get(1).getAsString());
        assertTrue(b.get("temperature").getAsDouble() + .16 < .15, "夏季不应融成普通海岸");
        var cf = json("data/logos_dimension/worldgen/configured_feature/glacier_mana_seams.json");
        assertEquals("minecraft:ore", cf.get("type").getAsString());
        for (var target : cf.getAsJsonObject("config").getAsJsonArray("targets")) {
            var t = target.getAsJsonObject();
            assertTrue(java.util.Set.of("minecraft:packed_ice", "minecraft:blue_ice", "logos_dimension:glacial_ice", "logos_dimension:stratified_ice", "logos_dimension:deep_glacial_ice", "logos_dimension:dense_glacial_ice").contains(t.getAsJsonObject("target").get("block").getAsString()));
            assertEquals("logos_dimension:magic_ice", t.getAsJsonObject("state").get("Name").getAsString());
        }
        var placement = json("data/logos_dimension/worldgen/placed_feature/glacier_mana_seams.json").getAsJsonArray("placement");
        assertEquals("minecraft:biome", placement.get(placement.size() - 1).getAsJsonObject().get("type").getAsString());
        assertEquals(BIOME, json("data/logos_dimension/tags/worldgen/biome/glacial_biomes.json").getAsJsonArray("values").get(0).getAsString());
    }

    @Test void glacierUsesItsOwnVanillaDensityAndTransparentIce() throws Exception {
        var router = json("data/logos_dimension/worldgen/noise_settings/journey.json").getAsJsonObject("noise_router");
        assertEquals("logos_dimension:glacier/terrain", router.get("final_density").getAsString());
        assertEquals("logos_dimension:glacier/depth", router.get("depth").getAsString());
        assertEquals("logos_dimension:glacier/surface", router.get("preliminary_surface_level").getAsString());
        for (String field : new String[]{"terrain", "body", "top", "gate", "cracks", "surface", "depth", "original"})
            assertNotNull(json("data/logos_dimension/worldgen/density_function/glacier/" + field + ".json"));
        for (String material : new String[]{"glacial_ice", "stratified_ice", "deep_glacial_ice", "glacial_till"}) {
            var model = json("assets/logos_dimension/models/block/" + material + ".json");
            assertEquals("minecraft:block/cube_column", model.get("parent").getAsString());
            if (!material.equals("glacial_till")) assertEquals("neoforge:translucent", model.get("render_type").getAsString());
            try (var in = getClass().getResourceAsStream("/assets/logos_dimension/textures/block/" + material + ".png")) {
                assertNotNull(in);
                var image = ImageIO.read(in);
                assertEquals(16, image.getWidth()); assertEquals(16, image.getHeight());
                if (!material.equals("glacial_till")) for (int y=0;y<16;y++) for (int x=0;x<16;x++)
                    assertTrue((image.getRGB(x,y) >>> 24) < 255, "新增冰不能用不透明像素画成石头");
            }
        }
        var tags = json("data/logos_dimension/tags/worldgen/biome/glacial_biomes.json").getAsJsonArray("values");
        assertEquals(3, tags.size(), "冰海、冰原与山谷冰川都需要原版冻结");
    }

    /** 透明冰只能是表层：冰芯不透明；雪必须是整块，薄雪层会替换地面并留下浅坑。 */
    @Test void clearIceIsOnlyASkinOverDenseIce() throws Exception {
        var sequence = json("data/logos_dimension/worldgen/noise_settings/journey.json").getAsJsonObject("surface_rule").getAsJsonArray("sequence");
        int found = 0;
        for (var e : sequence) {
            var rule = e.getAsJsonObject();
            if (!rule.has("if_true") || !rule.getAsJsonObject("if_true").has("biome_is")) continue;
            String biome = rule.getAsJsonObject("if_true").get("biome_is").toString();
            if (!biome.contains("glacier_") && !biome.contains(BIOME)) continue;
            found++;
            String text = rule.toString();
            assertFalse(text.contains("\"minecraft:snow\""), biome + " 又用了薄雪层");
            assertTrue(text.contains("minecraft:above_preliminary_surface"), biome + " 的裂隙与冰洞会积雪");
            var ice = rule.getAsJsonObject("then_run").getAsJsonArray("sequence").get(0).getAsJsonObject().getAsJsonObject("then_run").getAsJsonArray("sequence");
            var core = ice.get(ice.size() - 1).getAsJsonObject();
            assertEquals("logos_dimension:dense_glacial_ice", core.getAsJsonObject("result_state").get("Name").getAsString());
        }
        assertEquals(3, found);
        try (var in = getClass().getResourceAsStream("/assets/logos_dimension/textures/block/dense_glacial_ice.png")) {
            assertNotNull(in);
            var image = ImageIO.read(in);
            for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) assertEquals(255, image.getRGB(x, y) >>> 24);
        }
        assertFalse(json("assets/logos_dimension/models/block/dense_glacial_ice.json").has("render_type"));
    }

    @Test void manaIceIsTransparentSixFaceCubeWithSixteenPixelAnimation() throws Exception {
        var model = json("assets/logos_dimension/models/block/magic_ice.json");
        assertEquals("minecraft:block/cube_all", model.get("parent").getAsString());
        assertEquals("neoforge:translucent", model.get("render_type").getAsString());
        var animation = json("assets/logos_dimension/textures/block/magic_ice.png.mcmeta").getAsJsonObject("animation");
        assertEquals(16, animation.get("width").getAsInt());
        assertEquals(16, animation.get("height").getAsInt());
        assertTrue(animation.get("interpolate").getAsBoolean());
        try (var in = getClass().getResourceAsStream("/assets/logos_dimension/textures/block/magic_ice.png")) {
            assertNotNull(in);
            var image = ImageIO.read(in);
            assertEquals(16, image.getWidth());
            assertEquals(256, image.getHeight());
            boolean changed = false;
            int opaque = 0;
            for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                if ((image.getRGB(x, y) >>> 24) == 255) opaque++;
                changed |= image.getRGB(x, y) != image.getRGB(x, y + 64);
            }
            assertEquals(0, opaque, "魔冰不能变成不透明色块");
            assertTrue(changed, "魔力纹路动画没有变化");
        }
    }
}
