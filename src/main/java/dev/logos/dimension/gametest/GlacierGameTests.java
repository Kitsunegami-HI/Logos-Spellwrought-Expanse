package dev.logos.dimension.gametest;

import dev.logos.dimension.DimensionBlocks;
import dev.logos.dimension.LogosDimension;
import dev.logos.dimension.NativeWorlds;
import dev.logos.dimension.glacier.Glacier;
import dev.logos.runtime.Casting;
import dev.logos.runtime.Effects;
import dev.logos.runtime.PlayerMagic;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 真实玩家经过原版 aiStep：皮革、施法、热源与护盾必须挡住同一套冻结，而非只改检测函数。 */
public final class GlacierGameTests {
    private static final DeferredRegister<Consumer<GameTestHelper>> FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, LogosDimension.ID);

    public static void register(IEventBus bus) {
        var tests = Map.<String, Consumer<GameTestHelper>>of(
                "glacier_native_freezing", GlacierGameTests::nativeFreezing,
                "glacier_leather", GlacierGameTests::leather,
                "glacier_heat", GlacierGameTests::heat,
                "glacier_shield", GlacierGameTests::shield,
                "glacier_fire_spell", GlacierGameTests::fireSpell,
                "glacier_scope", GlacierGameTests::scope,
                "glacier_ice", GlacierGameTests::ice,
                "glacier_generation", GlacierGameTests::generation);
        tests.forEach((name, test) -> FUNCTIONS.register(name, () -> test));
        FUNCTIONS.register(bus);
        bus.addListener((RegisterGameTestsEvent event) -> {
            var env = event.registerEnvironment(LogosDimension.id("glacier"), new TestEnvironmentDefinition.AllOf());
            for (String name : tests.keySet()) event.registerTest(LogosDimension.id(name), new FunctionGameTestInstance(
                    ResourceKey.create(Registries.TEST_FUNCTION, LogosDimension.id(name)),
                    new TestData<>(env, Identifier.withDefaultNamespace("empty"), 800, 0, true, Rotation.NONE, false, 1, 1, false, 32)));
        });
    }

    private static ServerLevel level(GameTestHelper h) {
        return java.util.Objects.requireNonNull(h.getLevel().getServer().getLevel(LogosDimension.CLOUDSEA));
    }

    /** 测试用独立冰台，放在当前测试位置对应的远方区块，互不共享热源或群系修改。 */
    private static ServerPlayer player(GameTestHelper h) {
        var level = level(h);
        BlockPos test = h.absolutePos(BlockPos.ZERO);
        BlockPos at = new BlockPos(100008 + Math.floorMod(test.getX(), 10000) * 16, 280, 100008 + Math.floorMod(test.getZ(), 10000) * 16);
        var chunk = level.getChunkAt(at);
        var biome = level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(ResourceKey.create(Registries.BIOME, LogosDimension.id("cloudsea_frost_spires")));
        chunk.fillBiomesFromNoise((x, y, z, sampler) -> biome, level.getChunkSource().randomState().sampler());
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-3, -1, -3), at.offset(3, 3, 3)))
            level.setBlockAndUpdate(p, p.getY() == 279 ? Blocks.PACKED_ICE.defaultBlockState() : Blocks.AIR.defaultBlockState());
        var player = ExplosionGameTests.player(h, Vec3.ZERO, 0);
        player.teleportTo(level, at.getX() + .5, at.getY(), at.getZ() + .5, Set.of(), 0, 0, true);
        player.hasChangedDimension();
        player.connection.markClientLoaded();
        player.setNoGravity(true);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setTicksFrozen(0);
        player.tickCount = 0;
        return player;
    }

    /** 不额外调用冻结方法，逐次运行原版生物逻辑；固定位置以免假玩家自己走出样地。 */
    private static void steps(ServerPlayer p, int ticks) {
        Vec3 at = p.position();
        for (int i = 0; i < ticks; i++) {
            p.setDeltaMovement(Vec3.ZERO);
            p.aiStep();
            p.snapTo(at.x, at.y, at.z, 0, 0);
            p.tickCount++;
        }
    }

    private static void close(ServerPlayer p) { p.level().getServer().getPlayerList().remove(p); }

    private static void nativeFreezing(GameTestHelper h) {
        var p = player(h);
        try {
            double speed = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
            steps(p, 140);
            h.assertTrue(p.isFullyFrozen() && !p.isInPowderSnow, "离开细雪方块的冰川环境没有累积原版冻结");
            h.assertTrue(Math.abs(p.getAttributeValue(Attributes.MOVEMENT_SPEED) - (speed - .05)) < .001, "没有沿用原版结霜减速");
            steps(p, 40);
            h.assertTrue(Math.abs(p.getHealth() - 19) < .001, "冻伤没有沿用原版每四十刻一点生命值");
        } finally { close(p); }
        h.succeed();
    }

    private static void leather(GameTestHelper h) {
        var p = player(h);
        try {
            var pieces = Map.of(EquipmentSlot.HEAD, Items.LEATHER_HELMET, EquipmentSlot.CHEST, Items.LEATHER_CHESTPLATE,
                    EquipmentSlot.LEGS, Items.LEATHER_LEGGINGS, EquipmentSlot.FEET, Items.LEATHER_BOOTS);
            for (var e : pieces.entrySet()) {
                p.setItemSlot(e.getKey(), new ItemStack(e.getValue()));
                p.setTicksFrozen(100);
                steps(p, 50);
                h.assertTrue(!p.canFreeze() && p.getTicksFrozen() == 0, "单件皮革未免冻并消霜：" + e.getKey());
                p.setItemSlot(e.getKey(), ItemStack.EMPTY);
            }
            p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            steps(p, 10);
            h.assertTrue(p.getTicksFrozen() == 10, "铁甲错误地等同于皮革保暖");
        } finally { close(p); }
        h.succeed();
    }

    private static void heat(GameTestHelper h) {
        var p = player(h);
        var level = p.level();
        var origin = p.blockPosition();
        try {
            var near = origin.offset(2, 0, 0);
            for (var block : new net.minecraft.world.level.block.Block[]{Blocks.TORCH, Blocks.LANTERN, Blocks.LAVA, Blocks.MAGMA_BLOCK}) {
                level.setBlockAndUpdate(near, block.defaultBlockState());
                h.assertTrue(Glacier.hasHeat(p), "两格内的热源没有供暖：" + block);
                level.setBlockAndUpdate(near, Blocks.AIR.defaultBlockState());
            }
            level.setBlockAndUpdate(near, Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.LIT, false));
            h.assertTrue(!Glacier.hasHeat(p), "熄灭营火仍供暖");
            level.setBlockAndUpdate(near, Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.LIT, true));
            h.assertTrue(Glacier.hasHeat(p), "燃烧营火不供暖");
            p.setTicksFrozen(140);
            steps(p, 1);
            h.assertTrue(p.getTicksFrozen() == 0 && p.getHealth() == 20, "热源没有在冻伤检查前清除冰霜");
            level.setBlockAndUpdate(near, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(origin.offset(3, 0, 0), Blocks.MAGMA_BLOCK.defaultBlockState());
            h.assertTrue(!Glacier.hasHeat(p), "超过两格的热源仍供暖");
            level.setBlockAndUpdate(origin.offset(3, 0, 0), Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(near, Blocks.FURNACE.defaultBlockState());
            h.assertTrue(!Glacier.hasHeat(p), "熄灭炉子仍供暖");
            level.setBlockAndUpdate(near, Blocks.FURNACE.defaultBlockState().setValue(BlockStateProperties.LIT, true));
            h.assertTrue(Glacier.hasHeat(p), "点燃炉子不供暖");
        } finally { close(p); }
        h.succeed();
    }

    private static void shield(GameTestHelper h) {
        var p = player(h);
        try {
            Effects.shield(p, 10);
            p.setTicksFrozen(140);
            steps(p, 40);
            h.assertTrue(p.getTicksFrozen() == 0 && p.getAbsorptionAmount() == 10 && p.getHealth() == 20, "法术护盾未挡住冻结");
            p.setAbsorptionAmount(0);
            steps(p, 10);
            h.assertTrue(p.getTicksFrozen() == 10, "护盾耗尽后的残留属性仍免寒");
        } finally { close(p); }
        h.succeed();
    }

    private static void fireSpell(GameTestHelper h) {
        var p = player(h);
        var nearby = ExplosionGameTests.player(h, Vec3.ZERO, 0);
        var far = ExplosionGameTests.player(h, Vec3.ZERO, 0);
        for (var other : new ServerPlayer[]{nearby, far}) {
            double dx = other == nearby ? 2 : 2.05;
            other.teleportTo(p.level(), p.getX() + dx, p.getY(), p.getZ(), Set.of(), 0, 0, true);
            other.hasChangedDimension(); other.connection.markClientLoaded(); other.setNoGravity(true);
        }
        PlayerMagic.of(p).mana = 1000;
        p.setTicksFrozen(100); nearby.setTicksFrozen(100);
        var normal = Casting.cast(p, Casting.compile("(spell :name \"非火测试\" (damage caster 0.1 arcane))"), null, null);
        h.assertTrue(normal != null && !Glacier.protectedFromCold(p), "非火术式错误地免寒");
        // 射线范围一格、面前无人，on-hit 不执行；也必须在出手时立刻免寒，不能等火焰命中。
        var inst = Casting.cast(p, Casting.compile("(spell :name \"冰川余温测试\" :mana 20 (ray :range 1 (on-hit (damage target 1 fire))))"), null, null);
        p.clearFire();
        h.assertTrue(inst != null && Glacier.protectedFromCold(p) && Glacier.protectedFromCold(nearby), "实际施火焰魔法没有保护施法者与两格内玩家");
        h.assertTrue(p.getTicksFrozen() == 0 && nearby.getTicksFrozen() == 0, "施法没有立即消除冰霜");
        h.assertTrue(!Glacier.protectedFromCold(far), "五秒免寒超出两格范围");
        h.runAfterDelay(90, () -> Glacier.fireNode(inst));
        h.runAfterDelay(99, () -> h.assertTrue(Glacier.protectedFromCold(p), "五秒余温提前结束"));
        h.runAfterDelay(101, () -> {
            try {
                p.clearFire();
                h.assertTrue(!Glacier.protectedFromCold(p), "同一术式回调反复延长余温，或超过五秒仍免寒");
                h.succeed();
            } finally { close(p); close(nearby); close(far); }
        });
    }

    private static void scope(GameTestHelper h) {
        var p = player(h);
        try {
            p.setGameMode(GameType.CREATIVE);
            h.assertTrue(!Glacier.exposed(p), "创造模式仍受冰川寒冷");
            p.setGameMode(GameType.SURVIVAL);
            p.setTicksFrozen(100);
            var ordinary = p.level().registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(ResourceKey.create(Registries.BIOME, LogosDimension.id("cloudsea_silk_folds")));
            p.level().getChunkAt(p.blockPosition()).fillBiomesFromNoise((x, y, z, sampler) -> ordinary, p.level().getChunkSource().randomState().sampler());
            steps(p, 50);
            h.assertTrue(!Glacier.exposed(p) && p.getTicksFrozen() == 0, "离开冰原后没有按原版消霜");
        } finally { close(p); }
        h.succeed();
    }

    private static void ice(GameTestHelper h) {
        var level = h.getLevel();
        var player = ExplosionGameTests.player(h, Vec3.ZERO, 0);
        var blocks = java.util.List.of(DimensionBlocks.MAGIC_ICE.get(), DimensionBlocks.GLACIAL_ICE.get(), DimensionBlocks.STRATIFIED_ICE.get(), DimensionBlocks.DEEP_GLACIAL_ICE.get());
        var silk = new ItemStack(Items.IRON_PICKAXE);
        silk.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH), 1);
        for (int i=0; i<blocks.size(); i++) {
            var ice = blocks.get(i); var state = ice.defaultBlockState();
            var pos = h.absolutePos(new BlockPos(2+i*2,3,3));
            h.assertTrue(ice instanceof net.minecraft.world.level.block.IceBlock && state.isRandomlyTicking(), "新增冰未继承原版融化");
            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            var normal = net.minecraft.world.level.block.Block.getDrops(state,level,pos,null,player,new ItemStack(Items.IRON_PICKAXE));
            var precision = net.minecraft.world.level.block.Block.getDrops(state,level,pos,null,player,silk);
            h.assertTrue(normal.isEmpty() && precision.size()==1 && precision.getFirst().is(ice.asItem()), "精准采集掉落不是冰本身");
            level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
            ice.playerDestroy(level,player,pos,state,null,new ItemStack(Items.IRON_PICKAXE));
            h.assertTrue(level.getBlockState(pos).is(Blocks.WATER), "无精准采集破坏后没有变水");
            level.setBlockAndUpdate(pos,ice.defaultBlockState());
            level.setBlockAndUpdate(pos.above(),Blocks.GLOWSTONE.defaultBlockState());
        }
        close(player);
        // 测试服务器不限速跑刻，光照仍在后台传播；等待实际亮度，不能假定四十刻后必定就绪。
        h.startSequence().thenWaitUntil(RealTimeWait.paced(() -> {
            for(int i=0;i<blocks.size();i++) {
                var pos=h.absolutePos(new BlockPos(2+i*2,3,3));
                h.assertTrue(level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK,pos)>11,
                        "融化样板的照明未更新："+level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK,pos));
            }
        })).thenExecute(() -> {
            for(int i=0;i<blocks.size();i++) {
                var pos=h.absolutePos(new BlockPos(2+i*2,3,3));
                // 等光照时原版随机刻也可能已经融化，重新放冰后直接验证一次真实随机刻。
                level.setBlockAndUpdate(pos,blocks.get(i).defaultBlockState());
                level.getBlockState(pos).randomTick(level,pos,level.getRandom());
                h.assertTrue(level.getBlockState(pos).is(Blocks.WATER), "强光下没有像原版冰一样融化："+blocks.get(i));
            }
        }).thenSucceed();
    }

    /** 自然生成样地，不用 fillbiome；确认能定位，且真实区块内有冰层并没有泥土壳。 */
    private static void generation(GameTestHelper h) {
        var level = level(h);
        var generator = level.getChunkSource().getGenerator();
        var sampler = level.getChunkSource().randomState().sampler();
        BlockPos at = null;
        // 最近的冰川也可能是没有冰山的海冰。这里另找内陆山地，验证厚冰层而不是碰运气找海上冰山。
        search: for (int radius = 0; radius <= 14000; radius += 128) for (int x = -radius; x <= radius; x += 128) for (int z = -radius; z <= radius; z += Math.abs(x) == radius || radius == 0 ? 128 : 2 * radius) {
            var climate = sampler.sample(x >> 2, 24, z >> 2);
            double t = net.minecraft.world.level.biome.Climate.unquantizeCoord(climate.temperature());
            double c = net.minecraft.world.level.biome.Climate.unquantizeCoord(climate.continentalness());
            double e = net.minecraft.world.level.biome.Climate.unquantizeCoord(climate.erosion());
            double w = net.minecraft.world.level.biome.Climate.unquantizeCoord(climate.weirdness());
            if (c < .66 || e > -.42 || !(t <= -.74 || t <= -.35 && Math.abs(w) >= .27)) continue;
            int y = generator.getBaseHeight(x, z, net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, level, level.getChunkSource().randomState());
            // 高处是岩壁；取谷底冰舌的高度，才能检查冰体分层。
            if (y < 90 || y > 125) continue;
            var biome = generator.getBiomeSource().getNoiseBiome(x >> 2, y >> 2, z >> 2, sampler);
            if (biome.is(Glacier.BIOMES)) { at = new BlockPos(x, y, z); break search; }
        }
        h.assertTrue(at != null, "无法定位自然山地冰川");
        int packed = 0, blue = 0, magic = 0, dense = 0, clear = 0, thinSnow = 0;
        for (int x = -24; x <= 24; x += 4) for (int z = -24; z <= 24; z += 4) for (int y = 59; y < 256; y++) {
            var pos = new BlockPos(at.getX() + x, y, at.getZ() + z);
            if (!level.getBiome(pos).is(Glacier.BIOMES)) continue;
            var b = level.getBlockState(pos);
            if (b.is(DimensionBlocks.DENSE_GLACIAL_ICE.get())) dense++;
            if (b.is(Blocks.SNOW)) thinSnow++;
            if (b.is(Blocks.PACKED_ICE)) packed++;
            if (b.is(Blocks.BLUE_ICE)) blue++;
            if (b.is(DimensionBlocks.MAGIC_ICE.get())) magic++;
            if (b.is(DimensionBlocks.GLACIAL_ICE.get()) || b.is(DimensionBlocks.STRATIFIED_ICE.get()) || b.is(DimensionBlocks.DEEP_GLACIAL_ICE.get())) clear++;
        }
        System.out.println("GLACIER_SAMPLE " + at + " packed=" + packed + " blue=" + blue + " magic=" + magic + " dense=" + dense + " clear=" + clear + " thinSnow=" + thinSnow);
        h.assertTrue(dense + clear > 40, "自然冰川没有成片冰体");
        h.assertTrue(dense > clear, "冰川内部应是不透明的致密冰，透明冰只做表层");
        h.assertTrue(thinSnow == 0, "薄雪层替换了地面方块，会在冰面上挖出浅坑");
        h.succeed();
    }

    private GlacierGameTests() {}
}
