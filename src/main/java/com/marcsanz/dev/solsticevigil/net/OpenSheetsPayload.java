package com.marcsanz.dev.solsticevigil.net;

import com.marcsanz.dev.solsticevigil.SolsticeVigil;
import com.marcsanz.dev.solsticevigil.vigil.ScoreSheet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Abre las hojas de estadísticas; la última es la partida en curso. {@code first} es el número de la primera que se envía; con {@code refresh} solo pone al día la que ya esté abierta. */
public record OpenSheetsPayload(List<ScoreSheet> sheets, int first, boolean refresh) implements CustomPacketPayload {
    public static final Type<OpenSheetsPayload> TYPE = new Type<>(SolsticeVigil.id("open_sheets"));
    public static final StreamCodec<FriendlyByteBuf, OpenSheetsPayload> STREAM_CODEC = CustomPacketPayload.codec(
        (payload, buf) -> {
            buf.writeVarInt(payload.sheets.size());
            payload.sheets.forEach(sheet -> sheet.write(buf));
            buf.writeVarInt(payload.first);
            buf.writeBoolean(payload.refresh);
        },
        buf -> {
            List<ScoreSheet> sheets = new ArrayList<>();
            for (int left = buf.readVarInt(); left > 0; left--) sheets.add(ScoreSheet.read(buf));
            return new OpenSheetsPayload(sheets, buf.readVarInt(), buf.readBoolean());
        });

    @Override
    public Type<OpenSheetsPayload> type() {
        return TYPE;
    }
}
