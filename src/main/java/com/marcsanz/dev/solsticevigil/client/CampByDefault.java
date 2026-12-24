package com.marcsanz.dev.solsticevigil.client;

import com.marcsanz.dev.solsticevigil.Config;
import com.marcsanz.dev.solsticevigil.SolsticeVigil;
import com.marcsanz.dev.solsticevigil.camp.Camp;
import java.lang.ref.WeakReference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** Al crear un mundo, el campamento sale ya elegido; el botón «Tipo de mundo» deja cambiarlo por cualquier otro. */
final class CampByDefault {
    private static final ResourceKey<WorldPreset> CAMP = ResourceKey.create(Registries.WORLD_PRESET, SolsticeVigil.id("camp"));
    private static WeakReference<CreateWorldScreen> seen = new WeakReference<>(null);

    static void onOpening(ScreenEvent.Opening event) {
        // La misma pantalla vuelve a abrirse al salir de sus submenús: entonces manda lo que haya elegido el jugador.
        if (!(event.getNewScreen() instanceof CreateWorldScreen screen) || seen.refersTo(screen)) return;
        seen = new WeakReference<>(screen);
        WorldCreationUiState state = screen.getUiState();
        var current = state.getWorldType().preset();
        // Al recrear un mundo ya viene con su semilla, y se respeta su tipo. Un campamento lo confunde Minecraft con un extraplano.
        boolean fresh = current != null && current.is(WorldPresets.NORMAL) && state.getSeed().isEmpty() && Config.campByDefault();
        if (!fresh && !Camp.isCamp(state.getSettings().selectedDimensions().overworld())) return;
        state.getSettings().worldgenLoadContext().lookupOrThrow(Registries.WORLD_PRESET).get(CAMP)
            .ifPresent(camp -> state.setWorldType(new WorldCreationUiState.WorldTypeEntry(camp)));
    }

    /** Mientras esté elegido, y en todas las pestañas: qué mundo se va a crear y cómo hacer uno normal. */
    static void onRender(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof CreateWorldScreen screen)) return;
        var type = screen.getUiState().getWorldType().preset();
        if (type == null || !type.is(CAMP)) return;
        var graphics = event.getGuiGraphics();
        var font = Minecraft.getInstance().font;
        Component what = Component.translatable("createWorld.solsticevigil.camp"), how = Component.translatable("createWorld.solsticevigil.normal");
        int center = screen.width / 2, top = screen.height - 64, half = Math.max(font.width(what), font.width(how)) / 2 + 6;
        graphics.fill(center - half, top, center + half, top + 26, 0xD0141B2E);
        graphics.outline(center - half, top, half * 2, 26, 0xFFB9793A);
        graphics.centeredText(font, what, center, top + 4, 0xFFFFC070);
        graphics.centeredText(font, how, center, top + 15, 0xFFFFFFFF);
    }

    private CampByDefault() {}
}
