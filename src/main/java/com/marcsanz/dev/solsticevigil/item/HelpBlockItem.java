package com.marcsanz.dev.solsticevigil.item;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;

/** Objeto de bloque con una línea de ayuda. */
public class HelpBlockItem extends BlockItem {
    private final String helpKey;

    public HelpBlockItem(Block block, Properties properties, String helpKey) {
        super(block, properties);
        this.helpKey = helpKey;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
        lines.accept(Component.translatable(helpKey).withStyle(ChatFormatting.GRAY));
    }
}
