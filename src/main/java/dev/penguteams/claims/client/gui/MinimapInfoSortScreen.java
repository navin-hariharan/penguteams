package dev.penguteams.claims.client.gui;

import dev.penguteams.claims.api.ClaimsAPI;
import dev.penguteams.claims.api.client.minimap.MinimapInfoComponent;
import dev.penguteams.claims.api.client.minimap.TranslatedOption;
import dev.penguteams.claims.client.ClaimsClientConfig;
import dev.penguteams.claims.client.ClaimsClientImpl;
import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.icon.Icons;
import dev.penguteams.core.client.ui.ContextMenuItem;
import dev.penguteams.core.client.ui.Panel;
import dev.penguteams.core.client.ui.SimpleButton;
import dev.penguteams.core.client.ui.TextField;
import dev.penguteams.core.client.ui.Theme;
import dev.penguteams.core.client.ui.ToggleableButton;
import dev.penguteams.core.client.ui.misc.AbstractThreePanelScreen;
import dev.penguteams.core.client.util.ClientTextComponentUtils;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.util.TooltipList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Reorders, shows/hides and configures the info lines under the minimap. Changes apply immediately. */
public class MinimapInfoSortScreen extends AbstractThreePanelScreen<MinimapInfoSortScreen.EntryList> {
    private static final int ROW_H = 24;

    public MinimapInfoSortScreen() {
        setWidth(200);
        setHeight(200);
        showBottomPanel(false);
        showCloseButton(true);
        setRenderBlur(false);
    }

    @Override
    public boolean onInit() {
        int rows = ClaimsAPI.clientApi().getMinimapComponents().size();
        setWidth(200);
        setHeight(Math.min(getWindow().getGuiScaledHeight() - 20, getTopPanelHeight() + rows * ROW_H + 2));
        return true;
    }

    @Override
    protected void doCancel() {
    }

    @Override
    protected void doAccept() {
    }

    @Override
    protected int getTopPanelHeight() {
        return 22;
    }

    @Override
    protected EntryList createMainPanel() {
        return new EntryList(this);
    }

    @Override
    protected Panel createTopPanel() {
        return new Header();
    }

    /** Component ids in display order: configured order first, then any component the config does not mention. */
    private static List<ResourceLocation> currentOrder() {
        Map<ResourceLocation, MinimapInfoComponent> known = new HashMap<>();
        ClaimsAPI.clientApi().getMinimapComponents().forEach(c -> known.put(c.id(), c));
        List<ResourceLocation> out = new ArrayList<>();
        for (String s : ClaimsClientConfig.MINIMAP_INFO_ORDER.get()) {
            ResourceLocation id = ResourceLocation.tryParse(s);
            if (id != null && known.containsKey(id) && !out.contains(id)) {
                out.add(id);
            }
        }
        known.keySet().stream().filter(id -> !out.contains(id)).sorted(Comparator.comparing(ResourceLocation::toString)).forEach(out::add);
        return out;
    }

    private static void storeOrder(List<ResourceLocation> order) {
        // keep ids of components that are not installed right now, so their place survives
        List<String> stored = new ArrayList<>(order.stream().map(ResourceLocation::toString).toList());
        for (String s : ClaimsClientConfig.MINIMAP_INFO_ORDER.get()) {
            if (!stored.contains(s)) {
                stored.add(s);
            }
        }
        ClaimsClientConfig.MINIMAP_INFO_ORDER.set(stored);
        ClaimsClientConfig.save();
        ClaimsClientImpl.INSTANCE.setupComponents();
    }

    private static String selectedOption(MinimapInfoComponent c) {
        Map<String, String> settings = ClaimsClientConfig.MINIMAP_SETTINGS.get();
        String v = settings.get(c.id().toString());
        if (v == null || v.isEmpty()) {
            // components treat a missing setting as their first option
            v = c.getConfigComponents().stream().map(TranslatedOption::optionName).findFirst().orElse("");
        }
        return v;
    }

    private static void selectOption(MinimapInfoComponent c, TranslatedOption option) {
        Map<String, String> settings = new HashMap<>(ClaimsClientConfig.MINIMAP_SETTINGS.get());
        settings.put(c.id().toString(), option.optionName());
        ClaimsClientConfig.MINIMAP_SETTINGS.set(settings);
        ClaimsClientConfig.save();
    }

    private class Header extends TopPanel {
        private final TextField title = new TextField(this);

        @Override
        public void addWidgets() {
            super.addWidgets();
            title.setText(Component.translatable("penguteams.claims.gui.sort_minimap_info"));
            title.addFlags(Theme.CENTERED_V | Theme.SHADOW);
            add(title);
        }

        @Override
        public void alignWidgets() {
            super.alignWidgets();
            title.setPosAndSize(4, 0, title.width, height);
        }
    }

