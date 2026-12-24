package com.marcsanz.dev.solsticevigil.vigil;

import com.marcsanz.dev.solsticevigil.Balance;
import com.marcsanz.dev.solsticevigil.block.SolsticeHearthBlockEntity;
import com.marcsanz.dev.solsticevigil.item.EmberData;
import com.marcsanz.dev.solsticevigil.item.LivingEmberItem;
import com.marcsanz.dev.solsticevigil.registry.ModContent;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Reglas de la Brasa. La Vigil recuerda qué Brasas siguen vivas y quién las lleva; un objeto sin registro no vale nada. */
public final class Embers {
    private static final String PREVIOUS_SLOT = "solsticevigil.previous_slot";

    public static boolean isEmber(ItemStack stack) {
        return stack.is(ModContent.LIVING_EMBER.get());
    }

    /** Gasta la Brasa que lleva si de verdad vale en esta Vigil. */
    static boolean spend(ServerLevel level, Vigil vigil, ServerPlayer player, ItemStack stack) {
        EmberData data = LivingEmberItem.data(stack);
        if (data == null || !vigil.id().equals(data.vigil()) || !vigil.isEmberAlive(data, player.getUUID(), level.getGameTime())) {
            return false;
        }
        vigil.revokeEmber(data.id());
        stack.shrink(1);
        // Vuelve al arma que llevaba antes de coger la Brasa.
        int previous = player.getPersistentData().getIntOr(PREVIOUS_SLOT, -1);
        if (stack.isEmpty() && Inventory.isHotbarSlot(previous)) {
            select(player, previous);
        }
        return true;
    }

    // ---- Robabrasas ----

