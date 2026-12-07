package dev.logos.dimension.client;

import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.*;
import dev.logos.dimension.*;
import dev.logos.dimension.cloudsea.JourneySeasons;
import java.util.TreeMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

/** 真实原版噪声生成的浅水泽原：量水面、水深和泥岛，检查洞穴地面没被铺上草皮和泥巴，再拍一张。不放置或改动方块。 */
@LDLRegisterClient(name = "shallow_marsh_natural", group = "shallow_marsh", registry = UIScenario.REGISTRY, environment = RegistrationEnvironment.DEV_ONLY)
public class ShallowMarshNaturalView implements UIScenario {
    private static final ResourceKey<Biome> MARSH = ResourceKey.create(Registries.BIOME, LogosDimension.id("cloudsea_shallow_marsh"));
    private static final int HALF = 32;
    private BlockPos center;
    /** 噪声普查：±4096 格内每 32 格一点，泽原点的数目、地面在海平面以下（会被灌水）的数目、地面高度分布。 */
    private int sampled, wetSampled;
    private final TreeMap<Integer, Integer> grounds = new TreeMap<>();
    private int columns, water, islands, dryPits, offLevel, grassUnderwater, caveSkin;
    private final TreeMap<Integer, Integer> depths = new TreeMap<>();

    @Override public void configure(ScenarioOptions o) { o.tags("shallow_marsh", "native_worldgen").defaultTimeoutMs(180000).scenarioTimeoutMs(300000); }

