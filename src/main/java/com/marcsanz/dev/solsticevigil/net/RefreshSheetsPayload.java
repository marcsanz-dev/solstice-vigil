package com.marcsanz.dev.solsticevigil.net;

import com.marcsanz.dev.solsticevigil.SolsticeVigil;
import com.marcsanz.dev.solsticevigil.item.TrophyItem;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Con la hoja abierta, el jugador pide las cifras al día. */
public record RefreshSheetsPayload() implements CustomPacketPayload {
    public static final Type<RefreshSheetsPayload> TYPE = new Type<>(SolsticeVigil.id("refresh_sheets"));
    public static final StreamCodec<FriendlyByteBuf, RefreshSheetsPayload> STREAM_CODEC = StreamCodec.unit(new RefreshSheetsPayload());

    static void handle(RefreshSheetsPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            TrophyItem.sendSheets(player, true);
        }
    }

    @Override
    public Type<RefreshSheetsPayload> type() {
        return TYPE;
    }
}
