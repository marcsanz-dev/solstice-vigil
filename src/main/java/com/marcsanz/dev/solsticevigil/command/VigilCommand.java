package com.marcsanz.dev.solsticevigil.command;

import com.marcsanz.dev.solsticevigil.Balance;
import com.marcsanz.dev.solsticevigil.block.SolsticeHearthBlockEntity;
import com.marcsanz.dev.solsticevigil.entity.VigilCreature;
import com.marcsanz.dev.solsticevigil.registry.ModContent;
import com.marcsanz.dev.solsticevigil.vigil.LinkedBrazier;
import com.marcsanz.dev.solsticevigil.vigil.LossCause;
import com.marcsanz.dev.solsticevigil.vigil.Vigil;
import com.marcsanz.dev.solsticevigil.vigil.VigilManager;
import com.marcsanz.dev.solsticevigil.vigil.VigilMode;
import com.marcsanz.dev.solsticevigil.vigil.VigilPhase;
import com.marcsanz.dev.solsticevigil.vigil.VigilSpawner;
import com.marcsanz.dev.solsticevigil.vigil.VigilStarter;
import net.minecraft.commands.arguments.IntegerArgument;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** {@code /solsticevigil}: órdenes de prueba. Actúan sobre la Vigil más cercana. */
public final class VigilCommand {
    private static final int HEARTH_SEARCH = 24;
    private static final SimpleCommandExceptionType NO_VIGIL = error("no_vigil");
    private static final SimpleCommandExceptionType NO_HEARTH = error("no_hearth");
    private static final SimpleCommandExceptionType CANNOT_START = error("cannot_start");
    private static final SimpleCommandExceptionType NO_SPAWN = error("no_spawn");

    private interface Action {
        void run(ServerLevel level, Vigil vigil) throws CommandSyntaxException;
    }

