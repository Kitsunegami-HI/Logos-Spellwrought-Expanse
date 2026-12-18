package dev.logos.dimension.gametest;

import dev.logos.dimension.*;
import dev.logos.dimension.cloudsea.*;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 在独立样板中检查原版树形，并在自然生成的森林里验证高树。 */
public final class TallTreeGameTests {
    private static final DeferredRegister<Consumer<GameTestHelper>> FUNCTIONS=DeferredRegister.create(Registries.TEST_FUNCTION,LogosDimension.ID);
    private static final int MIN_TALL_FIR_HEIGHT = 22;
    public static final BlockPos STUDY=new BlockPos(1000000,245,1000000);
    public record Observation(BlockPos base,int height){}
    public static void register(IEventBus bus){
        var tests=Map.<String,Consumer<GameTestHelper>>of("tall_tree_shapes",TallTreeGameTests::shapes,"tall_tree_native_forest",TallTreeGameTests::natural);
        tests.forEach((name,test)->FUNCTIONS.register(name,()->test));FUNCTIONS.register(bus);
        bus.addListener((RegisterGameTestsEvent event)->{
            var env=event.registerEnvironment(LogosDimension.id("tall_trees"),new TestEnvironmentDefinition.AllOf());
            for(String name:tests.keySet())event.registerTest(LogosDimension.id(name),new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION,LogosDimension.id(name)),new TestData<>(env,Identifier.withDefaultNamespace("empty"),1600,0,true,Rotation.NONE,false,1,1,false,16)));
        });
    }
    public static void placeStudy(ServerLevel level){
        // A development/test gallery only. Production trees are placed solely by data features.
        for(int x=-30;x<=30;x++)for(int z=-14;z<=14;z++){
            level.setBlock(STUDY.offset(x,-1,z),Blocks.DIRT.defaultBlockState(),Block.UPDATE_CLIENTS);
            for(int y=0;y<=40;y++)level.setBlock(STUDY.offset(x,y,z),Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS);
        }
        var registry=level.registryAccess().lookupOrThrow(Registries.CONFIGURED_FEATURE);
        for(var pair:Map.of("tall_trees_cloudsea_ancient_beech",-15,"tall_trees_cloudsea_fir_heart",15).entrySet()){
            var feature=registry.getOrThrow(ResourceKey.create(Registries.CONFIGURED_FEATURE,LogosDimension.id(pair.getKey()))).value();
            if(!feature.place(level,level.getChunkSource().getGenerator(),RandomSource.create(14),STUDY.offset(pair.getValue(),0,0)))throw new IllegalStateException("Native tree failed gallery placement: "+pair.getKey());
        }
    }
    private static void shapes(GameTestHelper h){
        var level=Objects.requireNonNull(h.getLevel().getServer().getLevel(LogosDimension.CLOUDSEA));placeStudy(level);
        int[] logs={0,0},leaves={0,0},top={0,0};
        for(int x=-28;x<=28;x++)for(int z=-12;z<=12;z++)for(int y=0;y<=40;y++){
            var state=level.getBlockState(STUDY.offset(x,y,z));int i=x<0?0:1;
            if(state.is(CloudseaBlocks.TRUNKS.get(i==0?CloudseaBiome.ANCIENT_BEECH:CloudseaBiome.FIR_HEART).get())){logs[i]++;top[i]=Math.max(top[i],y);}
            if(state.is(CloudseaBlocks.LEAVES.get(i==0?CloudseaBiome.ANCIENT_BEECH:CloudseaBiome.FIR_HEART).get()))leaves[i]++;
        }
        h.assertTrue(top[0]>=15&&logs[0]>25&&leaves[0]>200,"Broadleaf crown or tall branches missing: "+Arrays.toString(top)+"/"+Arrays.toString(logs));
        h.assertTrue(top[1]>=21&&logs[1]>=88&&leaves[1]>200,"Giant conifer does not have a tall 2x2 trunk");
        System.out.println("TALL_TREE_GALLERY tops="+Arrays.toString(top)+" logs="+Arrays.toString(logs)+" leaves="+Arrays.toString(leaves));h.succeed();
    }
    public static Observation findNatural(ServerLevel level) {
        BlockPos nearest = NativeWorlds.locateBiome(level, CloudseaBiome.FIR_HEART.id());
        Observation best = survey(level, nearest);
        if (best.height() >= MIN_TALL_FIR_HEIGHT) return best;

        // 高树是稀疏特征，最近一处可能落在海湾边缘或狭窄谷地。另取相距较远的同群系样地，仍只检查自然生成。
        var chunks = level.getChunkSource();
        var source = chunks.getGenerator().getBiomeSource();
        var sampler = chunks.randomState().sampler();
        var biome = LogosDimension.id(CloudseaBiome.FIR_HEART.id());
        var sampled = new ArrayList<BlockPos>();
        sampled.add(nearest);
        for (int radius = 1024; radius <= 8192; radius += 1024) {
            for (int[] direction : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) {
                var result = source.findBiomeHorizontal(nearest.getX() + radius * direction[0], 96,
                        nearest.getZ() + radius * direction[1], 768, 32, b -> b.is(biome),
                        RandomSource.create(level.getSeed()), true, sampler);
                if (result == null) continue;
                BlockPos at = result.getFirst();
                if (sampled.stream().anyMatch(p -> p.distManhattan(at) < 192)) continue;
                sampled.add(at);
                Observation candidate = survey(level, at);
                if (candidate.height() > best.height()) best = candidate;
                if (best.height() >= MIN_TALL_FIR_HEIGHT || sampled.size() >= 9) return best;
            }
        }
        return best;
    }

    private static Observation survey(ServerLevel level, BlockPos at) {
        Observation best = new Observation(at, 0);
        var trunk = CloudseaBlocks.TRUNKS.get(CloudseaBiome.FIR_HEART).get();
        int minX = at.getX() - 48, maxX = at.getX() + 47;
        int minZ = at.getZ() - 48, maxZ = at.getZ() + 47;
        // 高度图不生成缺少的区块，先加载这块有界的样地。
        for (int x = minX >> 4; x <= maxX >> 4; x++)
            for (int z = minZ >> 4; z <= maxZ >> 4; z++) level.getChunk(x, z);
        var pos = new BlockPos.MutableBlockPos();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
                int run = 0;
                for (int y = top; y > top - 55 && level.getBlockState(pos.set(x, y, z)).is(trunk); y--) run++;
                if (run > best.height()) best = new Observation(new BlockPos(x, top - run + 1, z), run);
            }
        }
        return best;
    }
    private static void natural(GameTestHelper h){
        var level=Objects.requireNonNull(h.getLevel().getServer().getLevel(LogosDimension.CLOUDSEA));var tree=findNatural(level);
        h.assertTrue(tree.height() >= MIN_TALL_FIR_HEIGHT, "远行大陆的冷杉林样地未找到 22 格高的自然树：" + tree);
        System.out.println("TALL_NATIVE " + tree);
        h.succeed();
    }
    private TallTreeGameTests(){}
}
