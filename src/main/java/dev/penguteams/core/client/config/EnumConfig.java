package dev.penguteams.core.client.config;

import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.ui.BaseScreen;
import dev.penguteams.core.client.ui.Panel;
import dev.penguteams.core.client.ui.SimpleTextButton;
import dev.penguteams.core.client.ui.Widget;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.client.ui.misc.AbstractButtonListScreen;
import dev.penguteams.core.config.NameMap;
import dev.penguteams.core.config.Tristate;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.util.TooltipList;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/**
 * A choice from a {@link NameMap}. Clicking cycles; for more than 16 choices (or with Ctrl held) a
 * searchable list screen opens instead.
 */
public class EnumConfig<E> extends ConfigWithVariants<E> {
    private static final int TOOLTIP_LIMIT = 10;
    public final NameMap<E> nameMap;

    public EnumConfig(NameMap<E> nameMap) {
        this.nameMap = nameMap;
        defaultValue = nameMap.defaultValue;
        value = nameMap.defaultValue;
    }

    @Override
    public Component getStringForGUI(@Nullable E v) {
        return v == null ? NULL_TEXT : nameMap.getDisplayName(v);
    }

    @Override
    public Color4I getColor(@Nullable E v) {
        Color4I c = v == null ? Color4I.empty() : nameMap.getColor(v);
        return c.isEmpty() ? Tristate.DEFAULT.color : c;
    }

    @Override
    public void addInfo(TooltipList list) {
        super.addInfo(list);
        if (nameMap.size() == 0) {
            return;
        }
        list.blankLine();
        for (int i = 0; i < nameMap.size(); i++) {
            if (i >= TOOLTIP_LIMIT) {
                list.add(Component.literal("... " + (nameMap.size() - i) + " more ...").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
                break;
            }
            E v = nameMap.get(i);
            boolean current = isEqual(v, value);
            MutableComponent line = Component.literal(current ? "+ " : "- ").withStyle(current ? ChatFormatting.AQUA : ChatFormatting.DARK_GRAY);
            list.add(line.append(nameMap.getDisplayName(v)));
        }
    }

    @Override
    public void onClicked(Widget clicked, MouseButton button, ConfigCallback callback) {
        if (!getCanEdit()) {
            return;
        }
        if (nameMap.values.size() > 16 || BaseScreen.isCtrlKeyDown()) {
            SelectScreen screen = new SelectScreen(clicked.getGui(), callback);
            screen.setHasSearchBox(true);
            screen.showBottomPanel(false);
            screen.showCloseButton(true);
            screen.openGui();
        } else {
            super.onClicked(clicked, button, callback);
        }
    }

    @Override
    public E getIteration(E current, boolean next) {
        return next ? nameMap.getNext(current) : nameMap.getPrevious(current);
    }

    @Override
    public Icon getIcon(@Nullable E v) {
        if (v != null && nameMap.hasIcons()) {
            Icon i = nameMap.getIcon(v);
            if (i != null && !i.isEmpty()) {
                return i;
            }
        }
        return super.getIcon(v);
    }

    private class SelectScreen extends AbstractButtonListScreen {
        private final BaseScreen returnTo;
        private final ConfigCallback callback;
        private int widest = 176;

        SelectScreen(BaseScreen returnTo, ConfigCallback callback) {
            this.returnTo = returnTo;
            this.callback = callback;
            for (E v : nameMap) {
                widest = Math.max(widest, getTheme().getStringWidth(nameMap.getDisplayName(v)));
            }
            setTitle(Component.literal(getName()));
        }

        @Override
        public void addButtons(Panel panel) {
            for (E v : nameMap) {
                Icon icon = nameMap.hasIcons() ? nameMap.getIcon(v) : Icon.empty();
                panel.add(new SimpleTextButton(panel, nameMap.getDisplayName(v), icon == null ? Icon.empty() : icon) {
                    @Override
                    public void onClicked(MouseButton button) {
                        playClickSound();
                        setCurrentValue(v);
                        doAccept();
                    }
                });
            }
        }

        @Override
        public boolean onInit() {
            setSize(Mth.clamp(widest + 35, 176, getWindow().getGuiScaledWidth() * 3 / 4),
                    Mth.clamp(nameMap.size() * 20 + 50, 166, getWindow().getGuiScaledHeight() * 4 / 5));
            return super.onInit();
        }

        @Override
        protected void doCancel() {
            returnTo.openGui();
            callback.save(false);
        }

        @Override
        protected void doAccept() {
            returnTo.openGui();
            callback.save(true);
        }
    }
}
