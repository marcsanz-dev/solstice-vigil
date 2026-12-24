package com.marcsanz.dev.solsticevigil.vigil;

import com.marcsanz.dev.solsticevigil.Balance;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;

/** Una hoja: una partida entera, con sus cuatro niveles. Cada nivel suma todos los intentos hasta que se supera, y ahí se cierra. */
public final class ScoreSheet {
    public static final class Entry {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.listOf().fieldOf("counts").forGetter(e -> Arrays.stream(e.counts).boxed().toList()),
            Codec.INT.fieldOf("attempts").forGetter(e -> e.attempts),
            Codec.BOOL.fieldOf("won").forGetter(e -> e.won),
            Codec.INT.fieldOf("score").forGetter(e -> e.score)
        ).apply(i, Entry::new));

        private final int[] counts;
        private int attempts;
        private boolean won;
        private int score;

        private Entry(List<Integer> counts, int attempts, boolean won, int score) {
            this.counts = Arrays.copyOf(counts.stream().mapToInt(Integer::intValue).toArray(), Stat.COUNT);
            this.attempts = attempts;
            this.won = won;
            this.score = score;
        }

        public int count(Stat stat) { return counts[stat.ordinal()]; }
        public int attempts() { return attempts; }
        public boolean won() { return won; }
        public int score() { return score; }
        /** Falso si no se ha jugado, o si se superó antes de que hubiera hojas. */
        public boolean played() { return attempts > 0; }
    }

    public static final Codec<ScoreSheet> CODEC = Entry.CODEC.listOf().xmap(ScoreSheet::new, sheet -> sheet.entries);

    private final List<Entry> entries;

    private ScoreSheet(List<Entry> saved) {
        entries = new ArrayList<>(saved);
        while (entries.size() < VigilMode.values().length) entries.add(new Entry(List.of(), 0, false, 0));
    }

    /** Una hoja en blanco, salvo los niveles ya superados, un bit por cada uno. */
    static ScoreSheet blank(int completed) {
        ScoreSheet sheet = new ScoreSheet(List.of());
        for (VigilMode mode : VigilMode.values()) sheet.entry(mode).won = (completed & 1 << mode.ordinal()) != 0;
        return sheet;
    }

    public Entry entry(VigilMode mode) {
        return entries.get(mode.ordinal());
    }

    /** Los cuatro niveles superados: ya no cambia. */
    public boolean isComplete() {
        return entries.stream().allMatch(Entry::won);
    }

    public int score() {
        return entries.stream().mapToInt(Entry::score).sum();
    }

    /** Apunta un intento terminado. Repetir un nivel ya superado no cuenta. */
    public void record(VigilMode mode, int[] counts, boolean won, int litAtDawn) {
        Entry entry = entry(mode);
        if (entry.won) return;
        for (int i = 0; i < counts.length; i++) entry.counts[i] += counts[i];
        entry.attempts++;
        if (won) {
            entry.won = true;
            entry.score = finalPoints(counts, litAtDawn, entry.attempts - 1);
        }
    }

    /** Una copia con lo que lleva una Vigil sin terminar, para enseñarla en directo. */
    ScoreSheet with(VigilMode mode, int[] counts) {
        ScoreSheet live = new ScoreSheet(entries);
        Entry old = entry(mode);
        if (old.won) return live;
        Entry now = new Entry(Arrays.stream(old.counts).boxed().toList(), old.attempts + 1, false, Math.max(0, points(counts, old.attempts)));
        for (int i = 0; i < counts.length; i++) now.counts[i] += counts[i];
        live.entries.set(mode.ordinal(), now);
        return live;
    }

    static int finalPoints(int[] counts, int litAtDawn, int defeats) {
        return Math.max(0, points(counts, defeats) + Balance.SCORE_WIN + Balance.SCORE_LIT * litAtDawn);
    }

    /** Los de un intento en marcha, sin lo que da ganarlo; pueden bajar de cero. Solo el intento ganado se queda en la hoja. */
    static int points(int[] counts, int defeats) {
        int kills = counts[Stat.WICKSNUFFER.ordinal()] + counts[Stat.CINDERTHIEF.ordinal()] + counts[Stat.RIMEHAULER.ordinal()];
        return Balance.SCORE_KILL * kills + Balance.SCORE_RIME * counts[Stat.RIME.ordinal()]
            + Balance.SCORE_RECOVERED * counts[Stat.RECOVERED.ordinal()]
            - Balance.SCORE_STOLEN * counts[Stat.STOLEN.ordinal()] - Balance.SCORE_OUT * counts[Stat.OUT.ordinal()]
            - Balance.SCORE_FROZEN * counts[Stat.FROZEN.ordinal()] - Balance.SCORE_DEFEAT * defeats;
    }

    // ---- Red ----

    public void write(FriendlyByteBuf buf) {
        for (Entry entry : entries) {
            for (int count : entry.counts) buf.writeVarInt(count);
            buf.writeVarInt(entry.attempts);
            buf.writeBoolean(entry.won);
            buf.writeVarInt(entry.score);
        }
    }

    public static ScoreSheet read(FriendlyByteBuf buf) {
        List<Entry> entries = new ArrayList<>();
        for (int i = 0; i < VigilMode.values().length; i++) {
            List<Integer> counts = new ArrayList<>();
            for (int j = 0; j < Stat.COUNT; j++) counts.add(buf.readVarInt());
            entries.add(new Entry(counts, buf.readVarInt(), buf.readBoolean(), buf.readVarInt()));
        }
        return new ScoreSheet(entries);
    }
}
