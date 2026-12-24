package com.marcsanz.dev.solsticevigil.client;

import com.marcsanz.dev.solsticevigil.net.VigilSyncPayload;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Copia en el cliente de las Vigils en las que participa el jugador. */
public final class ClientVigils {
    static final class View {
        final VigilSyncPayload data;
        int ticksLeft;

        View(VigilSyncPayload data) {
            this.data = data;
            this.ticksLeft = data.ticksLeft();
        }
    }

    private static final Map<UUID, View> VIEWS = new HashMap<>();
    private static @Nullable View current;
    /** Puntos de la hoja en curso entre ronda y ronda; -1 si no se saben. */
    static int total = -1;

    static void receive(VigilSyncPayload payload) {
        if (payload.active()) {
            VIEWS.put(payload.vigil(), new View(payload));
        } else {
            VIEWS.remove(payload.vigil());
        }
        pickCurrent();
    }

    static void tick() {
        for (View view : VIEWS.values()) {
            if (view.ticksLeft > 0) view.ticksLeft--;
        }
        pickCurrent();
    }

    private static void pickCurrent() {
        current = null;
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        double best = Double.MAX_VALUE;
        for (View view : VIEWS.values()) {
            double distance = Vec3.atCenterOf(view.data.hearth()).distanceToSqr(player.position());
            if (distance < best) {
                best = distance;
                current = view;
            }
        }
    }

    static void clear() {
        VIEWS.clear();
        total = -1;
        current = null;
    }

    static @Nullable View current() {
        return current;
    }

    private ClientVigils() {}
}
