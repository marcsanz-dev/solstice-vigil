package com.marcsanz.dev.solsticevigil.camp;

import com.marcsanz.dev.solsticevigil.Balance;
import com.marcsanz.dev.solsticevigil.SolsticeVigil;
import com.marcsanz.dev.solsticevigil.block.HearthFire;
import com.marcsanz.dev.solsticevigil.block.SolsticeHearthBlock;
import com.marcsanz.dev.solsticevigil.block.SolsticeHearthBlockEntity;
import com.marcsanz.dev.solsticevigil.net.ScorePayload;
import com.marcsanz.dev.solsticevigil.vigil.Vigil;
import com.marcsanz.dev.solsticevigil.vigil.VigilManager;
import com.marcsanz.dev.solsticevigil.vigil.VigilStarter;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** El mundo «Campamento del Solsticio»: un claro en un bosque nevado hecho solo para jugar la Vigil. */
public final class Camp {
    public static final ResourceKey<Biome> BIOME = ResourceKey.create(Registries.BIOME, SolsticeVigil.id("camp"));
    /** Nivel del suelo del claro. Depende de las capas de {@code world_preset/camp.json}. */
    static final int FLOOR = -58;
    public static final BlockPos HEARTH = new BlockPos(0, FLOOR, 0);
    private static final double START_FUEL = 120;
    private static final int MENU_DELAY = 40;

