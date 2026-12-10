package dev.logos.dimension.client;

import com.lowdragmc.lowdraglib2.registry.RegistrationEnvironment;
import com.lowdragmc.lowdraglib2.registry.annotation.LDLRegisterClient;
import com.lowdragmc.lowdraglib2.uitest.*;
import dev.logos.dimension.DimensionBlocks;
import dev.logos.dimension.LogosDimension;
import dev.logos.dimension.NativeWorlds;
import dev.logos.dimension.cloudsea.JourneySeasons;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.level.block.state.BlockState;

/** 分别拍摄三种自然冰川地貌与人工材质样板；不把测试摆放伪装成世界生成。 */
@LDLRegisterClient(name="glacier",group="glacier",registry=UIScenario.REGISTRY,environment=RegistrationEnvironment.DEV_ONLY)
public final class GlacierViews implements UIScenario {
    private BlockPos at;
    private int oldDistance,oldFov;
    private float yaw,pitch;
    private Vec3 cameraFeet;
    private final Map<BlockPos,BlockState> expectedSurface=new HashMap<>();

    @Override public void configure(ScenarioOptions o){o.tags("glacier").defaultTimeoutMs(240000).scenarioTimeoutMs(600000);}

    private static int height(ServerLevel level,int x,int z){return level.getChunkSource().getGenerator().getBaseHeight(x,z,Heightmap.Types.WORLD_SURFACE_WG,level,level.getChunkSource().randomState());}

    /** 只用气候和原生高度定位样地，不放置或替换天然地形。 */
    private BlockPos locate(ServerLevel level,String kind){
        var generator=level.getChunkSource().getGenerator();var random=level.getChunkSource().randomState();
        String id=kind.equals("valley")?"cloudsea_frost_spires":"glacier_"+kind;
        for(int radius=0;radius<=16000;radius+=128)for(int x=-radius;x<=radius;x+=128)for(int z=-radius;z<=radius;z+=Math.abs(x)==radius||radius==0?128:2*radius){
            var p=random.sampler().sample(x>>2,24,z>>2);
            double t=net.minecraft.world.level.biome.Climate.unquantizeCoord(p.temperature());
            double c=net.minecraft.world.level.biome.Climate.unquantizeCoord(p.continentalness());
            double e=net.minecraft.world.level.biome.Climate.unquantizeCoord(p.erosion());
            if(t>-.70)continue;
            if(kind.equals("coast")&&c>-.42)continue;
            if(kind.equals("icefield")&&(c<-.26||c>.43||c>.05&&e<-.10))continue;
            if(kind.equals("valley")&&(c<.24||e>-.42))continue;
            int y=height(level,x,z);
            if(!generator.getBiomeSource().getNoiseBiome(x>>2,y>>2,z>>2,random.sampler()).is(LogosDimension.id(id)))continue;
            if(kind.equals("coast")&&y<73)continue;
            if(kind.equals("icefield")&&(y<85||y>140))continue;
            if(kind.equals("valley")&&(y<95||y>140))continue;
            int lo=999,hi=-999;
            for(int[] d:new int[][]{{48,0},{-48,0},{0,48},{0,-48}}){int h=height(level,x+d[0],z+d[1]);lo=Math.min(lo,h);hi=Math.max(hi,h);}
            if(kind.equals("coast")&&lo>65)continue;
            if(kind.equals("icefield")&&hi-lo>18)continue;
            if(kind.equals("valley")&&hi-y<20)continue;
            return new BlockPos(x,y,z);
        }
        throw new IllegalStateException("没有找到冰川样地："+kind);
    }

