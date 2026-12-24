package com.marcsanz.dev.solsticevigil.net;

import com.marcsanz.dev.solsticevigil.SolsticeVigil;
import com.marcsanz.dev.solsticevigil.vigil.VigilPhase;
import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Lo que el cliente sabe de una Vigil. {@code lossKind} es -1 si no corre ninguna cuenta de derrota; {@code seals}, un bit por brasero sellado; {@code coalAt}, cuándo admite el Hogar otro carbón. */
public record VigilSyncPayload(UUID vigil, boolean active, BlockPos hearth, VigilPhase phase, int ticksLeft, int fuel,
                               int lossKind, int lossSeconds, List<Integer> heats, List<BlockPos> braziers, int seals,
                               int phaseTicks, boolean boss, long coalAt, Score score) implements CustomPacketPayload {
    /** Puntos de la ronda y de la hoja. Sin {@code counts} se repite un nivel ya superado, que no suma. */
    public record Score(int round, int total, boolean counts) {
        static final Score NONE = new Score(0, 0, true);
    }

    public static final Type<VigilSyncPayload> TYPE = new Type<>(SolsticeVigil.id("vigil_sync"));
    public static final StreamCodec<FriendlyByteBuf, VigilSyncPayload> STREAM_CODEC =
        CustomPacketPayload.codec(VigilSyncPayload::write, VigilSyncPayload::read);

    private static final StreamCodec<ByteBuf, List<Integer>> HEATS = ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(16));
    private static final StreamCodec<ByteBuf, List<BlockPos>> POSITIONS = BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(16));

    public static VigilSyncPayload clear(UUID vigil, BlockPos hearth) {
        return new VigilSyncPayload(vigil, false, hearth, VigilPhase.KINDLING, 0, 0, -1, 0, List.of(), List.of(), 0, 1, false, 0, Score.NONE);
    }

    /** Compara todo menos el reloj, que el cliente ya lleva. */
    public boolean sameView(VigilSyncPayload other) {
        return phase == other.phase && fuel == other.fuel && lossKind == other.lossKind && lossSeconds == other.lossSeconds && heats.equals(other.heats)
            && seals == other.seals && boss == other.boss && coalAt == other.coalAt && score.equals(other.score) && phaseTicks == other.phaseTicks && braziers.equals(other.braziers);
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeUUID(vigil);
        buf.writeBoolean(active);
        buf.writeBlockPos(hearth);
        buf.writeEnum(phase);
        buf.writeVarInt(ticksLeft);
        buf.writeVarInt(fuel);
        buf.writeByte(lossKind);
        buf.writeVarInt(lossSeconds);
        HEATS.encode(buf, heats);
        POSITIONS.encode(buf, braziers);
        buf.writeVarInt(seals);
        buf.writeVarInt(phaseTicks);
        buf.writeBoolean(boss);
        buf.writeVarLong(coalAt);
        buf.writeInt(score.round);
        buf.writeVarInt(score.total);
        buf.writeBoolean(score.counts);
    }

    private static VigilSyncPayload read(FriendlyByteBuf buf) {
        return new VigilSyncPayload(buf.readUUID(), buf.readBoolean(), buf.readBlockPos(), buf.readEnum(VigilPhase.class),
            buf.readVarInt(), buf.readVarInt(), buf.readByte(), buf.readVarInt(), HEATS.decode(buf),
            POSITIONS.decode(buf), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readVarLong(),
            new Score(buf.readInt(), buf.readVarInt(), buf.readBoolean()));
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("7").playToClient(TYPE, STREAM_CODEC)
            .playToClient(OpenVigilPayload.TYPE, OpenVigilPayload.STREAM_CODEC)
            .playToServer(StartVigilPayload.TYPE, StartVigilPayload.STREAM_CODEC, StartVigilPayload::handle)
            .playToClient(OpenSheetsPayload.TYPE, OpenSheetsPayload.STREAM_CODEC)
            .playToServer(RefreshSheetsPayload.TYPE, RefreshSheetsPayload.STREAM_CODEC, RefreshSheetsPayload::handle)
            .playToClient(ScorePayload.TYPE, ScorePayload.STREAM_CODEC)
            .playToServer(NewSheetPayload.TYPE, NewSheetPayload.STREAM_CODEC, NewSheetPayload::handle)
            .playToServer(HitSealPayload.TYPE, HitSealPayload.STREAM_CODEC, HitSealPayload::handle);
    }

    @Override
    public Type<VigilSyncPayload> type() {
        return TYPE;
    }
}
