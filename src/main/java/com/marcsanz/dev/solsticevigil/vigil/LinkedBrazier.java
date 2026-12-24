package com.marcsanz.dev.solsticevigil.vigil;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Un brasero vinculado, con su calor exacto. */
public final class LinkedBrazier {
    public static final Codec<LinkedBrazier> CODEC = RecordCodecBuilder.create(i -> i.group(
        BlockPos.CODEC.fieldOf("pos").forGetter(LinkedBrazier::pos),
        Codec.DOUBLE.fieldOf("heat").forGetter(LinkedBrazier::heat),
        Codec.INT.optionalFieldOf("seal", 0).forGetter(b -> b.seal)
    ).apply(i, LinkedBrazier::new));

    private final BlockPos pos;
    private double heat;
    /** Hielo que lo cubre; 0 si está libre. */
    private int seal;

    public LinkedBrazier(BlockPos pos, double heat) {
        this(pos, heat, 0);
    }

    private LinkedBrazier(BlockPos pos, double heat, int seal) {
        this.seal = seal;
        this.pos = pos.immutable();
        setHeat(seal > 0 ? 0 : heat);
    }

    public BlockPos pos() {
        return pos;
    }

    public Vec3 center() {
        return Vec3.atCenterOf(pos);
    }

    public double heat() {
        return heat;
    }

    public boolean isLit() {
        return heat > 0;
    }

    public boolean isSealed() {
        return seal > 0;
    }

    /** Encendido y sin hielo: se le puede soplar o sellar. */
    public boolean isExposed() {
        return isLit() && !isSealed();
    }

    public int seal() {
        return seal;
    }

    void setSeal(int value) {
        seal = Math.max(0, value);
    }

    void setHeat(double value) {
        heat = Math.clamp(value, 0, com.marcsanz.dev.solsticevigil.Balance.MAX_HEAT);
        if (heat < 1.0E-6) {
            heat = 0;
        }
    }
}
