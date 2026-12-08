package dev.logos.dimension.gametest;

import com.mojang.authlib.GameProfile;
import dev.logos.block.JarHerb;
import dev.logos.dimension.LogosDimension;
import dev.logos.dimension.cloudsea.CloudseaBiome;
import dev.logos.dimension.cloudsea.CloudseaBlocks;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 罐栽植物下地（{@code WildCrops}）：五种元素药草拿 Logos 自己的种子右键云海草皮能种下，成熟后破坏能还回种子。
 *
 * <p>种子、作物和药草都直接取 Logos 的 {@link JarHerb}，测试里不另抄 ID。地面种植只在本附属的维度生效，
 * 所以在云海维度远处单独一块空地上做，旁边放萤石，不依赖天光。
 */
public final class WildCropsGameTests {
    private static final DeferredRegister<Consumer<GameTestHelper>> FUNCTIONS=DeferredRegister.create(Registries.TEST_FUNCTION,LogosDimension.ID);
    /** 云海里给这个测试用的一排草皮的起点，落在同一个区块里，离别的测试远。 */
    private static final BlockPos FIELD=new BlockPos(-1007008,320,1007008);

    public static void register(IEventBus bus){
        var tests=Map.<String,Consumer<GameTestHelper>>of("wild_jar_herbs_plant_from_seed",WildCropsGameTests::herbs);
        tests.forEach((name,test)->FUNCTIONS.register(name,()->test));FUNCTIONS.register(bus);
        bus.addListener((RegisterGameTestsEvent event)->{
            var env=event.registerEnvironment(LogosDimension.id("wild_crops"),new TestEnvironmentDefinition.AllOf());
            for(String name:tests.keySet())event.registerTest(LogosDimension.id(name),new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION,LogosDimension.id(name)),new TestData<>(env,Identifier.withDefaultNamespace("empty"),6000,0,true,Rotation.NONE,false,1,1,false,16)));
        });
    }

    private static BlockPos soil(int index){return FIELD.offset(index*2,0,0);}

    private static void herbs(GameTestHelper h){
        ServerLevel level=Objects.requireNonNull(h.getLevel().getServer().getLevel(LogosDimension.CLOUDSEA));
        var turf=CloudseaBlocks.GROUND.get(CloudseaBiome.values()[0]).get().defaultBlockState();
        var herbs=JarHerb.values();
        level.setChunkForced(FIELD.getX()>>4,FIELD.getZ()>>4,true); // 没有玩家在附近，掉落物实体要靠强制加载才可见
        for(int i=0;i<herbs.length;i++){
            BlockPos soil=soil(i);
            level.setBlock(soil,turf,Block.UPDATE_ALL);
            level.setBlock(soil.above(),Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
            level.setBlock(soil.above().south(),Blocks.GLOWSTONE.defaultBlockState(),Block.UPDATE_ALL);
        }
        // 光照在后台线程传播：等到每格草皮上方都够作物存活的亮度再种；掉落物是实体，
        // 强制加载的区块要等进入实体走刻才看得见新加的掉落物。
        var chunk=ChunkPos.containing(FIELD);
        h.startSequence().thenWaitUntil(RealTimeWait.paced(()->{
            h.assertTrue(level.areEntitiesActuallyLoadedAndTicking(chunk),"等空地所在区块进入实体走刻");
            for(int i=0;i<herbs.length;i++){
                h.assertTrue(herbs[i].crop.get().defaultBlockState().canSurvive(level,soil(i).above()),"等草皮上方的光照："+herbs[i].crop.getId());
            }
        })).thenExecute(()->{
            var farmer=FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"wild-herb-test"));
            for(int i=0;i<herbs.length;i++){
                var herb=herbs[i];var crop=herb.crop.get();BlockPos soil=soil(i),at=soil.above();
                var seeds=new ItemStack(herb.seed.get(),2);
                farmer.setItemInHand(InteractionHand.MAIN_HAND,seeds);
                var click=CommonHooks.onRightClickBlock(farmer,InteractionHand.MAIN_HAND,soil,new BlockHitResult(soil.getCenter().add(0,.5,0),Direction.UP,soil,false));
                h.assertTrue(click.isCanceled()&&level.getBlockState(at).is(crop),"拿 "+herb.seed.getId()+" 右键云海草皮没有种下 "+herb.crop.getId());
                h.assertTrue(seeds.getCount()==1,"种下 "+herb.crop.getId()+" 没有消耗一颗种子");

                level.setBlock(at,crop.getStateForAge(crop.getMaxAge()),Block.UPDATE_ALL);
                var box=new AABB(at).inflate(2);
                level.getEntitiesOfClass(ItemEntity.class,box).forEach(ItemEntity::discard);
                level.destroyBlock(at,true);
                var drops=level.getEntitiesOfClass(ItemEntity.class,box);
                h.assertTrue(drops.stream().anyMatch(e->e.getItem().is(herb.seed.get())),"成熟的 "+herb.crop.getId()+" 被破坏后没有还回 "+herb.seed.getId());
                if(herb.harvest.get()!=herb.plant.get()){
                    h.assertTrue(drops.stream().noneMatch(e->e.getItem().is(herb.plant.get())),"成熟的 "+herb.crop.getId()+" 把药草本身 "+herb.plant.getId()+" 当种子掉了");
                }
                drops.forEach(ItemEntity::discard);
            }
            level.setChunkForced(FIELD.getX()>>4,FIELD.getZ()>>4,false);
        }).thenSucceed();
    }

    private WildCropsGameTests(){}
}
