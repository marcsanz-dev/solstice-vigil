package com.marcsanz.dev.solsticevigil.net;

import com.marcsanz.dev.solsticevigil.SolsticeVigil;
import com.marcsanz.dev.solsticevigil.vigil.LinkedBrazier;
import com.marcsanz.dev.solsticevigil.vigil.Vigil;
import com.marcsanz.dev.solsticevigil.vigil.VigilManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Golpe al hielo de un brasero. Hace falta un mensaje propio porque en modo aventura Minecraft no avisa de los golpes a bloques. */
public record HitSealPayload(BlockPos brazier) implements CustomPacketPayload {
    public static final Type<HitSealPayload> TYPE = new Type<>(SolsticeVigil.id("hit_seal"));
    public static final StreamCodec<FriendlyByteBuf, HitSealPayload> STREAM_CODEC = CustomPacketPayload.codec(
        (payload, buf) -> buf.writeBlockPos(payload.brazier), buf -> new HitSealPayload(buf.readBlockPos()));

    static void handle(HitSealPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator()
            || !payload.brazier.closerToCenterThan(player.position(), 6)) {
            return;
        }
        Vigil vigil = VigilManager.get(player.level()).withBrazier(payload.brazier);
        LinkedBrazier brazier = vigil == null ? null : vigil.brazierAt(payload.brazier);
        if (brazier != null) {
            vigil.chip(player.level(), brazier, player, player.getMainHandItem());
        }
    }

    @Override
    public Type<HitSealPayload> type() {
        return TYPE;
    }
}
