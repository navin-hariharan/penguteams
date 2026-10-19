package dev.penguteams.core.client.integration;

import dev.penguteams.PenguTeams;
import dev.penguteams.core.client.CoreClient;
import dev.penguteams.core.client.sidebar.SidebarGroupGuiButton;
import dev.penguteams.core.client.ui.IScreenWrapper;
import dev.penguteams.core.client.util.PositionedIngredient;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.handlers.IGlobalGuiHandler;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.runtime.IClickableIngredient;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * JEI plugin (only instantiated by JEI): keeps JEI's overlay clear of the sidebar, lets JEI look up
 * recipes for items/fluids under the mouse in the mod's screens. Skipped when REI is present, which provides the same features itself.
 */
@JeiPlugin
public class JEIIntegration implements IModPlugin, IGlobalGuiHandler {
    private static IJeiRuntime runtime;

    private static boolean reiPresent() {
        return ModList.get().isLoaded("roughlyenoughitems");
    }

    @Override
    public ResourceLocation getPluginUid() {
        return PenguTeams.id("core/jei");
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        if (!reiPresent()) {
            registration.addGlobalGuiHandler(this);
        }
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime r) {
        runtime = r;
    }

    @Override
    public void onRuntimeUnavailable() {
        runtime = null;
    }

    @Override
    public Collection<Rect2i> getGuiExtraAreas() {
        return CoreClient.areButtonsVisible(Minecraft.getInstance().screen) ? List.of(SidebarGroupGuiButton.lastDrawnArea) : List.of();
    }

    @Override
    public Optional<IClickableIngredient<?>> getClickableIngredientUnderMouse(double mouseX, double mouseY) {
        if (runtime == null || !(Minecraft.getInstance().screen instanceof IScreenWrapper wrapper)) {
            return Optional.empty();
        }
        Optional<PositionedIngredient> under = wrapper.getGui().getIngredientUnderMouse();
        if (under.isEmpty()) {
            return Optional.empty();
        }
        PositionedIngredient p = under.get();
        if (p.ingredient() instanceof ItemStack stack) {
            return clickable(VanillaTypes.ITEM_STACK, stack, p.area());
        }
        if (p.ingredient() instanceof FluidStack fluid) {
            return clickable(NeoForgeTypes.FLUID_STACK, fluid, p.area());
        }
        return Optional.empty();
    }

    private static <T> Optional<IClickableIngredient<?>> clickable(IIngredientType<T> type, T value, Rect2i area) {
        return runtime.getIngredientManager().createTypedIngredient(type, value)
                .map(typed -> new Clickable<>(typed, area));
    }

    private record Clickable<T>(ITypedIngredient<T> typed, Rect2i area) implements IClickableIngredient<T> {
        @Override
        public ITypedIngredient<T> getTypedIngredient() {
            return typed;
        }

        @Override
        public Rect2i getArea() {
            return area;
        }
    }
}
