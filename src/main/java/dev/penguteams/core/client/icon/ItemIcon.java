package dev.penguteams.core.client.icon;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.DataResult;
import dev.penguteams.PenguTeams;
import dev.penguteams.core.client.ui.GuiHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * Renders an item stack. String form: {@code item:<id> [count] [damage] [components]} where the
 * components part is SNBT of the stack's component patch (a full component map is also accepted).
 */
public class ItemIcon extends Icon implements IResourceIcon {
    private final ItemStack stack;

    private ItemIcon(ItemStack stack) {
        this.stack = stack;
    }

    public static Icon getItemIcon(ItemStack stack) {
        if (stack.isEmpty()) {
            return empty();
        }
        if (stack.getItem() instanceof CustomIconItem custom) {
            return custom.getCustomIcon(stack);
        }
        return new ItemIcon(stack);
    }

    public static Icon getItemIcon(Item item) {
        return item == Items.AIR ? empty() : getItemIcon(item.getDefaultInstance());
    }

    /** Parsed lazily, so it's safe to call before registries are frozen. */
    public static Icon getItemIcon(String spec) {
        if (spec.isBlank()) {
            return empty();
        }
        return new LazyIcon(() -> getItemIcon(parseStack(spec))) {
            @Override
            public String toString() {
                return "item:" + spec;
            }
        };
    }

    private static ItemStack parseStack(String spec) {
        String[] s = spec.trim().split(" ", 4);
        ResourceLocation id = ResourceLocation.tryParse(s[0]);
        Item item = id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
        ItemStack stack = item.getDefaultInstance();
        try {
            if (s.length >= 2) {
                stack.setCount(Math.max(1, Integer.parseInt(s[1])));
            }
            if (s.length >= 3 && !s[2].equals("0")) {
                stack.setDamageValue(Integer.parseInt(s[2]));
            }
        } catch (NumberFormatException ex) {
            PenguTeams.LOGGER.warn("Bad number in item icon '{}'", spec);
        }
        if (s.length >= 4 && !s[3].equals("null") && !stack.isEmpty()) {
            applyComponents(stack, s[3], spec);
        }
        if (stack.isEmpty()) {
            ItemStack missing = new ItemStack(Items.BARRIER);
            missing.set(DataComponents.CUSTOM_NAME, Component.literal(spec));
            return missing;
        }
        return stack;
    }

    private static void applyComponents(ItemStack stack, String snbt, String spec) {
        try {
            Tag tag = TagParser.parseTag(snbt);
            var level = Minecraft.getInstance().level;
            var ops = level == null ? NbtOps.INSTANCE : RegistryOps.create(NbtOps.INSTANCE, level.registryAccess());
            DataResult<DataComponentPatch> patch = DataComponentPatch.CODEC.parse(ops, tag);
            if (patch.result().isPresent()) {
                stack.applyComponents(patch.result().get());
                return;
            }
            DataComponentMap.CODEC.parse(ops, tag).result().ifPresentOrElse(stack::applyComponents,
                    () -> PenguTeams.LOGGER.warn("Unreadable components in item icon '{}'", spec));
        } catch (Exception ex) {
            PenguTeams.LOGGER.warn("Unreadable components in item icon '{}': {}", spec, ex.getMessage());
        }
    }

    /** Renders the stack in the world (for in-world icon renderers). */
    public static void drawItem3D(GuiGraphics graphics, ItemStack stack) {
        Minecraft mc = Minecraft.getInstance();
        mc.getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED, 0xF000F0, OverlayTexture.NO_OVERLAY,
                graphics.pose(), graphics.bufferSource(), mc.level, 0);
        graphics.flush();
    }

    private void render(GuiGraphics graphics, int x, int y, int w, int h, boolean overlay) {
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x + w / 2D, y + h / 2D, 0D);
        if (w != 16 || h != 16) {
            float s = Math.min(w, h) / 16F;
            pose.scale(s, s, s);
        }
        GuiHelper.drawItem(graphics, stack, 0, overlay, null);
        pose.popPose();
    }

    @Override
    public void draw(GuiGraphics graphics, int x, int y, int w, int h) {
        render(graphics, x, y, w, h, true);
    }

    @Override
    public void drawStatic(GuiGraphics graphics, int x, int y, int w, int h) {
        render(graphics, x, y, w, h, false);
    }

    @Override
    public void draw3D(GuiGraphics graphics) {
        drawItem3D(graphics, stack);
    }

    @Override
    @Nullable
    public Object getIngredient() {
        return stack;
    }

    @Override
    public ResourceLocation getResourceLocation() {
        return BuiltInRegistries.ITEM.getKey(stack.getItem());
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder("item:").append(BuiltInRegistries.ITEM.getKey(stack.getItem()));
        DataComponentPatch patch = stack.getComponentsPatch();
        String comps = null;
        if (!patch.isEmpty()) {
            var level = Minecraft.getInstance().level;
            var ops = level == null ? NbtOps.INSTANCE : RegistryOps.create(NbtOps.INSTANCE, level.registryAccess());
            comps = DataComponentPatch.CODEC.encodeStart(ops, patch).result().map(Tag::toString).orElse(null);
        }
        int count = stack.getCount();
        int damage = stack.getDamageValue();
        if (count > 1 || damage > 0 || comps != null) {
            sb.append(' ').append(count);
        }
        if (damage > 0 || comps != null) {
            sb.append(' ').append(damage);
        }
        if (comps != null) {
            sb.append(' ').append(comps);
        }
        return sb.toString();
    }

    @Override
    public int hashCode() {
        return ItemStack.hashItemAndComponents(stack) * 31 + stack.getCount();
    }

    @Override
    public boolean equals(Object o) {
        return o == this || (o instanceof ItemIcon i && ItemStack.matches(stack, i.stack));
    }
}
