package com.marcsanz.dev.solsticevigil.block;

import java.util.Locale;
import net.minecraft.util.StringRepresentable;

/** Estados visuales del Hogar. */
public enum HearthFire implements StringRepresentable {
    OFF(0), LIT(15), DYING(8), VICTORIOUS(15);

    private final int light;

    HearthFire(int light) {
        this.light = light;
    }

    public int light() {
        return light;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