    /** Qué se ha hecho ya en este mundo. */
    private static final class State extends SavedData {
        static final Codec<State> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.fieldOf("built").forGetter(s -> s.built),
            UUIDUtil.CODEC_SET.fieldOf("welcomed").forGetter(s -> s.welcomed)
        ).apply(i, State::new));
        static final SavedDataType<State> TYPE = new SavedDataType<>(SolsticeVigil.id("camp"), () -> new State(false, Set.of()), CODEC);

        boolean built;
        final Set<UUID> welcomed;

        State(boolean built, Set<UUID> welcomed) {
            this.built = built;
            this.welcomed = new HashSet<>(welcomed);
        }
    }

    public static boolean isCamp(Level level) {
        return level instanceof ServerLevel server && level.dimension() == Level.OVERWORLD
            && isCamp(server.getChunkSource().getGenerator());
    }

    public static boolean isCamp(ChunkGenerator generator) {
        return generator instanceof FlatLevelSource flat && flat.settings().getBiome().is(BIOME);
    }

    // ---- Mundo ----

    @SubscribeEvent
    static void onServerStarted(ServerStartedEvent event) {
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        if (!isCamp(level)) {
            return;
        }
        State state = level.getDataStorage().computeIfAbsent(State.TYPE);
        if (!state.built) {
            build(server, level, state);
        }
    }

    private static void build(MinecraftServer server, ServerLevel level, State state) {
        BlockPos spawn = CampBuilder.build(level);
        var source = server.createCommandSourceStack(level).withSuppressedOutput();
        for (String command : new String[]{
            "time set 14000", "weather clear 1000000",
            "gamerule advance_time false", "gamerule advance_weather false",
            "gamerule spawn_mobs false", "gamerule spawn_monsters false", "gamerule spawn_phantoms false", "gamerule spawn_patrols false",
            "gamerule spawn_wandering_traders false", "gamerule keep_inventory true", "gamerule respawn_radius 0",
            "gamerule max_snow_accumulation_height 0", "gamerule show_advancement_messages false",
            "setworldspawn " + spawn.getX() + " " + spawn.getY() + " " + spawn.getZ() + " 180 0"}) {
            server.getCommands().performPrefixedCommand(source, command);
        }
        prepareHearth(level, HEARTH);
        state.built = true;
        state.setDirty();
    }

    // ---- Jugadores ----

    @SubscribeEvent
    static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !isCamp(player.level())) {
            return;
        }
        // Antes el equipo traía escudo: se retira también de las partidas ya empezadas.
        Inventory carried = player.getInventory();
        for (int slot = 0; slot < carried.getContainerSize(); slot++) {
            if (carried.getItem(slot).is(Items.SHIELD)) carried.setItem(slot, ItemStack.EMPTY);
        }
        State state = player.level().getDataStorage().computeIfAbsent(State.TYPE);
        if (state.welcomed.add(player.getUUID())) {
            state.setDirty();
            BlockPos spawn = CampBuilder.SPAWN;
            player.teleportTo(player.level(), spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, Set.of(), 180, 0, true);
            if (player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL) {
                player.setGameMode(GameType.ADVENTURE);
            }
            if (player.level().getServer().isSingleplayer()) {
                player.sendSystemMessage(Component.translatable("message.solsticevigil.camp.normal_world"));
            }
            giveKit(player);
        } else if (VigilManager.get(player.level()).atHearth(HEARTH) == null && !player.isSpectator()) {
            giveKit(player);
        }
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % MENU_DELAY != 0 || !player.isAlive()
            || player.isSpectator() || !isCamp(player.level())) {
            return;
        }
        ServerLevel level = player.level();
        ScorePayload.send(player, VigilManager.get(level).sheet().score());
        if (VigilManager.get(level).atHearth(HEARTH) != null || !HEARTH.closerToCenterThan(player.position(), Balance.START_REACH)) {
            return;
        }
        if (player.tickCount == MENU_DELAY) {
            VigilStarter.openMenu(level, HEARTH, player);
        } else {
            player.sendOverlayMessage(Component.translatable("message.solsticevigil.idle", Component.keybind("key.solsticevigil.guide")));
        }
    }

    /** Vuelve a dejar el Hogar listo para jugar otra vez. */
    public static void prepareHearth(ServerLevel level, BlockPos pos) {
        if (isCamp(level) && VigilManager.get(level).atHearth(pos) == null
            && level.getBlockEntity(pos) instanceof SolsticeHearthBlockEntity hearth) {
            hearth.setFuel(Math.max(hearth.fuel(), START_FUEL));
            BlockState state = level.getBlockState(pos);
            if (state.getValue(SolsticeHearthBlock.FIRE) == HearthFire.OFF) {
                level.setBlockAndUpdate(pos, state.setValue(SolsticeHearthBlock.FIRE, HearthFire.LIT));
            }
        }
    }

    /** Repone lo gastado en la partida anterior. */
    public static void resupply(ServerLevel level) {
        if (isCamp(level)) {
            for (ServerPlayer player : level.players()) {
                if (!player.isSpectator()) giveKit(player);
            }
        }
    }

    private static void giveKit(ServerPlayer player) {
        player.setHealth(player.getMaxHealth());
        player.getFoodData().eat(20, 1);
        wear(player, EquipmentSlot.HEAD, Items.IRON_HELMET);
        wear(player, EquipmentSlot.CHEST, Items.IRON_CHESTPLATE);
        wear(player, EquipmentSlot.LEGS, Items.IRON_LEGGINGS);
        wear(player, EquipmentSlot.FEET, Items.IRON_BOOTS);
        // Las ranuras 6 a 9 quedan libres para la Brasa.
        top(player, Items.IRON_SWORD, 1, 0);
        top(player, Items.BOW, 1, 1);
        top(player, Items.COAL, 48, 2);
        top(player, Items.COOKED_BEEF, 16, 3);
        top(player, Items.IRON_PICKAXE, 1, 4);
        top(player, Items.ARROW, 48, 9);
    }

    private static ItemStack lasting(Item item) {
        ItemStack stack = new ItemStack(item);
        if (stack.isDamageableItem()) {
            stack.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
        }
        return stack;
    }

    private static void wear(ServerPlayer player, EquipmentSlot slot, Item item) {
        if (player.getItemBySlot(slot).isEmpty()) {
            player.setItemSlot(slot, lasting(item));
        }
    }

    /** Completa hasta la cantidad indicada, en su ranura si está libre. */
    private static void top(ServerPlayer player, Item item, int count, int slot) {
        Inventory inventory = player.getInventory();
        int missing = count - inventory.countItem(item);
        if (missing <= 0) {
            return;
        }
        ItemStack stack = lasting(item);
        stack.setCount(missing);
        if (inventory.getItem(slot).isEmpty()) {
            inventory.setItem(slot, stack);
        } else {
            inventory.add(stack);
        }
    }

    // ---- Camas ----

    /** Esta noche no se duerme: ni en el campamento ni cerca de una Vigil en marcha. */
    @SubscribeEvent
    static void onUseBed(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (!(event.getLevel() instanceof ServerLevel level) || !level.getBlockState(event.getPos()).is(BlockTags.BEDS)) {
            return;
        }
        Vigil vigil = VigilManager.get(level).nearest(player.position());
        boolean close = vigil != null && vigil.hearthPos().closerToCenterThan(player.position(), Balance.PRESENT_RADIUS);
        if (!close && !isCamp(level)) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.FAIL);
        if (event.getHand() == InteractionHand.MAIN_HAND && player instanceof ServerPlayer serverPlayer) {
            serverPlayer.sendOverlayMessage(Component.translatable("message.solsticevigil.no_sleep"));
        }
    }

    private Camp() {}
}
