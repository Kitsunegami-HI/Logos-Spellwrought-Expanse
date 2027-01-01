package dev.logos.dimension.client;

import dev.logos.dimension.DimensionParticles;
import dev.logos.dimension.LogosDimension;
import dev.logos.dimension.cloudsea.CloudseaBiome;
import dev.logos.dimension.cloudsea.CloudseaBlocks;
import dev.logos.dimension.wind.ChangfengWind;
import dev.logos.dimension.wind.WindField;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * 长风平原的风：草籽与风痕随阵风浪头一道道从上风推来，风声同时起落。
 *
 * <p>浪头的位置由 {@link ChangfengWind#gust} 算出，玩家站着不动也看得见它从身边过去。
 * 每刻最多试 {@value #TRIES} 个位置，不扫描世界，也不动草的顶点（原因见 docs/CHANGFENG_PLAINS.md）。
 */
@EventBusSubscriber(modid = LogosDimension.ID, value = Dist.CLIENT)
public final class WindPollen {
    private static final int TRIES = 8;
    private static final int RADIUS = 26;
    /** 浪头之间也留一点零星草籽。 */
    private static final double CALM = .06;

    private static WindSound sound;

    private WindPollen() {}

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        var level = mc.level;
        if (level == null || mc.player == null) { sound = null; return; }
        if (mc.isPaused()) return;
        boolean here = level.dimension().equals(LogosDimension.CLOUDSEA)
                && level.getBiome(mc.player.blockPosition()).is(LogosDimension.id(CloudseaBiome.SILK_FOLDS.id()));
        float strength = here ? ChangfengWind.strength(WindField.of(level)) : 0;
        sound(mc, level, here, strength);
        if (!here) return;

        // 粒子设置：全部、减少（约三分之一）、最少（不生成）。
        int setting = mc.options.particles().get().ordinal();
        int tries = setting == 0 ? TRIES : setting == 1 ? 3 : 0;
        var random = level.getRandom();
        for (int i = 0; i < tries; i++) {
            // 顺风会飘走，出生点往上风（西）偏一些。
            double x = mc.player.getX() - 6 + (random.nextDouble() - .5) * 2 * RADIUS;
            double z = mc.player.getZ() + (random.nextDouble() - .5) * 2 * RADIUS;
            double gust = ChangfengWind.gust(x, z, level.getGameTime());
            if (random.nextDouble() > (CALM + gust) * strength) continue;
            int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
            if (!level.hasChunk(bx >> 4, bz >> 4)) continue;
            int floor = level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz);
            // 高度图给的是地面上方的空位，草没有碰撞，所以往下一格就是草皮。
            if (!level.getBlockState(new BlockPos(bx, floor - 1, bz)).is(CloudseaBlocks.GROUND.get(CloudseaBiome.SILK_FOLDS).get())) continue;
            // 风痕只出现在浪头里，约占三成；其余是草籽。
            boolean streak = gust > .4 && random.nextInt(10) < 3;
            double speed = (streak ? .42 : .2) + .22 * strength + random.nextDouble() * .06;
            level.addParticle(streak ? DimensionParticles.CHANGFENG_STREAK.get() : DimensionParticles.CHANGFENG_SEED.get(),
                x, floor + (streak ? 1.1 + random.nextDouble() * 1.8 : .5 + random.nextDouble() * .9), z,
                speed, streak ? .004 : .012 + random.nextDouble() * .02, (random.nextDouble() - .5) * .04);
        }
    }

    private static void sound(Minecraft mc, ClientLevel level, boolean here, float strength) {
        // 露天才有风声；进屋、下洞慢慢收掉。
        boolean open = here && level.canSeeSky(mc.player.blockPosition().above());
        float target = open ? (float) (.05 + .17 * ChangfengWind.gust(mc.player.getX(), mc.player.getZ(), level.getGameTime())) * strength : 0;
        if (sound != null && (sound.isStopped() || !mc.getSoundManager().isActive(sound))) sound = null;
        if (sound == null && target > 0 && level.getGameTime() % 20 == 0) {
            sound = new WindSound();
            mc.getSoundManager().play(sound);
        }
        if (sound != null) sound.target = target;
    }

    /** 原版鞘翅的风，压低音调和音量，随浪头起落；归在「环境」音量里。 */
    private static final class WindSound extends AbstractTickableSoundInstance {
        private float target;

        WindSound() {
            super(SoundEvents.ELYTRA_FLYING, SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            looping = true;
            delay = 0;
            volume = .01f;
            pitch = .6f;
            relative = true;
            attenuation = Attenuation.NONE;
        }

        @Override
        public void tick() {
            volume += (target - volume) * .05f;
            pitch = .58f + .5f * volume;
            if (target <= 0 && volume < .004f) stop();
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }
    }
}
