package dev.penguteams.claims.client.gui;

import dev.penguteams.claims.client.ClaimsClientConfig;
import dev.penguteams.claims.client.mapicon.EntityIconUtils;
import dev.penguteams.core.client.icon.EntityIconLoader;
import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.icon.Icons;
import dev.penguteams.core.client.ui.Panel;
import dev.penguteams.core.client.ui.TextField;
import dev.penguteams.core.client.ui.Theme;
import dev.penguteams.core.client.ui.ToggleableButton;
import dev.penguteams.core.client.ui.misc.AbstractGroupedButtonListScreen;
import dev.penguteams.core.util.TooltipList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Per-entity-type on/off switches for map icons, grouped by mob category. */
public class EntityIconSettingsScreen extends AbstractGroupedButtonListScreen<MobCategory, EntityType<?>> {
    public EntityIconSettingsScreen() {
        super(Component.translatable("penguteams.claims.gui.entity_icon_settings"));
    }

    @Override
    protected List<GroupData<MobCategory, EntityType<?>>> getGroups() {
        List<GroupData<MobCategory, EntityType<?>>> out = new ArrayList<>();
        for (MobCategory category : MobCategory.values()) {
            List<EntityType<?>> types = BuiltInRegistries.ENTITY_TYPE.stream()
                    .filter(t -> t.getCategory() == category && EntityIconUtils.canTypeRender(t))
                    .sorted(Comparator.comparing(t -> BuiltInRegistries.ENTITY_TYPE.getKey(t).toString()))
                    .toList();
            if (!types.isEmpty()) {
                out.add(new GroupData<>(category, false, Component.translatable("mob_category." + category.getName()), types));
            }
        }
        return out;
    }

    @Override
    protected AbstractGroupedButtonListScreen<MobCategory, EntityType<?>>.RowPanel createRowPanel(Panel panel, EntityType<?> value) {
        return new TypeRow(panel, value);
    }

    private class TypeRow extends AbstractGroupedButtonListScreen<MobCategory, EntityType<?>>.RowPanel {
        private final ResourceKey<EntityType<?>> key;
        private final Icon face;
        private final EntityIconLoader.WidthHeight faceSize;
        private ToggleableButton toggle;
        private TextField label;

        TypeRow(Panel panel, EntityType<?> type) {
            super(panel, type);
            key = BuiltInRegistries.ENTITY_TYPE.getResourceKey(type).orElseThrow();
            face = EntityIconLoader.getIcon(type);
            faceSize = EntityIconLoader.getSettings(type).map(EntityIconLoader.EntityIconSettings::widthHeight).orElse(EntityIconLoader.WidthHeight.DEFAULT);
        }

        @Override
        public void addWidgets() {
            toggle = new ToggleableButton(this, EntityIconUtils.isIconEnabled(key, value), Icons.ACCEPT, Icons.ACCEPT_GRAY, (b, on) -> {
                ClaimsClientConfig.ENTITY_ICON.get().put(key, on);
                ClaimsClientConfig.save();
                LargeMapScreen.refreshIconsIfOpen();
            });
            add(toggle);
            label = new TextField(this) {
                @Override
                public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
                    graphics.pose().pushPose();
                    graphics.pose().translate(x - 16, y - 2, 0);
                    graphics.pose().scale(0.75F, 0.75F, 1F);
                    face.draw(graphics, 0, 0, faceSize.width(), faceSize.height());
                    graphics.pose().popPose();
                    super.draw(graphics, theme, x, y, w, h);
                }

                @Override
                public void addMouseOverText(TooltipList list) {
                    list.add(Component.literal(key.location().toString()));
                }
            }.setTrim().addFlags(Theme.SHADOW);
            label.setText(Component.translatable(value.getDescriptionId()));
            add(label);
        }

        @Override
        public void alignWidgets() {
            if (toggle == null || width <= 0) {
                return;
            }
            int right = width - 8;
            toggle.setForceButtonSize(false);
            toggle.setPosAndSize(right - 8, 1, 16, 16);
            label.setPos(17, (height - getTheme().getFontHeight()) / 2 + 1);
            label.setHeight(getTheme().getFontHeight() + 2);
        }

        @Override
        public void setWidth(int w) {
            super.setWidth(w);
            alignWidgets();
        }
    }
}