    static @Nullable ItemStack carried(ServerLevel level, Vigil vigil, ServerPlayer player) {
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            EmberData data = isEmber(stack) ? LivingEmberItem.data(stack) : null;
            if (data != null && vigil.isEmberAlive(data, player.getUUID(), level.getGameTime())) return stack;
        }
        return null;
    }

    public static boolean isRobbable(ServerLevel level, Vigil vigil, ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && player.level() == level && vigil.hasEmber(player.getUUID())
            && !vigil.wasRobbedRecently(player.getUUID(), level.getGameTime()) && carried(level, vigil, player) != null;
    }

    public static @Nullable ServerPlayer robbablePlayer(ServerLevel level, Vigil vigil, net.minecraft.world.phys.Vec3 from, double range) {
        ServerPlayer best = null;
        for (ServerPlayer player : level.players()) {
            double distance = player.position().distanceTo(from);
            if (distance < range && (best == null || distance < best.position().distanceTo(from)) && isRobbable(level, vigil, player)) {
                best = player;
            }
        }
        return best;
    }

    /** Pasa la Brasa del jugador a la criatura. Solo hay una inscrita, así que nunca se duplica. */
    public static @Nullable EmberData steal(ServerLevel level, Vigil vigil, ServerPlayer player, UUID thief) {
        ItemStack stack = carried(level, vigil, player);
        if (stack == null) {
            return null;
        }
        EmberData data = LivingEmberItem.data(stack);
        stack.shrink(1);
        vigil.passEmber(data, thief);
        vigil.add(Stat.STOLEN);
        vigil.markRobbed(player.getUUID(), level.getGameTime());
        return data;
    }

    public static void giveBack(ServerLevel level, Vigil vigil, EmberData data, UUID thief, UUID victim) {
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(victim);
        int slot = player == null ? -1 : freeHotbarSlot(player.getInventory());
        if (!vigil.isEmberAlive(data, thief, level.getGameTime()) || slot < 0 || !player.isAlive() || player.level() != level || vigil.hasEmber(victim)) {
            vigil.revokeEmber(data.id());
            return;
        }
        vigil.passEmber(data, victim);
        vigil.add(Stat.RECOVERED);
        ItemStack stack = new ItemStack(ModContent.LIVING_EMBER.get());
        stack.set(ModContent.EMBER_DATA.get(), data);
        player.getInventory().setItem(slot, stack);
        player.sendOverlayMessage(Component.translatable("message.solsticevigil.ember.recovered"));
        level.playSound(null, player.blockPosition(), ModContent.SOUND_EMBER_TAKE.get(), SoundSource.PLAYERS, 1.0F, 1.2F);
        Awards.grant(player, "give_that_back");
    }

    /** El frío de la Vieja Escarcha consume más deprisa todo lo que lleve. */
    static void hasten(ServerPlayer player, Vigil vigil, int ticks) {
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            EmberData data = LivingEmberItem.data(inventory.getItem(slot));
            if (data != null && data.vigil().equals(vigil.id())) {
                inventory.getItem(slot).set(ModContent.EMBER_DATA.get(), vigil.hasten(data, ticks));
            }
        }
    }

    public static void take(ServerLevel level, Vigil vigil, SolsticeHearthBlockEntity hearth, ServerPlayer player) {
        if (vigil.phase().isEnding()) {
            return;
        }
        if (vigil.hasEmber(player.getUUID())) {
            player.sendOverlayMessage(Component.translatable("message.solsticevigil.ember.already"));
            return;
        }
        if (hearth.fuel() < Balance.EMBER_FUEL_COST) {
            player.sendOverlayMessage(Component.translatable("message.solsticevigil.ember.no_fuel"));
            return;
        }
        Inventory inventory = player.getInventory();
        int previous = inventory.getSelectedSlot();
        int slot = freeHotbarSlot(inventory);
        if (slot < 0) {
            player.sendOverlayMessage(Component.translatable("message.solsticevigil.ember.no_room"));
            return;
        }
        select(player, slot);
        player.getPersistentData().putInt(PREVIOUS_SLOT, previous);
        hearth.setFuel(hearth.fuel() - Balance.EMBER_FUEL_COST);
        EmberData data = vigil.kindle(player.getUUID(), level.getGameTime());
        ItemStack stack = new ItemStack(ModContent.LIVING_EMBER.get());
        stack.set(ModContent.EMBER_DATA.get(), data);
        inventory.setSelectedItem(stack);
        level.playSound(null, vigil.hearthPos(), ModContent.SOUND_EMBER_TAKE.get(), SoundSource.PLAYERS, 1.0F, 0.95F + level.getRandom().nextFloat() * 0.1F);
    }

    private static int freeHotbarSlot(Inventory inventory) {
        if (inventory.getSelectedItem().isEmpty()) {
            return inventory.getSelectedSlot();
        }
        for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
            if (inventory.getItem(slot).isEmpty()) return slot;
        }
        return -1;
    }

    private static void select(ServerPlayer player, int slot) {
        if (player.getInventory().getSelectedSlot() != slot) {
            player.getInventory().setSelectedSlot(slot);
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket(slot));
        }
    }

    public static void giveToBrazier(ServerLevel level, BlockPos pos, ServerPlayer player, ItemStack stack) {
        EmberData data = LivingEmberItem.data(stack);
        Vigil vigil = VigilManager.get(level).withBrazier(pos);
        if (data == null || vigil == null || vigil.phase().isEnding() || !vigil.id().equals(data.vigil())) {
            player.sendOverlayMessage(Component.translatable("message.solsticevigil.ember.not_linked"));
            return;
        }
        LinkedBrazier brazier = vigil.brazierAt(pos);
        if (brazier == null || !vigil.isEmberAlive(data, player.getUUID(), level.getGameTime())) {
            return;
        }
        if (brazier.isSealed()) {
            // La Brasa funde el hielo, pero no llega a calentar.
            if (spend(level, vigil, player, stack)) {
                vigil.unseal(level, brazier, player);
            }
            return;
        }
        if (brazier.heat() >= Balance.MAX_HEAT) {
            player.sendOverlayMessage(Component.translatable("message.solsticevigil.ember.full"));
            return;
        }
        if (!spend(level, vigil, player, stack)) {
            return;
        }
        vigil.warm(level, brazier, Balance.EMBER_HEAT);
        level.playSound(null, pos, ModContent.SOUND_EMBER_GIVE.get(), SoundSource.BLOCKS, 1.0F, 0.95F + level.getRandom().nextFloat() * 0.1F);
        level.sendParticles(ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 8, 0.15, 0.1, 0.15, 0);
        level.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 20, 0.2, 0.2, 0.2, 0.05);
    }

    /** Cada tick de cada jugador: elimina las Brasas inválidas y las que estén fuera de su inventario. */
    public static void tickPlayer(ServerPlayer player) {
        ServerLevel level = player.level();
        VigilManager manager = VigilManager.get(level);
        ItemStack valid = null;
        boolean expired = false;

        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!isEmber(stack)) continue;
            if (valid == null && isAlive(manager, stack, player, level.getGameTime())) {
                valid = stack;
            } else {
                expired = true;
                inventory.setItem(slot, ItemStack.EMPTY);
            }
        }
        ItemStack carried = player.containerMenu.getCarried();
        if (isEmber(carried)) {
            if (valid == null && isAlive(manager, carried, player, level.getGameTime())) {
                valid = carried;
            } else {
                expired = true;
                player.containerMenu.setCarried(ItemStack.EMPTY);
            }
        }
        // Cofres, mesas y cualquier otra ranura abierta: la Brasa se pierde al entrar.
        for (Slot slot : player.containerMenu.slots) {
            if (slot.container != inventory && isEmber(slot.getItem())) {
                expired = true;
                slot.set(ItemStack.EMPTY);
            }
        }

        EmberData data = valid == null ? null : LivingEmberItem.data(valid);
        for (Vigil vigil : manager.all()) {
            vigil.keepOnlyEmber(player.getUUID(), data == null ? null : data.id());
        }
        if (expired) {
            level.playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.4F, 1.6F);
        }
        if (data != null) {
            aliveEffects(level, player, valid, data);
        }
    }

    private static boolean isAlive(VigilManager manager, ItemStack stack, Player player, long now) {
        EmberData data = LivingEmberItem.data(stack);
        Vigil vigil = data == null ? null : manager.byId(data.vigil());
        return vigil != null && vigil.isEmberAlive(data, player.getUUID(), now);
    }

    private static void aliveEffects(ServerLevel level, ServerPlayer player, ItemStack stack, EmberData data) {
        long left = data.remaining(level.getGameTime());
        if (left <= Balance.EMBER_WARNING_TICKS && left % 20 == 0) {
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(
                net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(ModContent.SOUND_EMBER_DYING.get()),
                SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 1.0F, 1.0F, level.getRandom().nextLong()));
        }
        if (stack == player.getMainHandItem() && level.getGameTime() % 3 == 0) {
            double yaw = Math.toRadians(player.yBodyRot);
            double x = player.getX() - Math.sin(yaw) * 0.45 - Math.cos(yaw) * 0.35;
            double z = player.getZ() + Math.cos(yaw) * 0.45 - Math.sin(yaw) * 0.35;
            level.sendParticles(ParticleTypes.SMALL_FLAME, x, player.getY() + 0.95, z, 1, 0.05, 0.05, 0.05, 0.005);
        }
    }

    /** Jugador con una Brasa viva en la mano principal cerca de un punto. */
    public static @Nullable Player repellingPlayer(ServerLevel level, Vigil vigil, net.minecraft.world.phys.Vec3 pos) {
        for (ServerPlayer player : level.players()) {
            EmberData data = isEmber(player.getMainHandItem()) ? LivingEmberItem.data(player.getMainHandItem()) : null;
            if (data != null && !player.isSpectator() && player.isAlive()
                && player.position().subtract(pos).horizontalDistance() < Balance.EMBER_REPEL_RADIUS && Math.abs(player.getY() - pos.y) < 4
                && vigil.isEmberAlive(data, player.getUUID(), level.getGameTime())) {
                return player;
            }
        }
        return null;
    }

    /** Muerte, desconexión o cambio de dimensión. */
    public static void revokeAll(ServerPlayer player) {
        for (Vigil vigil : VigilManager.get(player.level()).all()) {
            vigil.forgetHolder(player.getUUID());
        }
    }

    private Embers() {}
}
