package com.marcsanz.dev.solsticevigil.vigil;

import com.marcsanz.dev.solsticevigil.Balance;
import java.util.Locale;

/** Causas de derrota con cuenta atrás, en el orden en que se comprueban. */
public enum LossCause {
    HEARTH(Balance.NO_FUEL_LOSS_TICKS),
    BRAZIERS(Balance.NO_FLAME_LOSS_TICKS),
    ABANDONED(Balance.ABSENCE_LOSS_TICKS);

    public final int limit;

    LossCause(int limit) {
        this.limit = limit;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
