package dev.logos.dimension;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 平原地表：一个一个群系做，先做长风草原。
 *
 * <p>这个测试同时守住"没有顺手改到别的群系"——其余五个草原群系必须还在用共享的
 * {@code meadow_floor}，直到各自的 PR 把它们换掉。
 */
class PlainsFloorTest {
    private static final String SILK="cloudsea_silk_folds";
    /** 还没做地表改造的草原群系：每做一个就从这里删掉一个。 */
    private static final String[] OTHER_PLAINS={
        "cloudsea_amber_whirls","cloudsea_blue_bell_steps","cloudsea_aurora_dunes"};

    private JsonObject data(String path)throws IOException{
        try(var input=getClass().getResourceAsStream("/data/logos_dimension/"+path+".json")){
            assertNotNull(input,path);
            return JsonParser.parseReader(new InputStreamReader(input,StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private List<String> vegetation(String biome)throws IOException{
        var list=new ArrayList<String>();
        for(var feature:data("worldgen/biome/"+biome).getAsJsonArray("features").get(9).getAsJsonArray())
            list.add(feature.getAsString());
        return list;
    }

    private Map<String,Integer> weights(String floor)throws IOException{
        var map=new LinkedHashMap<String,Integer>();
        for(var entry:data("worldgen/configured_feature/"+floor).getAsJsonObject("config")
                .getAsJsonObject("to_place").getAsJsonArray("entries")){
            var object=entry.getAsJsonObject();
            map.merge(object.getAsJsonObject("data").get("Name").getAsString(),object.get("weight").getAsInt(),Integer::sum);
        }
        return map;
    }

    @Test void silkFoldsHasItsOwnFloor()throws Exception{
        var ground=vegetation(SILK);
        assertTrue(ground.contains("logos_dimension:"+SILK+"_floor"),
            "长风草原应该引用自己的地表特征");
        assertFalse(ground.contains("logos_dimension:meadow_floor"),
            "长风草原不应再引用共享草地表");
    }

    /** 长风草原的招牌是草浪：高草成条、短草成片，条带反复交替；高草过半就会挡住视线，不再开阔。 */
    @Test void silkFoldsIsWavesOfGrass()throws Exception{
        var ground=vegetation(SILK);
        assertTrue(ground.indexOf("logos_dimension:"+SILK+"_floor")<ground.indexOf("logos_dimension:changfeng_scatter"),"先铺草浪，再补散草");
        var provider=data("worldgen/configured_feature/"+SILK+"_floor").getAsJsonObject("config").getAsJsonObject("to_place");
        assertEquals("minecraft:noise_provider",provider.get("type").getAsString());
        int tall=0,total=0,bands=0;String previous="";
        for(var state:provider.getAsJsonArray("states")){
            String name=state.getAsJsonObject().get("Name").getAsString();
            assertTrue(Set.of("minecraft:tall_grass","minecraft:short_grass").contains(name),"草浪里混进了 "+name);
            total++;if(name.equals("minecraft:tall_grass")){tall++;if(!name.equals(previous))bands++;}
            previous=name;
        }
        assertTrue(tall*4>=total&&tall*5<=total*2,"高草应占两成半到四成："+tall+"/"+total);
        assertTrue(bands>=6,"高草条带太少，看不出一道道草浪："+bands);
        var w=weights("changfeng_scatter");
        int all=w.values().stream().mapToInt(Integer::intValue).sum();
        int flowers=all-w.getOrDefault("minecraft:short_grass",0)-w.getOrDefault("minecraft:tall_grass",0);
        assertTrue(flowers>0&&flowers*10<=all,"野花只能零星点缀："+flowers+"/"+all);
    }

    /** 旷野丘陵是起伏草坡：草更碎、夹砾石与卷叶蕨，野花很少。 */
    @Test void dawnRibbonsIsARockyHillside()throws Exception{
        var ground=vegetation("cloudsea_dawn_ribbons");
        assertTrue(ground.contains("logos_dimension:cloudsea_dawn_ribbons_floor"),
            "旷野丘陵应该引用自己的地表特征");
        assertFalse(ground.contains("logos_dimension:meadow_floor"),
            "旷野丘陵不应再引用共享草地表");

        var w=weights("cloudsea_dawn_ribbons_floor");
        int grass=w.getOrDefault("logos_dimension:journey_meadow_grass",0);
        int shortGrass=w.getOrDefault("minecraft:short_grass",0);
        assertTrue(w.getOrDefault("minecraft:gravel",0)>0,"丘陵应该有砾石");
        assertTrue(w.getOrDefault("logos_dimension:journey_bracken",0)>0,"丘陵应该有卷叶蕨");
        assertTrue(grass+shortGrass>w.getOrDefault("minecraft:gravel",0)*4,
            "砾石不能压过草，否则不像丘陵而像碎石坡");
    }

    /** 野花先按连续噪声铺花带，再用草与少量点缀填空。 */
    @Test void roseDunesIsAFlowerMeadow()throws Exception{
        var ground=vegetation("cloudsea_rose_dunes");
        assertTrue(ground.contains("logos_dimension:cloudsea_rose_dunes_floor"),
            "野花草甸应该引用自己的地表特征");
        assertFalse(ground.contains("logos_dimension:meadow_floor"),
            "野花草甸不应再引用共享草地表");

        assertTrue(ground.indexOf("logos_dimension:cloudsea_rose_dunes_floor") < ground.indexOf("logos_dimension:wildflower_understory"),"先铺花带，再填林下草");
        var provider=data("worldgen/configured_feature/cloudsea_rose_dunes_floor").getAsJsonObject("config").getAsJsonObject("to_place");
        assertEquals("minecraft:noise_provider",provider.get("type").getAsString());
        var flowers=new HashSet<String>();
        for(var state:provider.getAsJsonArray("states")) flowers.add(state.getAsJsonObject().get("Name").getAsString());
        assertEquals(Set.of("logos_dimension:journey_meadow_daisies","logos_dimension:journey_meadow_bells"),flowers);
        assertTrue(weights("wildflower_understory").getOrDefault("logos_dimension:journey_fireweed",0)>0,"缺少少量柳兰点缀");
    }

    /** 删除矮草后必须使用原版 ID，并保留合并后的短草总权重。 */
    @Test void plainsShortGrassUsesVanillaRegistryId()throws Exception{
        for(var entry:Map.of("changfeng_scatter",84,"cloudsea_dawn_ribbons_floor",56).entrySet()){
            var w=weights(entry.getKey());
            assertEquals(entry.getValue(),w.get("minecraft:short_grass"),entry.getKey()+" 短草 ID 或总权重错误");
            assertFalse(w.containsKey("logos_dimension:short_grass"),"短草属于 minecraft 命名空间");
            assertFalse(w.containsKey("logos_dimension:journey_meadow_grass_short"),"不应再引用已删除的矮草");
        }
        assertEquals(58,weights("wildflower_understory").get("minecraft:short_grass"));
    }

    @Test void otherPlainsStillUseTheSharedFloor()throws Exception{
        for(String biome:OTHER_PLAINS)
            assertTrue(vegetation(biome).contains("logos_dimension:meadow_floor"),
                biome+" 这次不应该被改动");
    }

    @Test void floorPlacementUsesSoilScan()throws Exception{
        var placement=data("worldgen/placed_feature/"+SILK+"_floor").getAsJsonArray("placement");
        var types=new ArrayList<String>();
        for(var step:placement)types.add(step.getAsJsonObject().get("type").getAsString());
        assertTrue(types.contains("minecraft:environment_scan"),"缺少向下找土壤");
        assertTrue(types.contains("minecraft:biome"),"必须以群系过滤结尾");
        assertEquals("minecraft:biome",types.get(types.size()-1));
    }
}
