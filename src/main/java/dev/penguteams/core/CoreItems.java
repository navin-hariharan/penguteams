package dev.penguteams.core;

import dev.penguteams.PenguTeams;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The core module's only item (used as the shared creative tab icon) and the mod's creative tab.
 */
public final class CoreItems {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(PenguTeams.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, PenguTeams.MOD_ID);

    public static final DeferredItem<Item> ICON_ITEM = ITEMS.registerSimpleItem("icon_item");

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> CREATIVE_TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.penguteams"))
            .icon(() -> new ItemStack(ICON_ITEM.get()))
            .build());

    private CoreItems() {
    }

    static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        TABS.register(modBus);
    }
}
