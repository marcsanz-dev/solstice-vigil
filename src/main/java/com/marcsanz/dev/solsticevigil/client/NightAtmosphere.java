package com.marcsanz.dev.solsticevigil.client;

import com.marcsanz.dev.solsticevigil.Config;
import com.marcsanz.dev.solsticevigil.net.VigilSyncPayload;
import com.marcsanz.dev.solsticevigil.registry.ModContent;
import com.marcsanz.dev.solsticevigil.vigil.VigilPhase;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.jspecify.annotations.Nullable;

/**
 * Niebla, viento y nieve que crecen con la noche. Se van poco a poco al alejarse o al terminar.
 * El viento de fondo es suave; de vez en cuando, y en los momentos clave, llega una ráfaga.
 */
final class NightAtmosphere {
    /** Tres segundos para pasar de una fase a otra. */
    private static final float EASING = 1 / 20F;
    private static final float NO_FOG = 160;

    private static float strength, lastStrength;
    private static float far = NO_FOG, lastFar = NO_FOG;
    private static float red, green, blue, wind;
    private static @Nullable Wind sound;

    /** Lo que añade una ráfaga plena al volumen del viento, a la nieve de cada tick y a la cercanía de la niebla. */
    private static final float GUST_VOLUME = 0.38F, GUST_SNOW = 14, GUST_FOG = 0.35F;
    private static float gust, gustPower;
    private static int gustTicks, nextGust;
    private static @Nullable VigilPhase lastPhase;
    private static boolean lastBoss;
    private static int lastSeals;

    private record Look(float far, float red, float green, float blue, float wind) {}

    private static final Look DUSK = new Look(64, 0.16F, 0.14F, 0.30F, 0.05F);
    private static final Look MIDNIGHT = new Look(44, 0.06F, 0.08F, 0.20F, 0.08F);
    private static final Look COLDEST = new Look(32, 0.03F, 0.04F, 0.08F, 0.12F);

    private static @Nullable Look look(VigilPhase phase) {
        return switch (phase) {
            case DUSK -> DUSK;
            case MIDNIGHT -> MIDNIGHT;
            case COLDEST_HOUR -> COLDEST;
            default -> null;
        };
    }

