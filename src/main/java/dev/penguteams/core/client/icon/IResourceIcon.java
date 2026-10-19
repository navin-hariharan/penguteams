package dev.penguteams.core.client.icon;

import net.minecraft.resources.ResourceLocation;

/** An icon backed by a single resource (texture, sprite or item id). */
public interface IResourceIcon {
    ResourceLocation getResourceLocation();
}
