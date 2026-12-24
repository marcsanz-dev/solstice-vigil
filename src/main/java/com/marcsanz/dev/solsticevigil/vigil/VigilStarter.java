package com.marcsanz.dev.solsticevigil.vigil;

import com.marcsanz.dev.solsticevigil.Balance;
import com.marcsanz.dev.solsticevigil.Config;
import com.marcsanz.dev.solsticevigil.block.SolsticeHearthBlockEntity;
import com.marcsanz.dev.solsticevigil.block.VigilBrazierBlock;
import com.marcsanz.dev.solsticevigil.camp.Camp;
import com.marcsanz.dev.solsticevigil.net.OpenVigilPayload;
import com.marcsanz.dev.solsticevigil.registry.ModContent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

/** Requisitos para empezar y búsqueda de braseros. */
public final class VigilStarter {
    private static final long NIGHT_START = 13_000;
    private static final long NIGHT_END = 23_000;

    /** Devuelve los braseros válidos, del más cercano al más lejano. El empate lo decide la posición. */
    public static List<BlockPos> findBraziers(ServerLevel level, BlockPos hearth) {
        int radius = (int) Balance.BRAZIER_MAX_DISTANCE;
        int height = Balance.BRAZIER_MAX_HEIGHT;
        VigilManager manager = VigilManager.get(level);
        List<BlockPos> found = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(hearth.offset(-radius, -height, -radius), hearth.offset(radius, height, radius))) {
            double distance = horizontalDistanceSqr(hearth, pos);
            if (distance < Balance.BRAZIER_MIN_DISTANCE * Balance.BRAZIER_MIN_DISTANCE
                || distance > Balance.BRAZIER_MAX_DISTANCE * Balance.BRAZIER_MAX_DISTANCE || !level.isLoaded(pos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            // La marca LINKED puede quedar huérfana tras un corte de luz: decide el registro de Vigils, no el bloque.
            if (state.is(ModContent.VIGIL_BRAZIER.get()) && (!state.getValue(VigilBrazierBlock.LINKED) || manager.withBrazier(pos) == null) && isFree(level, pos.above())) {
                found.add(pos.immutable());
            }
        }
        found.sort(Comparator.<BlockPos>comparingDouble(pos -> horizontalDistanceSqr(hearth, pos)).thenComparing(Comparator.naturalOrder()));
        return found;
    }

    static double horizontalDistanceSqr(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX(), dz = a.getZ() - b.getZ();
        return dx * dx + dz * dz;
    }

    static boolean isFree(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty();
    }

    /** Primer requisito que falla, o nulo si se puede empezar. */
    public static @Nullable String firstFailure(ServerLevel level, BlockPos hearthPos) {
        if (!Config.allows(level)) return "dimension";
        long time = Math.floorMod(level.getDefaultClockTime(), 24_000L);
        if (time < NIGHT_START || time >= NIGHT_END) return "daytime";
        if (!isFree(level, hearthPos.above())) return "covered";
        if (!(level.getBlockEntity(hearthPos) instanceof SolsticeHearthBlockEntity hearth) || hearth.fuel() < Balance.START_FUEL) return "fuel";
        if (findBraziers(level, hearthPos).isEmpty()) return "braziers";
        for (Vigil other : VigilManager.get(level).all()) {
            if (!other.isFinished() && horizontalDistanceSqr(other.hearthPos(), hearthPos) < Config.distanceBetweenVigils() * Config.distanceBetweenVigils()) return "nearby";
        }
        return null;
    }

    /** Enseña la guía y el botón de empezar. */
    public static void openMenu(ServerLevel level, BlockPos hearthPos, ServerPlayer player) {
        Camp.prepareHearth(level, hearthPos);
        String failure = firstFailure(level, hearthPos);
        int fuel = level.getBlockEntity(hearthPos) instanceof SolsticeHearthBlockEntity hearth ? hearth.displayFuel() : 0;
        int braziers = Math.min(findBraziers(level, hearthPos).size(), Balance.MAX_BRAZIERS);
        if (player.connection.hasChannel(OpenVigilPayload.TYPE)) {
            PacketDistributor.sendToPlayer(player, new OpenVigilPayload(hearthPos, fuel, braziers, failure == null ? "" : failure,
                VigilManager.get(level).completed()));
        }
    }

    /** Llega desde el botón: todo se vuelve a comprobar aquí, porque el cliente puede mentir o llegar tarde. */
    public static void tryStart(ServerLevel level, BlockPos hearthPos, ServerPlayer player, VigilMode mode) {
        if (!player.isAlive() || player.isSpectator() || !level.isLoaded(hearthPos)
            || !hearthPos.closerToCenterThan(player.position(), Balance.START_REACH)
            || !level.getBlockState(hearthPos).is(ModContent.SOLSTICE_HEARTH.get()) || VigilManager.get(level).atHearth(hearthPos) != null) {
            return;
        }
        VigilManager.releaseIfOrphan(level, hearthPos, level.getBlockState(hearthPos));
        Camp.prepareHearth(level, hearthPos);
        String failure = firstFailure(level, hearthPos);
        if (failure != null) {
            player.sendOverlayMessage(Component.translatable("message.solsticevigil.start." + failure));
            return;
        }
        if (!VigilManager.isUnlocked(VigilManager.get(level).completed(), mode)) {
            player.sendOverlayMessage(Component.translatable("message.solsticevigil.start.locked"));
            return;
        }
        if (start(level, hearthPos, player.getUUID(), mode) == null) {
            return;
        }
        Camp.resupply(level);
        level.playSound(null, hearthPos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1.0F, 0.8F);
    }

    public static @Nullable Vigil start(ServerLevel level, BlockPos hearthPos, UUID starter) {
        return start(level, hearthPos, starter, VigilMode.HAULERS);
    }

    /** Empieza sin mirar los requisitos. Solo falla si no hay ningún brasero o el Hogar ya está en uso. */
    public static @Nullable Vigil start(ServerLevel level, BlockPos hearthPos, UUID starter, VigilMode mode) {
        VigilManager manager = VigilManager.get(level);
        List<BlockPos> braziers = findBraziers(level, hearthPos);
        if (braziers.isEmpty() || manager.atHearth(hearthPos) != null || !(level.getBlockEntity(hearthPos) instanceof SolsticeHearthBlockEntity)) {
            return null;
        }
        Vigil vigil = new Vigil(hearthPos, starter, braziers.subList(0, Math.min(braziers.size(), Balance.MAX_BRAZIERS)), mode);
        manager.add(vigil);
        vigil.begin(level);
        return vigil;
    }

    private VigilStarter() {}
}
