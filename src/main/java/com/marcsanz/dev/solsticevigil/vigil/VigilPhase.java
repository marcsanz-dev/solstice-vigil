package com.marcsanz.dev.solsticevigil.vigil;

import com.marcsanz.dev.solsticevigil.Balance;
import com.mojang.serialization.Codec;
import java.util.Locale;
import net.minecraft.util.StringRepresentable;

public enum VigilPhase implements StringRepresentable {
    KINDLING(Balance.KINDLING_TICKS, 0, 0),
    DUSK(Balance.DUSK_TICKS, Balance.DUSK_HEAT_LOSS, 2),
    MIDNIGHT(Balance.MIDNIGHT_TICKS, Balance.MIDNIGHT_HEAT_LOSS, 3),
    COLDEST_HOUR(Balance.COLDEST_HOUR_TICKS, Balance.COLDEST_HOUR_HEAT_LOSS, 3),
    DAYBREAK(Balance.ENDING_TICKS, 0, 0),
    EMBERS_OUT(Balance.ENDING_TICKS, 0, 0);

    public static final Codec<VigilPhase> CODEC = StringRepresentable.fromEnum(VigilPhase::values);

    public final int duration;
    /** Calor que pierde cada brasero por segundo. */
    public final double heatLoss;
    /** Criaturas por oleada en dificultad normal. */
    public final int groupSize;

    VigilPhase(int duration, double heatLoss, int groupSize) {
        this.duration = duration;
        this.heatLoss = heatLoss;
        this.groupSize = groupSize;
    }

    /** Las tres fases en las que se consume, se ataca y se puede perder. */
    public boolean isNight() {
        return this == DUSK || this == MIDNIGHT || this == COLDEST_HOUR;
    }

    public boolean isEnding() {
        return this == DAYBREAK || this == EMBERS_OUT;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