    static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        lastStrength = strength;
        lastFar = far;
        var player = minecraft.player;
        ClientVigils.View view = ClientVigils.current();
        if (player == null || minecraft.level == null) {
            clear();
            return;
        }
        Look look = view == null ? null : look(view.data.phase());
        float target = 0;
        if (look != null) {
            double distance = Vec3.atCenterOf(view.data.hearth()).subtract(player.position()).horizontalDistance();
            target = (float) Math.clamp((48 - distance) / 8, 0, 1);
            if (strength < 0.01F) {
                red = look.red; green = look.green; blue = look.blue; far = lastFar = NO_FOG;
            }
            gusts(view.data, minecraft.level.getRandom());
            far += (look.far * (1 - GUST_FOG * gust) - far) * EASING;
            red += (look.red - red) * EASING;
            green += (look.green - green) * EASING;
            blue += (look.blue - blue) * EASING;
            wind += (look.wind - wind) * EASING;
        } else {
            gustTicks = 0;
            lastPhase = null;
        }
        // Entra en un segundo y se va en dos
        gust = gustTicks > 0 ? Math.min(gustPower, gust + 0.05F) : Math.max(0, gust - 0.025F);
        if (gustTicks > 0) gustTicks--;
        strength = Math.abs(target - strength) < 0.005F ? target : strength + Math.clamp(target - strength, -EASING, EASING);
        if (strength > 0 && (sound == null || sound.isStopped())) {
            sound = new Wind();
            minecraft.getSoundManager().play(sound);
        }
        if (look != null && target > 0) {
            int calm = switch (view.data.phase()) { case COLDEST_HOUR -> 5; case MIDNIGHT -> 2; default -> 0; };
            snow(minecraft, calm + Math.round(GUST_SNOW * gust));
        }
    }

    /** Sopla fuerte al cambiar de ronda, al llegar la Vieja Escarcha, al congelarse un brasero y, sin avisar, cada cierto tiempo. */
    private static void gusts(VigilSyncPayload data, RandomSource random) {
        if (data.phase() != lastPhase) {
            blow(8, 1);
        } else if (data.boss() && !lastBoss) {
            blow(10, 1);
        } else if (Integer.bitCount(data.seals()) > Integer.bitCount(lastSeals)) {
            blow(4, 0.6F);
        } else if (gustTicks == 0 && --nextGust <= 0) {
            blow(5 + random.nextInt(4), data.phase() == VigilPhase.DUSK ? 0.5F : data.phase() == VigilPhase.MIDNIGHT ? 0.7F : 0.9F);
        }
        if (gustTicks > 0) nextGust = 35 * 20 + random.nextInt(30 * 20);
        lastPhase = data.phase();
        lastBoss = data.boss();
        lastSeals = data.seals();
    }

    private static void blow(int seconds, float power) {
        gustPower = Math.max(gust, power);
        gustTicks = seconds * 20;
    }

    /** Copos que cruzan empujados por el viento. */
    private static void snow(Minecraft minecraft, int amount) {
        var player = minecraft.player;
        var random = player.getRandom();
        for (int i = Config.reducedParticles() ? amount / 2 : 0; i < amount; i++) {
            double x = player.getX() + (random.nextDouble() - 0.5) * 24, y = player.getY() + random.nextDouble() * 8, z = player.getZ() + (random.nextDouble() - 0.5) * 24;
            if (minecraft.level.canSeeSky(BlockPos.containing(x, y, z))) {
                minecraft.level.addParticle(ParticleTypes.SNOWFLAKE, x, y, z, 0.18 + 0.4 * gust, -0.04 - 0.05 * gust, 0.09 + 0.2 * gust);
            }
        }
    }

    private static boolean isAir(FogType type) {
        return type == FogType.ATMOSPHERIC || type == FogType.NONE;
    }

    static void onFog(ViewportEvent.RenderFog event) {
        float partial = event.getPartialTick();
        float amount = Mth.lerp(partial, lastStrength, strength) * Config.fog();
        // Bajo el agua, en lava o en nieve en polvo manda la niebla del juego.
        if (amount <= 0 || !isAir(event.getType())) return;
        float end = Mth.lerp(partial, lastFar, far);
        var fog = event.getFogData();
        fog.environmentalStart = Mth.lerp(amount, Math.min(fog.environmentalStart, NO_FOG), end * 0.25F);
        fog.environmentalEnd = Math.min(fog.environmentalEnd, Mth.lerp(amount, NO_FOG, end));
        fog.skyEnd = Math.min(fog.skyEnd, Mth.lerp(amount, NO_FOG, end));
        fog.cloudEnd = Math.min(fog.cloudEnd, Mth.lerp(amount, NO_FOG, end));
    }

    static void onFogColor(ViewportEvent.ComputeFogColor event) {
        float amount = Mth.lerp(event.getPartialTick(), lastStrength, strength) * Config.fog();
        if (amount <= 0 || !isAir(event.getCamera().getFogType())) return;
        event.setRed(Mth.lerp(amount, event.getRed(), red));
        event.setGreen(Mth.lerp(amount, event.getGreen(), green));
        event.setBlue(Mth.lerp(amount, event.getBlue(), blue));
    }

    static void clear() {
        strength = lastStrength = wind = gust = 0;
        gustTicks = 0;
        lastPhase = null;
        far = lastFar = NO_FOG;
        sound = null;
    }

    /** Viento en bucle; su volumen sigue a la fase y se para solo cuando deja de oírse. */
    private static final class Wind extends AbstractTickableSoundInstance {
        Wind() {
            super(ModContent.SOUND_WIND.get(), SoundSource.WEATHER, SoundInstance.createUnseededRandom());
            looping = true;
            delay = 0;
            relative = true;
            attenuation = Attenuation.NONE;
            volume = 0.01F;
        }

        @Override
        public void tick() {
            volume = Math.max(0.001F, strength * (wind + GUST_VOLUME * gust));
            if (strength <= 0 || NightAtmosphere.sound != this) stop();
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }
    }

    private NightAtmosphere() {}
}
