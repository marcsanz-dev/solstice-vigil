package com.marcsanz.dev.solsticevigil.net;

import com.marcsanz.dev.solsticevigil.SolsticeVigil;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Abre la guía con el botón de empezar. {@code failure} es el requisito que falta, o vacío si se puede empezar; {@code completed}, un bit por cada nivel superado. */
public record OpenVigilPayload(BlockPos hearth, int fuel, int braziers, String failure, int completed) implements CustomPacketPayload {
    public static final Type<OpenVigilPayload> TYPE = new Type<>(SolsticeVigil.id("open_vigil"));
    public static final StreamCodec<FriendlyByteBuf, OpenVigilPayload> STREAM_CODEC = CustomPacketPayload.codec(
        (payload, buf) -> {
            buf.writeBlockPos(payload.hearth);
            buf.writeVarInt(payload.fuel);
            buf.writeVarInt(payload.braziers);
            buf.writeUtf(payload.failure);
            buf.writeVarInt(payload.completed);
        },
        buf -> new OpenVigilPayload(buf.readBlockPos(), buf.readVarInt(), buf.readVarInt(), buf.readUtf(), buf.readVarInt()));

    @Override
    public Type<OpenVigilPayload> type() {
        return TYPE;
    }
}
