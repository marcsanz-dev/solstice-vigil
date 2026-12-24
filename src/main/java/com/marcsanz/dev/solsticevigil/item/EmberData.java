package com.marcsanz.dev.solsticevigil.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Identidad de una Brasa. El identificador propio hace inútil cualquier copia: la Vigil solo acepta cada uno una vez. */
public record EmberData(UUID vigil, UUID id, long expiresAt, int duration) {
    public static final Codec<EmberData> CODEC = RecordCodecBuilder.create(i -> i.group(
        UUIDUtil.CODEC.fieldOf("vigil").forGetter(EmberData::vigil),
        UUIDUtil.CODEC.fieldOf("id").forGetter(EmberData::id),
        Codec.LONG.fieldOf("expires_at").forGetter(EmberData::expiresAt),
        Codec.INT.fieldOf("duration").forGetter(EmberData::duration)
    ).apply(i, EmberData::new));

    public static final StreamCodec<ByteBuf, EmberData> STREAM_CODEC = StreamCodec.composite(
        UUIDUtil.STREAM_CODEC, EmberData::vigil,
        UUIDUtil.STREAM_CODEC, EmberData::id,
        ByteBufCodecs.VAR_LONG, EmberData::expiresAt,
        ByteBufCodecs.VAR_INT, EmberData::duration,
        EmberData::new);

    public long remaining(long gameTime) {
        return expiresAt - gameTime;
    }
}
