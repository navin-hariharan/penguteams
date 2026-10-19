package dev.penguteams.core.client.icon;

import net.minecraft.world.item.ItemStack;

/** Implemented by items that want {@link ItemIcon#getItemIcon(ItemStack)} to show something else. */
public interface CustomIconItem {
    Icon getCustomIcon(ItemStack stack);
}
