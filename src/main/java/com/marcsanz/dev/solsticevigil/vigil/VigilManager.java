package com.marcsanz.dev.solsticevigil.vigil;

import com.marcsanz.dev.solsticevigil.SolsticeVigil;
import com.marcsanz.dev.solsticevigil.block.HearthFire;
import com.marcsanz.dev.solsticevigil.block.SolsticeHearthBlock;
import com.marcsanz.dev.solsticevigil.block.VigilBrazierBlock;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Las Vigils de una dimensión. Se guarda con el mundo. */
public final class VigilManager extends SavedData {
    public static final Codec<VigilManager> CODEC = RecordCodecBuilder.create(i -> i.group(
        Vigil.CODEC.listOf().fieldOf("vigils").forGetter(manager -> List.copyOf(manager.vigils)),
        Codec.INT.optionalFieldOf("completed_levels", 0).forGetter(manager -> manager.completed),
        ScoreSheet.CODEC.listOf().optionalFieldOf("sheets", List.of()).forGetter(manager -> List.copyOf(manager.sheets))
    ).apply(i, VigilManager::new));
    private static final SavedDataType<VigilManager> TYPE =
        new SavedDataType<>(SolsticeVigil.id("vigils"), () -> new VigilManager(List.of(), 0, List.of()), CODEC);

    private final List<Vigil> vigils;

    /** Niveles superados en la partida actual, un bit por cada uno. */
    private int completed;
    /** Una hoja por partida; la última es la actual. Nunca está vacía. */
    private final List<ScoreSheet> sheets;

    private VigilManager(List<Vigil> vigils, int completed, List<ScoreSheet> sheets) {
        this.vigils = new ArrayList<>(vigils);
        this.completed = completed;
        this.sheets = new ArrayList<>(sheets);
        if (sheets.isEmpty()) this.sheets.add(ScoreSheet.blank(completed));
    }

    // ---- Hojas de estadísticas ----

    private static final int RECENT_SHEETS = 200;

    public List<ScoreSheet> sheets() {
        return sheets;
    }

    /** Las que se envían al jugador, para que el paquete no crezca sin fin. */
    public List<ScoreSheet> recentSheets() {
        List<ScoreSheet> recent = new ArrayList<>(sheets.subList(firstRecentSheet() - 1, sheets.size()));
        for (Vigil vigil : vigils) {
            if (!vigil.phase().isEnding()) recent.set(recent.size() - 1, vigil.liveSheet(recent.getLast()));
        }
        return recent;
    }

    public int firstRecentSheet() {
        return Math.max(0, sheets.size() - RECENT_SHEETS) + 1;
    }

    /** El mejor total de las partidas terminadas antes de la actual. */
    int previousRecord() {
        return sheets.subList(0, sheets.size() - 1).stream().filter(ScoreSheet::isComplete).mapToInt(ScoreSheet::score).max().orElse(0);
    }

    public ScoreSheet sheet() {
        return sheets.getLast();
    }

    /** Empieza otra partida desde el primer nivel. Falso si la actual no está terminada o hay una Vigil en marcha. */
    public boolean newSheet() {
        if (!sheet().isComplete() || !vigils.isEmpty()) return false;
        completed = 0;
        sheets.add(ScoreSheet.blank(0));
        setDirty();
        return true;
    }

    /** Las hojas de esta dimensión o, si aquí no se ha jugado, las de la superficie. */
    public static VigilManager withSheets(ServerLevel level) {
        VigilManager here = get(level);
        return here.completed != 0 || here.sheets.size() > 1 ? here : get(level.getServer().overworld());
    }

    // ---- Niveles ----

    public int completed() {
        return completed;
    }

    /** Verdadero si es la primera vez. */
    public boolean complete(VigilMode mode) {
        boolean first = (completed & 1 << mode.ordinal()) == 0;
        completed |= 1 << mode.ordinal();
        setDirty();
        return first;
    }

    /** Los premios de cada nivel se ganan una sola vez por partida. */
    public boolean isCompleted(VigilMode mode) {
        return (completed & 1 << mode.ordinal()) != 0;
    }

    /** Vuelve a dar por pendiente un nivel. Para las pruebas, que comparten mundo. */
    public void forget(VigilMode mode) {
        completed &= ~(1 << mode.ordinal());
    }

    /** El primer nivel está siempre abierto; cada uno de los demás, al superar el anterior. */
    public static boolean isUnlocked(int completed, VigilMode mode) {
        return mode.ordinal() == 0 || (completed & 1 << mode.ordinal() - 1) != 0;
    }

    public static VigilManager get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    public List<Vigil> all() {
        return vigils;
    }

    public void add(Vigil vigil) {
        vigils.add(vigil);
        setDirty();
    }

    public @Nullable Vigil byId(UUID id) {
        for (Vigil vigil : vigils) {
            if (!vigil.isFinished() && vigil.id().equals(id)) return vigil;
        }
        return null;
    }

    public @Nullable Vigil atHearth(BlockPos pos) {
        for (Vigil vigil : vigils) {
            if (!vigil.isFinished() && vigil.hearthPos().equals(pos)) return vigil;
        }
        return null;
    }

    public @Nullable Vigil withBrazier(BlockPos pos) {
        for (Vigil vigil : vigils) {
            if (!vigil.isFinished() && vigil.brazierAt(pos) != null) return vigil;
        }
        return null;
    }

    public @Nullable Vigil nearest(Vec3 pos) {
        Vigil best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Vigil vigil : vigils) {
            if (vigil.isFinished()) continue;
            double distance = Vec3.atCenterOf(vigil.hearthPos()).distanceToSqr(pos);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = vigil;
            }
        }
        return best;
    }

    public void tick(ServerLevel level) {
        if (vigils.isEmpty()) {
            return;
        }
        for (Vigil vigil : List.copyOf(vigils)) {
            vigil.tick(level);
        }
        vigils.removeIf(Vigil::isFinished);
        setDirty();
    }

    public boolean owns(BlockPos pos) {
        return atHearth(pos) != null || withBrazier(pos) != null;
    }

    /** Si un bloque quedó marcado sin Vigil (mundo copiado, datos borrados), lo libera para que se pueda romper. */
    public static void releaseIfOrphan(Level level, BlockPos pos, BlockState state) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        if (state.getValueOrElse(SolsticeHearthBlock.ACTIVE, false) && get(server).atHearth(pos) == null) {
            level.setBlockAndUpdate(pos, state.setValue(SolsticeHearthBlock.ACTIVE, false).setValue(SolsticeHearthBlock.FIRE, HearthFire.OFF));
        } else if (state.getValueOrElse(VigilBrazierBlock.LINKED, false) && get(server).withBrazier(pos) == null) {
            level.setBlockAndUpdate(pos, state.setValue(VigilBrazierBlock.LINKED, false).setValue(VigilBrazierBlock.SEALED, false));
        }
    }
}
