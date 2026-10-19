package dev.penguteams.claims.client.minimap.components;

import dev.penguteams.claims.api.ClaimsAPI;
import dev.penguteams.claims.api.client.minimap.MinimapContext;
import dev.penguteams.claims.api.client.minimap.MinimapInfoComponent;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;

import java.util.Optional;

/** Name of the biome the player stands in. */
public class BiomeComponent implements MinimapInfoComponent {
    public static final ResourceLocation ID = ClaimsAPI.rl("biome");

    @Override
    public ResourceLocation id() {
        return ID;
    }

    private static Optional<ResourceKey<Biome>> currentBiome(MinimapContext context) {
        if (context.minecraft().level == null) {
            return Optional.empty();
        }
        Holder<Biome> biome = context.minecraft().level.getBiome(context.player().blockPosition());
        return biome.unwrapKey();
    }

    @Override
    public boolean shouldRender(MinimapContext context) {
        return currentBiome(context).isPresent();
    }

    @Override
    public void render(MinimapContext context, GuiGraphics graphics, Font font) {
        currentBiome(context).ifPresent(key -> drawCenteredText(font, graphics,
                Component.translatable("biome." + key.location().getNamespace() + "." + key.location().getPath()), 0));
    }
}
