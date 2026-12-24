package com.marcsanz.dev.solsticevigil.net;

import com.marcsanz.dev.solsticevigil.SolsticeVigil;
import com.marcsanz.dev.solsticevigil.item.TrophyItem;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** El jugador quiere empezar otra partida con una hoja en blanco. */
public record NewSheetPayload() implements CustomPacketPayload {
    public static final Type<NewSheetPayload> TYPE = new Type<>(SolsticeVigil.id("new_sheet"));
    public static final StreamCodec<FriendlyByteBuf, NewSheetPayload> STREAM_CODEC = StreamCodec.unit(new NewSheetPayload());

    static void handle(NewSheetPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            TrophyItem.startNewSheet(player);
        }
    }

    @Override
    public Type<NewSheetPayload> type() {
        return TYPE;
    }
}