    /** 64×64 样地里属于泽原的每一列：顶上是水（睡莲下面也算水）还是露出的地面，水深几格，水底和洞穴地面是什么。 */
    private void measure(ServerLevel level) {
        int sea = level.getSeaLevel();
        columns = water = islands = dryPits = offLevel = grassUnderwater = caveSkin = 0;
        depths.clear();
        for (int x = center.getX() - HALF; x < center.getX() + HALF; x++) for (int z = center.getZ() - HALF; z < center.getZ() + HALF; z++) {
            int floor = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z) - 1;
            var ground = new BlockPos(x, floor, z);
            if (!level.getBiome(ground.above()).is(MARSH)) continue;
            columns++;
            int top = floor + 1;
            while (!level.getFluidState(new BlockPos(x, top, z)).isEmpty()) top++;
            if (top > floor + 1) {
                water++;
                depths.merge(top - floor - 1, 1, Integer::sum);
                if (top != sea) offLevel++;
                if (level.getBlockState(ground).is(Blocks.GRASS_BLOCK)) grassUnderwater++;
            } else if (floor >= sea - 1) islands++;
            else dryPits++;
            for (int y = level.getMinY() + 8; y < floor - 12; y++) {
                var s = level.getBlockState(new BlockPos(x, y, z));
                if ((s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.MUD)) && level.getBlockState(new BlockPos(x, y + 1, z)).isAir()) caveSkin++;
            }
        }
        System.out.println("SHALLOW_MARSH " + center + " columns=" + columns + " water=" + water + " islands=" + islands + " dryPits=" + dryPits
                + " offLevel=" + offLevel + " grassUnderwater=" + grassUnderwater + " caveSkin=" + caveSkin + " depths=" + depths);
    }

    /** 不生成区块，用噪声直接算泽原各处的地面高度；挑周围最湿的一点做样地。 */
    private BlockPos survey(ServerLevel level) {
        var generator = level.getChunkSource().getGenerator();
        var random = level.getChunkSource().randomState();
        var source = generator.getBiomeSource();
        var sampler = random.sampler();
        int sea = level.getSeaLevel(), step = 32, half = 4096 / step;
        var wet = new java.util.HashMap<Long, Boolean>();
        sampled = wetSampled = 0;
        grounds.clear();
        for (int iz = -half; iz < half; iz++) for (int ix = -half; ix < half; ix++) {
            int x = ix * step, z = iz * step;
            if (!source.getNoiseBiome(x >> 2, sea >> 2, z >> 2, sampler).is(MARSH)) continue;
            int top = generator.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, random);
            sampled++;
            grounds.merge(top - 1, 1, Integer::sum);
            boolean flooded = top <= sea - 1;
            if (flooded) wetSampled++;
            wet.put(net.minecraft.world.level.ChunkPos.pack(ix, iz), flooded);
        }
        BlockPos best = null;
        int bestScore = -1;
        for (var e : wet.entrySet()) {
            int ix = net.minecraft.world.level.ChunkPos.getX(e.getKey()), iz = net.minecraft.world.level.ChunkPos.getZ(e.getKey()), score = 0;
            for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++)
                if (wet.getOrDefault(net.minecraft.world.level.ChunkPos.pack(ix + dx, iz + dz), false)) score++;
            if (score > bestScore) { bestScore = score; best = new BlockPos(ix * step, sea, iz * step); }
        }
        System.out.println("SHALLOW_MARSH survey marshSamples=" + sampled + " flooded=" + wetSampled + " groundY=" + grounds);
        return best;
    }

    private int shallow() {
        int n = 0;
        for (var e : depths.entrySet()) if (e.getKey() <= 3) n += e.getValue();
        return n;
    }

    @Override public void define(ScenarioBuilder s) {
        s.setGameMode(GameType.CREATIVE).runCommand("difficulty peaceful")
            .step("泽原镜头", ctx -> { var mc = Minecraft.getInstance(); mc.options.hideGui = true; mc.options.renderDistance().set(8); mc.options.fov().set(70); mc.options.broadcastOptions(); })
            .server("定位自然浅水泽原", ctx -> {
                var level = ctx.server().getLevel(LogosDimension.CLOUDSEA);
                center = survey(level);
                if (center == null) throw new IllegalStateException("±4096 格内没有浅水泽原");
                for (int dz = -HALF; dz <= HALF; dz += 16) for (int dx = -HALF; dx <= HALF; dx += 16) level.getChunk(center.offset(dx, 0, dz));
                measure(level);
                level.clockManager().setTotalTicks(level.registryAccess().lookupOrThrow(Registries.WORLD_CLOCK).getOrThrow(JourneySeasons.CLOCK), 6000);
                level.getWeatherData().setRaining(false); level.getWeatherData().setThundering(false);
                DimensionTravel.teleport(ctx.player(), level, center.getBottomCenter().add(0, 10, 0), 135, 30);
                ctx.player().getAbilities().flying = true; ctx.player().onUpdateAbilities();
            })
            .waitUntil("泽原区块已到达", ctx -> { var mc = Minecraft.getInstance(); return mc.level != null && mc.level.dimension().equals(LogosDimension.CLOUDSEA) && mc.level.hasChunk(center.getX() >> 4, center.getZ() >> 4); })
            .ticks(160)
            .checkServer("仍为原版噪声生成器", ctx -> NativeWorlds.vanilla(ctx.player().level()))
            .checkServer("整片泽原大半泡在水里", ctx -> wetSampled * 10 >= sampled * 7)
            .checkServer("样地大半是泽原", ctx -> columns >= HALF * HALF * 2)
            .checkServer("泽原大半泡在水里", ctx -> water * 2 >= columns)
            .checkServer("水面都在海平面", ctx -> offLevel == 0)
            .checkServer("低于海平面的地方没有干坑", ctx -> dryPits * 50 <= columns)
            .checkServer("水深多在一到三格", ctx -> shallow() * 10 >= water * 9)
            .checkServer("水底是泥巴而不是草皮", ctx -> grassUnderwater == 0)
            .checkServer("洞穴地面没有草皮和泥巴", ctx -> caveSkin == 0)
            .screenshot("shallow_marsh_natural")
            .teardown("恢复界面", ctx -> Minecraft.getInstance().options.hideGui = false);
    }
}
