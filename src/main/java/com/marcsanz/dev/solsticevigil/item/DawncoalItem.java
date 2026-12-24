package com.marcsanz.dev.solsticevigil.item;

import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

/** Ascua del Alba: tirada en el suelo nunca caduca. */
public class DawncoalItem extends HelpItem {
    public DawncoalItem(Properties properties) {
        super(properties, "tooltip.solsticevigil.dawncoal");
    }

    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        if (entity.getAge() >= 0) {
            entity.setUnlimitedLifetime();
        }
        return false;
    }
}
