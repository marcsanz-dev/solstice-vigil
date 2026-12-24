package com.marcsanz.dev.solsticevigil.net;

import com.marcsanz.dev.solsticevigil.SolsticeVigil;
import com.marcsanz.dev.solsticevigil.vigil.VigilMode;
import com.marcsanz.dev.solsticevigil.vigil.VigilStarter;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** El jugador ha pulsado «Empezar». */
public record StartVigilPayload(BlockPos hearth, VigilMode mode) implements CustomPacketPayload {
    public static final Type<StartVigilPayload> TYPE = new Type<>(SolsticeVigil.id("start_vigil"));
    public static final StreamCodec<FriendlyByteBuf, StartVigilPayload> STREAM_CODEC = CustomPacketPayload.codec(
        (payload, buf) -> {
            buf.writeBlockPos(payload.hearth);
            buf.writeEnum(payload.mode);
        },
        buf -> new StartVigilPayload(buf.readBlockPos(), buf.readEnum(VigilMode.class)));

    static void handle(StartVigilPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            VigilStarter.tryStart(player.level(), payload.hearth, player, payload.mode);
        }
    }

    @Override
    public Type<StartVigilPayload> type() {
        return TYPE;
    }
}
