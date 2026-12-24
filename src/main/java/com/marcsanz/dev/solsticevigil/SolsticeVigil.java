package com.marcsanz.dev.solsticevigil;

import com.marcsanz.dev.solsticevigil.camp.Camp;
import com.marcsanz.dev.solsticevigil.client.SolsticeVigilClient;
import com.marcsanz.dev.solsticevigil.command.VigilCommand;
import com.marcsanz.dev.solsticevigil.entity.Cinderthief;
import com.marcsanz.dev.solsticevigil.entity.OldMotherRime;
import com.marcsanz.dev.solsticevigil.entity.Rimehauler;
import com.marcsanz.dev.solsticevigil.entity.Wicksnuffer;
import com.marcsanz.dev.solsticevigil.net.VigilSyncPayload;
import com.marcsanz.dev.solsticevigil.registry.ModContent;
import com.marcsanz.dev.solsticevigil.test.VigilGameTests;
import com.marcsanz.dev.solsticevigil.vigil.VigilEvents;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHooks;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;

@Mod(SolsticeVigil.MOD_ID)
public final class SolsticeVigil {
    public static final String MOD_ID = "solsticevigil";

    public SolsticeVigil(IEventBus modBus, ModContainer container) {
        ModContent.register(modBus);
        container.registerConfig(ModConfig.Type.SYNCED, Config.SERVER_SPEC);
        modBus.addListener(VigilSyncPayload::register);
        modBus.addListener((EntityAttributeCreationEvent event) -> {
            event.put(ModContent.WICKSNUFFER.get(), Wicksnuffer.createAttributes().build());
            event.put(ModContent.CINDERTHIEF.get(), Cinderthief.createAttributes().build());
            event.put(ModContent.RIMEHAULER.get(), Rimehauler.createAttributes().build());
            event.put(ModContent.OLD_MOTHER_RIME.get(), OldMotherRime.createAttributes().build());
        });

        NeoForge.EVENT_BUS.register(VigilEvents.class);
        NeoForge.EVENT_BUS.register(Camp.class);
        NeoForge.EVENT_BUS.addListener(VigilCommand::register);

        if (GameTestHooks.isGametestEnabled()) {
            VigilGameTests.init(modBus);
        }
        if (FMLEnvironment.getDist() == Dist.CLIENT) {
            SolsticeVigilClient.init(modBus, container);
        }
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }
}
