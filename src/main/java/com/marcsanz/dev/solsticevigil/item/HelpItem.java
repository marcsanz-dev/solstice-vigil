package com.marcsanz.dev.solsticevigil.item;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/** Objeto con una línea de ayuda. */
public class HelpItem extends Item {
    private final String helpKey;

    public HelpItem(Properties properties, String helpKey) {
        super(properties);
        this.helpKey = helpKey;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
        lines.accept(Component.translatable(helpKey).withStyle(ChatFormatting.GRAY));
    }
}
