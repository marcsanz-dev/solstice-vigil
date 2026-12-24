package com.marcsanz.dev.solsticevigil.client;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import com.marcsanz.dev.solsticevigil.block.SolsticeHearthBlockEntity;
import com.marcsanz.dev.solsticevigil.Balance;
import com.marcsanz.dev.solsticevigil.Config;
import com.marcsanz.dev.solsticevigil.SolsticeVigil;
import com.marcsanz.dev.solsticevigil.block.VigilBrazierBlock;
import com.marcsanz.dev.solsticevigil.item.LivingEmberItem;
import com.marcsanz.dev.solsticevigil.net.HitSealPayload;
import com.marcsanz.dev.solsticevigil.net.OpenSheetsPayload;
import com.marcsanz.dev.solsticevigil.net.OpenVigilPayload;
import com.marcsanz.dev.solsticevigil.net.ScorePayload;
import com.marcsanz.dev.solsticevigil.net.VigilSyncPayload;
import com.marcsanz.dev.solsticevigil.registry.ModContent;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterHudLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderHudLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaHudLayers;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.client.registries.DependentDeferredRegister;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** Única puerta de entrada al código de cliente; un servidor dedicado nunca la carga. */
public final class SolsticeVigilClient {
    static final KeyMapping GUIDE_KEY = new KeyMapping("key.solsticevigil.guide", InputConstants.KEY_H, KeyMapping.Category.GAMEPLAY);

    public static void init(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, Config.CLIENT_SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        LivingEmberItem.clientTime = () -> Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getGameTime();

        modBus.addListener((RegisterClientPayloadHandlersEvent event) -> {
            event.register(VigilSyncPayload.TYPE, (payload, context) -> ClientVigils.receive(payload));
            event.register(OpenSheetsPayload.TYPE, (payload, context) -> SheetScreen.receive(payload));
            event.register(ScorePayload.TYPE, (payload, context) -> ClientVigils.total = payload.total());
            event.register(OpenVigilPayload.TYPE, (payload, context) -> Minecraft.getInstance().gui.setScreen(new VigilScreen(payload)));
        });
        modBus.addListener((RegisterKeyMappingsEvent event) -> event.register(GUIDE_KEY));
        modBus.addListener((RegisterHudLayersEvent event) ->
            event.registerAbove(VanillaHudLayers.BOSS_OVERLAY, SolsticeVigil.id("vigil_bar"), VigilHud::render));
        var renderers = DependentDeferredRegister.createEntityRenderers(SolsticeVigil.MOD_ID);
        renderers.registerRenderer(ModContent.WICKSNUFFER, WicksnufferRenderer::new);
        renderers.registerRenderer(ModContent.CINDERTHIEF, context -> new NightRenderer<>(context,
            new CinderthiefModel(context.bakeLayer(CinderthiefModel.LAYER)), 0.25F, "cinderthief", 1));
        renderers.registerRenderer(ModContent.RIMEHAULER, context -> new NightRenderer<>(context,
            new RimehaulerModel(context.bakeLayer(RimehaulerModel.LAYER)), 0.7F, "rimehauler", 1.25F));
        renderers.registerRenderer(ModContent.OLD_MOTHER_RIME, context -> new NightRenderer<>(context,
            new OldMotherRimeModel(context.bakeLayer(OldMotherRimeModel.LAYER)), 0.8F, "old_mother_rime", 1));
        renderers.register(modBus);
        modBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions event) -> {
            event.registerLayerDefinition(WicksnufferModel.LAYER, WicksnufferModel::createLayer);
            event.registerLayerDefinition(CinderthiefModel.LAYER, CinderthiefModel::createLayer);
            event.registerLayerDefinition(RimehaulerModel.LAYER, RimehaulerModel::createLayer);
            event.registerLayerDefinition(OldMotherRimeModel.LAYER, OldMotherRimeModel::createLayer);
        });

        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (!minecraft.isPaused()) {
                ClientVigils.tick();
                NightAtmosphere.tick();
            }
            while (GUIDE_KEY.consumeClick()) {
                if (minecraft.player != null) minecraft.gui.setScreen(new VigilScreen(null));
            }
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> {
            ClientVigils.clear();
            NightAtmosphere.clear();
        });
        NeoForge.EVENT_BUS.addListener(NightAtmosphere::onFog);
        NeoForge.EVENT_BUS.addListener(NightAtmosphere::onFogColor);
        NeoForge.EVENT_BUS.addListener(SolsticeVigilClient::hitIce);
        NeoForge.EVENT_BUS.addListener(CampByDefault::onOpening);
        NeoForge.EVENT_BUS.addListener(CampByDefault::onRender);
        NeoForge.EVENT_BUS.addListener((ItemTooltipEvent event) -> {
            int fuel = SolsticeHearthBlockEntity.fuelValue(event.getItemStack());
            if (fuel > 0) event.getToolTip().add(1, Component.translatable("tooltip.solsticevigil.fuel", fuel).withStyle(ChatFormatting.GOLD));
        });
        // Hace sitio a la barra de la Vigil sin tapar las barras de jefes.
        NeoForge.EVENT_BUS.addListener((RenderHudLayerEvent.Pre event) -> {
            if (event.getName().equals(VanillaHudLayers.BOSS_OVERLAY) && VigilHud.isShown()) {
                event.getGuiGraphics().pose().pushMatrix().translate(0, VigilHud.HEIGHT);
            }
        });
        NeoForge.EVENT_BUS.addListener((RenderHudLayerEvent.Post event) -> {
            if (event.getName().equals(VanillaHudLayers.BOSS_OVERLAY) && VigilHud.isShown()) {
                event.getGuiGraphics().pose().popMatrix();
            }
        });
    }

    private static long lastHit;

    /** Clic izquierdo sobre un brasero helado: en modo aventura el juego no se lo contaría al servidor. */
    private static void hitIce(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!event.isAttack() || minecraft.level == null || !(minecraft.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        BlockState state = minecraft.level.getBlockState(hit.getBlockPos());
        if (state.is(ModContent.VIGIL_BRAZIER.get()) && state.getValue(VigilBrazierBlock.SEALED)) {
            event.setCanceled(true);
            boolean ready = minecraft.level.getGameTime() - lastHit >= Balance.SEAL_HIT_COOLDOWN || minecraft.level.getGameTime() < lastHit;
            event.setSwingHand(ready);
            if (ready) {
                lastHit = minecraft.level.getGameTime();
                ClientPacketDistributor.sendToServer(new HitSealPayload(hit.getBlockPos()));
            }
        }
    }

    private SolsticeVigilClient() {}
}