    public class EntryList extends Panel {
        private List<ResourceLocation> order = List.of();

        EntryList(Panel parent) {
            super(parent);
        }

        @Override
        public void addWidgets() {
            order = currentOrder();
            Map<ResourceLocation, MinimapInfoComponent> byId = new HashMap<>();
            ClaimsAPI.clientApi().getMinimapComponents().forEach(c -> byId.put(c.id(), c));
            for (int i = 0; i < order.size(); i++) {
                add(new Row(this, byId.get(order.get(i)), i, order.size()));
            }
        }

        @Override
        public void alignWidgets() {
            int y = 0;
            for (var w : getWidgets()) {
                w.setPosAndSize(0, y, width, ROW_H);
                if (w instanceof Row r) {
                    r.alignWidgets();
                }
                y += ROW_H;
            }
        }

        void move(ResourceLocation id, int delta, boolean toEnd) {
            List<ResourceLocation> list = new ArrayList<>(order);
            int i = list.indexOf(id);
            if (i < 0) {
                return;
            }
            list.remove(i);
            int target = toEnd ? (delta < 0 ? 0 : list.size()) : Math.max(0, Math.min(list.size(), i + delta));
            list.add(target, id);
            storeOrder(list);
            refreshWidgets();
        }
    }

    private static class ArrowButton extends SimpleButton {
        ArrowButton(Panel panel, Component text, Icon icon, Callback c) {
            super(panel, text, icon, c);
        }

        @Override
        public void drawIcon(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            super.drawIcon(graphics, theme, x - 1, y - 2, 6, 8);
        }
    }

    private class Row extends Panel {
        private final MinimapInfoComponent component;
        private final int index, count;
        private final SimpleButton upButton, downButton, settingsButton;
        private final ToggleableButton shownToggle;
        private final TextField label;

        Row(EntryList list, MinimapInfoComponent component, int index, int count) {
            super(list);
            this.component = component;
            this.index = index;
            this.count = count;
            upButton = new ArrowButton(this, Component.translatable("penguteams.claims.gui.move_up"), Icons.UP,
                    (b, mb) -> list.move(component.id(), -1, isShiftKeyDown()));
            downButton = new ArrowButton(this, Component.translatable("penguteams.claims.gui.move_down"), Icons.DOWN,
                    (b, mb) -> list.move(component.id(), 1, isShiftKeyDown()));
            shownToggle = new ToggleableButton(this, ClaimsAPI.clientApi().isMinimapComponentEnabled(component),
                    Icons.VISIBILITY_SHOW, Icons.VISIBILITY_HIDE, (b, on) -> ClaimsAPI.clientApi().setMinimapComponentEnabled(component, on));
            settingsButton = new SimpleButton(this, Component.translatable("gui.settings"), Icons.SETTINGS, (b, mb) -> {
                String selected = selectedOption(component);
                List<ContextMenuItem> items = new ArrayList<>();
                component.getConfigComponents().forEach(opt ->
                        items.add(new ContextMenuItem(Component.translatable(opt.translationKey()),
                                opt.optionName().equals(selected) ? Icons.ACCEPT : Icons.REMOVE_GRAY,
                                btn -> selectOption(component, opt))));
                getGui().openContextMenu(items);
                playClickSound();
            }) {
                @Override
                public void drawIcon(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
                    super.drawIcon(graphics, theme, x, y, 12, 12);
                }
            };
            label = new TextField(this) {
                @Override
                public void addMouseOverText(TooltipList list) {
                    list.add(component.description());
                }
            };
        }

        @Override
        public void addWidgets() {
            if (index > 0) {
                add(upButton);
            }
            if (index < count - 1) {
                add(downButton);
            }
            add(shownToggle);
            add(label);
            if (!component.getConfigComponents().isEmpty()) {
                add(settingsButton);
            }
        }

        @Override
        public void alignWidgets() {
            int top = height / 6;
            upButton.setPosAndSize(6, top + 1, 6, 8);
            downButton.setPosAndSize(6, top + 11, 6, 8);
            shownToggle.setPosAndSize(width - 18, top + 2, 12, 12);
            settingsButton.setPosAndSize(width - 32, top + 2, 12, 12);
            int room = Math.max(10, shownToggle.getPosX() - 19 - (component.getConfigComponents().isEmpty() ? 0 : 14));
            label.setPosAndSize(16, 8, room, height);
            label.setText(Component.literal(ClientTextComponentUtils.ellipsize(getTheme().getFont(), component.displayName(), room).getString()));
        }

        @Override
        public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            theme.drawWidget(graphics, x, y, w, h, getWidgetType());
            if (isMouseOver()) {
                Color4I.WHITE.withAlpha(33).draw(graphics, x, y, w, h);
            }
            super.draw(graphics, theme, x, y, w, h);
        }
    }
}