    private void camera(net.minecraft.server.level.ServerPlayer player,ServerLevel level,Vec3 eye,Vec3 target){
        var d=target.subtract(eye);yaw=(float)Math.toDegrees(Math.atan2(-d.x,d.z));pitch=(float)Math.toDegrees(Math.atan2(-d.y,Math.sqrt(d.x*d.x+d.z*d.z)));
        if(!dev.logos.dimension.DimensionTravel.teleport(player,level,eye,yaw,pitch))throw new IllegalStateException("预览传送失败");
        cameraFeet=eye;
        player.setNoGravity(true);player.getAbilities().flying=true;player.onUpdateAbilities();
        player.hasChangedDimension();player.connection.markClientLoaded();
        level.getChunkSource().move(player);
        int cx=((int)Math.floor(eye.x))>>4,cz=((int)Math.floor(eye.z))>>4;
        // 预览器不依赖移动键发出区块请求；显式准备并发送整个预览视距，不能把空占位区块当作已加载地形。
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetChunkCacheRadiusPacket(6));
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetChunkCacheCenterPacket(cx,cz));
        for(int x=-6;x<=6;x++)for(int z=-6;z<=6;z++){
            var chunk=level.getChunk(cx+x,cz+z);
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket(chunk,level.getChunkSource().getLightEngine(),null,null));
        }
        expectedSurface.clear();
        for(int x=-3;x<=3;x++)for(int z=-3;z<=3;z++){
            int bx=(cx+x)*16+8,bz=(cz+z)*16+8;
            var p=new BlockPos(bx,level.getHeight(Heightmap.Types.MOTION_BLOCKING,bx,bz)-1,bz);
            expectedSurface.put(p,level.getBlockState(p));
        }
    }

    private void natural(ScenarioBuilder s,String kind){
        s.server("定位自然地貌："+kind,ctx->{
            var level=ctx.server().getLevel(LogosDimension.CLOUDSEA);at=locate(level,kind);level.getChunkAt(at);
            int dx=40,dz=40;
            if(!kind.equals("icefield")){
                int low=999;
                for(int[] d:new int[][]{{48,0},{-48,0},{0,48},{0,-48}}){int h=height(level,at.getX()+d[0],at.getZ()+d[1]);if(h<low){low=h;dx=d[0];dz=d[1];}}
            }
            double ey=Math.max(at.getY()+(kind.equals("coast")?5:20),height(level,at.getX()+dx,at.getZ()+dz)+9);
            camera(ctx.player(),level,new Vec3(at.getX()+dx+.5,ey,at.getZ()+dz+.5),at.getCenter().add(0,kind.equals("coast")?-12:0,0));
            System.out.println("GLACIER_VIEW "+kind+" "+at);
        }).waitUntil("样地区块到达",ctx->{var mc=Minecraft.getInstance();return mc.level!=null&&mc.level.dimension().equals(LogosDimension.CLOUDSEA)&&mc.level.hasChunk(at.getX()>>4,at.getZ()>>4);})
          .waitUntil("样地地表与服务端一致",ctx->{var mc=Minecraft.getInstance();return mc.player.position().distanceToSqr(cameraFeet)<16&&expectedSurface.entrySet().stream().allMatch(e->mc.level.getBlockState(e.getKey()).equals(e.getValue()));})
          .ticks(80).step("固定预览视角",ctx->{var p=Minecraft.getInstance().player;p.setYRot(yaw);p.setXRot(pitch);}).ticks(20)
          .checkServer("使用原版生成器："+kind,ctx->NativeWorlds.vanilla(ctx.player().level()))
          .screenshot("glacier_"+kind);
    }

    @Override public void define(ScenarioBuilder s){
        s.setGameMode(GameType.CREATIVE).runCommand("difficulty peaceful")
         .step("预览视野",ctx->{var mc=Minecraft.getInstance();oldDistance=mc.options.renderDistance().get();oldFov=mc.options.fov().get();mc.options.hideGui=true;mc.options.renderDistance().set(6);mc.options.fov().set(75);mc.options.broadcastOptions();})
         .server("准备冰川光照",ctx->{var l=ctx.server().getLevel(LogosDimension.CLOUDSEA);l.clockManager().setTotalTicks(l.registryAccess().lookupOrThrow(Registries.WORLD_CLOCK).getOrThrow(JourneySeasons.CLOCK),5500);l.getWeatherData().setRaining(false);l.getWeatherData().setThundering(false);});
        natural(s,"valley");natural(s,"icefield");natural(s,"coast");
        s.server("透明冰材对照",ctx->{
            var level=ctx.player().level();
            for(int x=-10;x<=10;x++)for(int z=-4;z<=5;z++){
                level.setBlockAndUpdate(new BlockPos(x,260,z),Blocks.POLISHED_ANDESITE.defaultBlockState());
                for(int y=261;y<=266;y++)level.setBlockAndUpdate(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState());
            }
            var ice=java.util.List.of(DimensionBlocks.GLACIAL_ICE.get(),DimensionBlocks.STRATIFIED_ICE.get(),DimensionBlocks.DEEP_GLACIAL_ICE.get(),DimensionBlocks.MAGIC_ICE.get());
            for(int i=0;i<4;i++)for(int x=0;x<2;x++)for(int y=261;y<=263;y++){
                int bx=-7+i*4+x;
                level.setBlockAndUpdate(new BlockPos(bx,y,0),ice.get(i).defaultBlockState());
                level.setBlockAndUpdate(new BlockPos(bx,y,-2),((x+y)%2==0?Blocks.QUARTZ_BLOCK:Blocks.POLISHED_BLACKSTONE).defaultBlockState());
            }
            camera(ctx.player(),level,new Vec3(0,263,9),new Vec3(0,262.3,0));
        }).waitUntil("透明样板已到达客户端",ctx->{var mc=Minecraft.getInstance();return mc.player.position().distanceToSqr(cameraFeet)<16&&mc.level.getBlockState(new BlockPos(-7,262,0)).is(DimensionBlocks.GLACIAL_ICE.get());})
          .ticks(80).step("材质视角",ctx->{var p=Minecraft.getInstance().player;p.setYRot(yaw);p.setXRot(pitch);}).ticks(10)
          .check("客户端冰块透明模型已加载",ctx->Minecraft.getInstance().level.getBlockState(new BlockPos(-7,262,0)).is(DimensionBlocks.GLACIAL_ICE.get()))
          .screenshot("glacier_clear_ice_materials").ticks(12).screenshot("glacier_mana_flow")
          .teardown("恢复视野",ctx->{var mc=Minecraft.getInstance();mc.options.hideGui=false;mc.options.renderDistance().set(oldDistance);mc.options.fov().set(oldFov);mc.options.broadcastOptions();});
    }
}
