package dev.logos.dimension.client;

import dev.logos.dimension.DimensionParticles;
import dev.logos.dimension.LogosDimension;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

/**
 * 长风平原上看得见的风：草籽翻着飞走，风痕贴着草面横掠。两种都真的按给定速度顺风移动
 * （环境浮光 {@link JourneyAmbientParticle} 只在原地起落，会忽略传入的速度）。
 */
@EventBusSubscriber(modid=LogosDimension.ID,value=Dist.CLIENT)
public final class ChangfengWindParticle extends SingleQuadParticle {
    private static final double RANGE=48;
    private final boolean streak;
    private final double vx,vy,vz,phase;
    private final float peak;

    private ChangfengWindParticle(ClientLevel level,double x,double y,double z,double vx,double vy,double vz,SpriteSet sprites,boolean streak,RandomSource random){
        super(level,x,y,z,sprites.first());
        this.streak=streak;this.vx=vx;this.vy=vy;this.vz=vz;
        phase=random.nextDouble()*Math.PI*2;
        lifetime=streak?26+random.nextInt(14):60+random.nextInt(40);
        quadSize=streak?1.1f+random.nextFloat()*.7f:.09f+random.nextFloat()*.05f;
        peak=streak?.34f:.9f;
        hasPhysics=false;alpha=0;
        if(!streak){roll=random.nextFloat()*(float)Math.PI*2;oRoll=roll;}
    }

    @SubscribeEvent static void providers(RegisterParticleProvidersEvent event){
        event.registerSpriteSet(DimensionParticles.CHANGFENG_SEED.get(),sprites->provider(sprites,false));
        event.registerSpriteSet(DimensionParticles.CHANGFENG_STREAK.get(),sprites->provider(sprites,true));
    }
    private static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites,boolean streak){
        return (options,level,x,y,z,xa,ya,za,random)->new ChangfengWindParticle(level,x,y,z,xa,ya,za,sprites,streak,random);
    }

    @Override public Layer getLayer(){return Layer.TRANSLUCENT;}

    /** 风痕立在与风平行的竖面上，长边顺着风（X 轴）；玩家在哪一侧就朝哪一侧，不会被背面剔除。 */
    @Override public FacingCameraMode getFacingCameraMode(){
        if(!streak)return super.getFacingCameraMode();
        var player=Minecraft.getInstance().player;
        float yaw=player!=null&&player.getZ()<z?(float)Math.PI:0;
        return (rotation,camera,partial)->rotation.rotationY(yaw);
    }

    @Override public void tick(){
        var player=Minecraft.getInstance().player;
        if(player==null||player.distanceToSqr(x,y,z)>RANGE*RANGE||age++>=lifetime){remove();return;}
        xo=x;yo=y;zo=z;oRoll=roll;
        double bob=Math.sin(phase+age*.16)*(streak?.012:.03);
        setPos(x+vx,y+vy+bob,z+vz);
        if(!streak)roll+=.11f;
        var pos=BlockPos.containing(x,y,z);
        if(!level.hasChunk(pos.getX()>>4,pos.getZ()>>4)||!level.getFluidState(pos).isEmpty()
                ||!level.getBlockState(pos).getCollisionShape(level,pos).isEmpty()){remove();return;}
        // 淡入快、淡出慢，不凭空出现也不突然消失。
        float life=(float)age/lifetime;
        alpha=peak*Math.clamp(Math.min(life/.2f,(1-life)/.35f),0f,1f);
    }
}
