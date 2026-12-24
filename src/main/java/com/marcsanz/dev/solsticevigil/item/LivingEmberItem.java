package com.marcsanz.dev.solsticevigil.item;

import com.marcsanz.dev.solsticevigil.Balance;
import com.marcsanz.dev.solsticevigil.registry.ModContent;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import org.jspecify.annotations.Nullable;

/** Las reglas de la Brasa están en {@code vigil.Embers}; aquí solo está su aspecto. */
public class LivingEmberItem extends Item {
    /** Lo sustituye el cliente por la hora de su mundo. */
    public static LongSupplier clientTime = () -> 0L;

    public LivingEmberItem(Properties properties) {
        super(properties);
    }

    public static @Nullable EmberData data(ItemStack stack) {
        return stack.get(ModContent.EMBER_DATA.get());
    }

    private static long remaining(ItemStack stack) {
        EmberData data = data(stack);
        return data == null ? 0 : Math.clamp(data.remaining(clientTime.getAsLong()), 0, data.duration());
    }

    private static boolean blinkOn(ItemStack stack) {
        long left = remaining(stack);
        return data(stack) != null && left < Balance.EMBER_WARNING_TICKS && left / 5 % 2 == 0;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return data(stack) != null;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        EmberData data = data(stack);
        return data == null ? 0 : Math.round(MAX_BAR_WIDTH * remaining(stack) / (float) data.duration());
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return blinkOn(stack) ? 0xFFFFFF : 0xFF7A1A;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return blinkOn(stack);
    }

    @Override
    public boolean canFitInsideContainerItems() {
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
        lines.accept(Component.translatable("tooltip.solsticevigil.living_ember").withStyle(ChatFormatting.GRAY));
    }
}
