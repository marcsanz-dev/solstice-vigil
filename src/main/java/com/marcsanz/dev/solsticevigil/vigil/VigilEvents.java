package com.marcsanz.dev.solsticevigil.vigil;

import com.marcsanz.dev.solsticevigil.block.SolsticeHearthBlock;
import com.marcsanz.dev.solsticevigil.block.VigilBrazierBlock;
import com.marcsanz.dev.solsticevigil.entity.OldMotherRime;
import com.marcsanz.dev.solsticevigil.entity.VigilCreature;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.TriState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

public final class VigilEvents {
    @SubscribeEvent
    static void onLevelTick(LevelTickEvent.Post event) {
        // Con /tick freeze también se detiene la Vigil, como el resto del mundo.
        if (event.getLevel() instanceof ServerLevel level && level.tickRateManager().runsNormally()) {
            VigilManager.get(level).tick(level);
        }
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.isAlive()) {
            Embers.tickPlayer(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Embers.revokeAll(player);
        } else if (event.getEntity() instanceof VigilCreature creature && event.getSource().getEntity() instanceof ServerPlayer
            && event.getEntity().level() instanceof ServerLevel level) {
            for (Vigil vigil : VigilManager.get(level).all()) {
                if (vigil.creatures().contains(creature)) vigil.addKill(creature, event.getSource());
            }
        }
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Embers.revokeAll(player);
        }
    }

    /** Una Brasa nunca existe en el suelo: tirarla o morir con ella la apaga. */
    @SubscribeEvent
    static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getEntity() instanceof ItemEntity item && Embers.isEmber(item.getItem())) {
            event.setCanceled(true);
        }
    }

    /** Marcos, soportes de armadura, allays: ninguna entidad puede quedarse la Brasa, salvo la Vieja Escarcha. */
    @SubscribeEvent
    static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (Embers.isEmber(event.getEntity().getItemInHand(event.getHand())) && !(event.getTarget() instanceof OldMotherRime)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        }
    }

    @SubscribeEvent
    static void onBlockInteract(PlayerInteractEvent.RightClickBlock event) {
        BlockState state = event.getLevel().getBlockState(event.getPos());
        boolean ours = state.getBlock() instanceof SolsticeHearthBlock || state.getBlock() instanceof VigilBrazierBlock;
        ItemStack held = event.getEntity().getItemInHand(event.getHand());
        if (Embers.isEmber(held)) {
            if (ours) {
                event.setUseBlock(TriState.TRUE);
            } else if (state.hasBlockEntity() && state.getMenuProvider(event.getLevel(), event.getPos()) == null) {
                // Estantes, vasijas y similares guardan objetos sin abrir una pantalla.
                event.setUseBlock(TriState.FALSE);
            }
        } else if (held.isEmpty() && event.getHand() == InteractionHand.MAIN_HAND
            && state.getBlock() instanceof SolsticeHearthBlock) {
            // Permite agacharse con la mano vacía aunque la otra mano lleve un escudo.
            event.setUseBlock(TriState.TRUE);
        }
    }

    @SubscribeEvent
    static void onBreak(BreakBlockEvent event) {
        if (event.getLevel() instanceof ServerLevel level && VigilManager.get(level).owns(event.getPos())) {
            event.setCanceled(true);
        }
    }

    private VigilEvents() {}
}
