package com.marcsanz.dev.solsticevigil.block;

import com.marcsanz.dev.solsticevigil.Balance;
import com.marcsanz.dev.solsticevigil.registry.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Guarda el combustible. Todo lo demás de una Vigil vive en {@code vigil.Vigil}. */
public class SolsticeHearthBlockEntity extends BlockEntity {
    private double fuel;
    private long coalAt;

    public SolsticeHearthBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.HEARTH_ENTITY.get(), pos, state);
    }

    public static int fuelValue(ItemStack stack) {
        if (stack.is(ModContent.FUEL_LARGE)) return Balance.FUEL_COAL_BLOCK;
        if (stack.is(ModContent.FUEL_MEDIUM)) return Balance.FUEL_COAL;
        return 0;
    }

    public double fuel() {
        return fuel;
    }

    /** Redondea hacia arriba para no mostrar 0 mientras queda algo. */
    public int displayFuel() {
        return Mth.ceil(fuel);
    }

    /** Hora del mundo a partir de la que admite otro carbón a mano. */
    public long coalAt() {
        return coalAt;
    }

    public int coalWait() {
        return level == null ? 0 : (int) Math.clamp(coalAt - level.getGameTime(), 0, Integer.MAX_VALUE);
    }

    /** Lo que acaba de echarse tarda en prender: cuanto más combustible, más espera. */
    public int startCoalWait(int value) {
        int ticks = Balance.COAL_WAIT_TICKS * value / Balance.FUEL_COAL;
        coalAt = level == null ? 0 : level.getGameTime() + ticks;
        return ticks;
    }

    public boolean canAccept(ItemStack stack) {
        return fuel < Balance.MAX_FUEL && fuelValue(stack) > 0;
    }

    /** Suma una unidad del objeto y recorta al máximo. Quien llama debe consumirla si devuelve verdadero. */
    public boolean addFuel(ItemStack stack) {
        if (!canAccept(stack)) {
            return false;
        }
        setFuel(fuel + fuelValue(stack));
        return true;
    }

    public void setFuel(double value) {
        int before = comparatorSignal();
        fuel = Math.clamp(value, 0, Balance.MAX_FUEL);
        if (fuel < 1.0E-6) {
            fuel = 0;
        }
        if (level == null) {
            return;
        }
        level.blockEntityChanged(worldPosition);
        if (comparatorSignal() != before) {
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
    }

    public int comparatorSignal() {
        return Mth.ceil(fuel / Balance.MAX_FUEL * 15);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        fuel = Math.clamp(input.getDoubleOr("fuel", 0), 0, Balance.MAX_FUEL);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putDouble("fuel", fuel);
    }
}
