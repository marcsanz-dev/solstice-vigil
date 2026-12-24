package com.marcsanz.dev.solsticevigil.vigil;

import com.marcsanz.dev.solsticevigil.registry.ModContent;
import com.mojang.serialization.Codec;
import java.util.Locale;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;

/** Los cuatro niveles, del más fácil al más difícil. Cada uno se centra en una criatura, da una pieza del trofeo y abre el siguiente. */
public enum VigilMode implements StringRepresentable {
    /** Casi todo son Apagavelas. */
    SNUFFERS(0.75, 0.8, 1.2, 0, 0.85, new int[]{0, 1, 1}, new double[]{0, 0, 0}, new int[]{0, 0, 0}),
    /** Robabrasas por todas partes. */
    THIEVES(0.85, 0.9, 1.1, -1, 1, new int[]{3, 5, 6}, new double[]{0, 0.1, 0.15}, new int[]{0, 1, 1}),
    /** Cargahielos toda la noche, y de dos en dos en la última ronda. */
    HAULERS(1, 1, 1, 0, 0.9, new int[]{0, 1, 1}, new double[]{0.35, 0.4, 0.45}, new int[]{1, 1, 2}),
    /** Todas las criaturas, y la Vieja Escarcha desde medianoche. */
    LONGEST(1.15, 1.1, 0.9, 1, 1.1, new int[]{1, 3, 4}, new double[]{0.1, 0.2, 0.3}, new int[]{1, 1, 1});

    /** Los nombres de antes, cuando eran dificultades, para las Vigils que quedaron a medias. */
    public static final Codec<VigilMode> CODEC = Codec.STRING.xmap(VigilMode::byName, VigilMode::getSerializedName);

    /** Rapidez con la que se enfrían los braseros. */
    public final double heatLoss;
    /** Rapidez con la que el Hogar gasta combustible. */
    public final double fuelLoss;
    /** Tiempo entre oleadas. */
    public final double waveTime;
    /** Criaturas de más a la vez, sin contar Robabrasas. */
    public final int extraCreatures;
    public final double health;
    // Por ronda: anochecer, medianoche y la hora más fría
    private final int[] thieves;
    private final double[] haulerShare;
    private final int[] haulers;

    VigilMode(double heatLoss, double fuelLoss, double waveTime, int extraCreatures, double health,
              int[] thieves, double[] haulerShare, int[] haulers) {
        this.heatLoss = heatLoss;
        this.fuelLoss = fuelLoss;
        this.waveTime = waveTime;
        this.extraCreatures = extraCreatures;
        this.health = health;
        this.thieves = thieves;
        this.haulerShare = haulerShare;
        this.haulers = haulers;
    }

    private static VigilMode byName(String name) {
        for (VigilMode mode : values()) {
            if (mode.getSerializedName().equals(name)) return mode;
        }
        return switch (name) {
            case "calm" -> SNUFFERS;
            case "normal" -> THIEVES;
            case "endless" -> LONGEST;
            default -> HAULERS;
        };
    }

    /** Criaturas por oleada: las normales de la fase, y una más o una menos según el nivel. */
    public int groupSize(VigilPhase phase) {
        return Math.max(1, phase.groupSize + Integer.signum(extraCreatures));
    }

    private static int round(VigilPhase phase) {
        return phase.ordinal() - VigilPhase.DUSK.ordinal();
    }

    /** Robabrasas a la vez, para una persona. */
    public int thieves(VigilPhase phase) {
        return phase.isNight() ? thieves[round(phase)] : 0;
    }

    /** Parte de las criaturas que son Cargahielos. */
    public double haulerShare(VigilPhase phase) {
        return phase.isNight() ? haulerShare[round(phase)] : 0;
    }

    /** Cargahielos a la vez, para una persona. */
    public int haulers(VigilPhase phase) {
        return phase.isNight() ? haulers[round(phase)] : 0;
    }

    public boolean hasBoss(VigilPhase phase) {
        return this == LONGEST && (phase == VigilPhase.MIDNIGHT || phase == VigilPhase.COLDEST_HOUR);
    }

    /** Pieza del trofeo que se gana. En el último nivel hay que derretir a la Vieja Escarcha. */
    public Item piece() {
        return switch (this) {
            case SNUFFERS -> ModContent.EVERWICK.get();
            case THIEVES -> ModContent.STOLEN_SPARK.get();
            case HAULERS -> ModContent.GLACIER_SHARD.get();
            case LONGEST -> ModContent.FROSTHEART.get();
        };
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
