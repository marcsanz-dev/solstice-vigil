package com.marcsanz.dev.solsticevigil.net;

import com.marcsanz.dev.solsticevigil.SolsticeVigil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/** Puntos de la hoja en curso, para verlos en el campamento también entre ronda y ronda. */
public record ScorePayload(int total) implements CustomPacketPayload {
    public static final Type<ScorePayload> TYPE = new Type<>(SolsticeVigil.id("score"));
    public static final StreamCodec<FriendlyByteBuf, ScorePayload> STREAM_CODEC = CustomPacketPayload.codec(
        (payload, buf) -> buf.writeVarInt(payload.total), buf -> new ScorePayload(buf.readVarInt()));

    public static void send(ServerPlayer player, int total) {
        if (player.connection.hasChannel(TYPE)) PacketDistributor.sendToPlayer(player, new ScorePayload(total));
    }

    @Override
    public Type<ScorePayload> type() {
        return TYPE;
    }
}
