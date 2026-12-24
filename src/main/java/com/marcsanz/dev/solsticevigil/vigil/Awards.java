package com.marcsanz.dev.solsticevigil.vigil;

import com.marcsanz.dev.solsticevigil.SolsticeVigil;
import net.minecraft.server.level.ServerPlayer;

/** Logros que concede la propia Vigil. */
public final class Awards {
    public static void grant(ServerPlayer player, String advancement) {
        grant(player, advancement, "done");
    }

    public static void grant(ServerPlayer player, String advancement, String criterion) {
        var holder = player.level().getServer().getAdvancements().get(SolsticeVigil.id(advancement));
        if (holder != null) {
            player.getAdvancements().award(holder, criterion);
        }
    }

    private Awards() {}
}