    public static void register(RegisterCommandsEvent event) {
        var root = Commands.literal("solsticevigil").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS));
        var start = Commands.literal("start").executes(c -> start(c, VigilMode.SNUFFERS));
        for (VigilMode mode : VigilMode.values()) {
            start.then(Commands.literal(mode.getSerializedName()).executes(c -> start(c, mode)));
        }
        root.then(start);
        root.then(Commands.literal("stop").executes(c -> act(c, "stop", (level, vigil) -> vigil.cancel(level))));
        root.then(Commands.literal("win").executes(c -> act(c, "win", (level, vigil) -> vigil.win(level))));
        root.then(Commands.literal("lose").executes(c -> act(c, "lose", (level, vigil) -> vigil.lose(level, LossCause.BRAZIERS.key()))));
        root.then(Commands.literal("status").executes(VigilCommand::status));

        var phase = Commands.literal("phase");
        for (VigilPhase target : List.of(VigilPhase.KINDLING, VigilPhase.DUSK, VigilPhase.MIDNIGHT, VigilPhase.COLDEST_HOUR)) {
            phase.then(Commands.literal(target.getSerializedName()).executes(c -> act(c, "phase", (level, vigil) -> vigil.jumpTo(level, target))));
        }
        root.then(phase);

        root.then(Commands.literal("heat").then(Commands.argument("amount", IntegerArgument.integer(0, (int) Balance.MAX_HEAT))
            .executes(c -> act(c, "heat", (level, vigil) -> {
                for (LinkedBrazier brazier : vigil.braziers()) {
                    vigil.setHeat(level, brazier, IntegerArgument.getInteger(c, "amount"));
                }
            }))));
        root.then(Commands.literal("fuel").then(Commands.argument("amount", IntegerArgument.integer(0, (int) Balance.MAX_FUEL))
            .executes(VigilCommand::fuel)));
        var spawn = Commands.literal("spawn");
        spawn.then(Commands.literal("wicksnuffer").executes(c -> spawn(c, ModContent.WICKSNUFFER.get())));
        spawn.then(Commands.literal("cinderthief").executes(c -> spawn(c, ModContent.CINDERTHIEF.get())));
        spawn.then(Commands.literal("rimehauler").executes(c -> spawn(c, ModContent.RIMEHAULER.get())));
        spawn.then(Commands.literal("old_mother_rime").executes(c -> act(c, "spawn", (level, vigil) -> {
            if (!vigil.summonBoss(level)) throw NO_SPAWN.create();
        })));
        root.then(spawn);
        event.getDispatcher().register(root);
    }

    private static <T extends Mob & VigilCreature> int spawn(CommandContext<CommandSourceStack> context, EntityType<T> type) throws CommandSyntaxException {
        return act(context, "spawn", (level, vigil) -> {
            LinkedBrazier target = VigilSpawner.pickBrazier(vigil, level.getRandom());
            if (target == null || VigilSpawner.spawn(level, vigil, type, target) == null) {
                throw NO_SPAWN.create();
            }
        });
    }

    private static int act(CommandContext<CommandSourceStack> context, String key, Action action) throws CommandSyntaxException {
        action.run(context.getSource().getLevel(), nearest(context));
        return done(context, key);
    }

    private static int done(CommandContext<CommandSourceStack> context, String key) {
        context.getSource().sendSuccess(() -> Component.translatable("commands.solsticevigil." + key), true);
        return 1;
    }

    private static Vigil nearest(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Vigil vigil = VigilManager.get(context.getSource().getLevel()).nearest(context.getSource().getPosition());
        if (vigil == null) throw NO_VIGIL.create();
        return vigil;
    }

    private static BlockPos nearestHearth(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerLevel level = context.getSource().getLevel();
        BlockPos center = BlockPos.containing(context.getSource().getPosition());
        for (BlockPos pos : BlockPos.withinBoxByManhattanDistance(center, HEARTH_SEARCH, 12, HEARTH_SEARCH)) {
            if (level.isLoaded(pos) && level.getBlockState(pos).is(ModContent.SOLSTICE_HEARTH.get())) {
                return pos.immutable();
            }
        }
        throw NO_HEARTH.create();
    }

    private static int start(CommandContext<CommandSourceStack> context, VigilMode mode) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        UUID starter = source.getEntity() == null ? net.minecraft.util.Util.NIL_UUID : source.getEntity().getUUID();
        if (VigilStarter.start(source.getLevel(), nearestHearth(context), starter, mode) == null) {
            throw CANNOT_START.create();
        }
        return done(context, "start");
    }

    private static int fuel(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        if (context.getSource().getLevel().getBlockEntity(nearestHearth(context)) instanceof SolsticeHearthBlockEntity hearth) {
            hearth.setFuel(IntegerArgument.getInteger(context, "amount"));
        }
        return done(context, "fuel");
    }

    private static int status(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Vigil vigil = nearest(context);
        ServerLevel level = context.getSource().getLevel();
        double fuel = level.isLoaded(vigil.hearthPos()) && level.getBlockEntity(vigil.hearthPos()) instanceof SolsticeHearthBlockEntity hearth ? hearth.fuel() : -1;
        String heats = vigil.braziers().stream().map(b -> String.format(java.util.Locale.ROOT, "%.1f", b.heat()) + (b.isSealed() ? "*" : "")).collect(Collectors.joining(" / "));
        String losses = java.util.Arrays.stream(LossCause.values()).map(c -> c.key() + "=" + vigil.lossCounter(c)).collect(Collectors.joining(" "));
        context.getSource().sendSuccess(() -> Component.translatable("commands.solsticevigil.status",
            vigil.hearthPos().toShortString(), vigil.phase().getSerializedName(), vigil.ticksLeft() / 20, String.format(java.util.Locale.ROOT, "%.1f", fuel), heats,
            vigil.creatures().size(), vigil.maxCreatures() + vigil.maxThieves(), vigil.participants().size(), vigil.difficulty(), losses,
            vigil.boss() == null ? "-" : String.format(java.util.Locale.ROOT, "%.1f m, %d/%d", vigil.boss().distance(), vigil.boss().received(), vigil.boss().needed())), false);
        return 1;
    }

    private static SimpleCommandExceptionType error(String key) {
        return new SimpleCommandExceptionType(Component.translatable("commands.solsticevigil.error." + key));
    }

    private VigilCommand() {}
}
