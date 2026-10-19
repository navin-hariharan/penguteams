package dev.penguteams.claims.client.gui;

import dev.penguteams.claims.ClaimsModule;
import dev.penguteams.claims.ClaimsWorldConfig;
import dev.penguteams.claims.client.ClaimsClientConfig;
import dev.penguteams.claims.client.ClaimsClientImpl;
import dev.penguteams.claims.client.map.MapDimension;
import dev.penguteams.claims.net.SendGeneralDataPayload;
import dev.penguteams.core.client.config.ConfigManagerClient;
import dev.penguteams.core.client.icon.Icons;
import dev.penguteams.core.client.ui.Button;
import dev.penguteams.core.client.ui.Panel;
import dev.penguteams.core.client.ui.SimpleButton;
import dev.penguteams.core.client.ui.Theme;
import dev.penguteams.core.client.ui.ToggleableButton;
import dev.penguteams.core.client.ui.input.Key;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.client.ui.misc.AbstractThreePanelScreen;
import dev.penguteams.core.client.ui.misc.KeyReferenceScreen;
import dev.penguteams.core.client.util.ClientUtils;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.util.TextComponentUtils;
import dev.penguteams.core.util.TooltipList;
import dev.penguteams.teams.api.Team;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.Map;

/** Claim manager: a 15x15 chunk grid around the player for claiming, unclaiming and force-loading. */
public class ChunkScreen extends AbstractThreePanelScreen<ChunkScreenPanel> {
    private final MapDimension dimension;
    @Nullable
    private final Team openedAs;
    private final SimpleButton largeMapButton;
    private final SimpleButton settingsButton;
    private final SimpleButton serverSettingsButton;

    private ChunkScreen(MapDimension dimension, @Nullable Team openedAs) {
        this.dimension = dimension;
        this.openedAs = openedAs;
        showCloseButton(true);
        showScrollBar(false);
        largeMapButton = new SimpleButton(this, Component.translatable("penguteams.claims.gui.large_map"), Icons.MAP, (b, mb) -> LargeMapScreen.openMap());
        settingsButton = new MapScreenButtonPanel.TooltipButton(this, Component.translatable("penguteams.claims.config.client"), Icons.SETTINGS,
                (b, mb) -> ConfigManagerClient.editConfig(ClaimsClientConfig.KEY), TextComponentUtils.hotkeyTooltip("S"));
        serverSettingsButton = new MapScreenButtonPanel.TooltipButton(this, Component.translatable("penguteams.claims.gui.settings.server"),
                Icons.SETTINGS.withTint(Color4I.rgb(0xA040FF)),
                (b, mb) -> ConfigManagerClient.editConfig(ClaimsWorldConfig.KEY, !isOp()), TextComponentUtils.hotkeyTooltip("Ctrl + S"));
    }

    public static void openChunkScreen() {
        openChunkScreen(null);
    }

    /** @param openedAs team whose claims are being managed (an op used {@code /penguteams claims admin open_claim_gui_as}), or null for the player's own */
    public static void openChunkScreen(@Nullable Team openedAs) {
        MapDimension.getCurrent().ifPresentOrElse(d -> new ChunkScreen(d, openedAs).openGui(),
                () -> ClaimsModule.LOGGER.warn("No map data for the current dimension; claim screen not opened"));
    }

    /** Shows the result of a claim/unclaim request on the open claim screen, if any. */
    private static final SystemToast.SystemToastId CLAIM_RESULT_TOAST = new SystemToast.SystemToastId();

    public static void notifyChunkUpdates(int total, int changed, Map<String, Integer> problems) {
        ChunkScreen screen = ClientUtils.getCurrentGuiAs(ChunkScreen.class);
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        ChunkScreenPanel.UpdateInfo info = new ChunkScreenPanel.UpdateInfo(total, changed, problems, mc.level.getGameTime());
        if (screen != null) {
            screen.mainPanel.setUpdateInfo(info);
        } else if (mc.screen != null) {
            // Request came from another mod's map screen (e.g. JourneyMap), which hides the action bar: use a toast.
            SystemToast.addOrUpdate(mc.getToasts(), CLAIM_RESULT_TOAST, info.summary(), info.problemText());
        } else {
            mc.player.displayClientMessage(info.actionBarText(), true);
        }
    }

    static boolean isOp() {
        return Minecraft.getInstance().player != null && Minecraft.getInstance().player.hasPermissions(Commands.LEVEL_GAMEMASTERS);
    }

    public MapDimension getDimension() {
        return dimension;
    }

    @Nullable
    public Team getOpenedAs() {
        return openedAs;
    }

    @Override
    public boolean onInit() {
        int size = (int) (getWindow().getGuiScaledHeight() * 0.85F);
        setWidth(Math.min(size + 2, getWindow().getGuiScaledWidth() - 2));
        setHeight(Math.min(size + getTopPanelHeight() + getBottomPanelHeight(), getWindow().getGuiScaledHeight() - 2));
        return true;
    }

    @Override
    public void addWidgets() {
        super.addWidgets();
        if (ClaimsWorldConfig.playerHasMapStage(Minecraft.getInstance().player)) {
            add(largeMapButton);
        }
        add(settingsButton);
        add(serverSettingsButton);
    }

    @Override
    public void alignWidgets() {
        super.alignWidgets();
        // these sit in the top-left corner of the window, outside the dialog
        largeMapButton.setPosAndSize(2 - getX(), 2 - getY(), 16, 16);
        settingsButton.setPosAndSize(2 - getX(), 20 - getY(), 16, 16);
        serverSettingsButton.setPosAndSize(2 - getX(), 38 - getY(), 16, 16);
    }

    @Override
    public boolean keyPressed(Key key) {
        if (key.is(GLFW.GLFW_KEY_M) || key.is(GLFW.GLFW_KEY_C)) {
            return LargeMapScreen.openMap();
        }
        if (key.is(GLFW.GLFW_KEY_S)) {
            (Screen.hasControlDown() ? serverSettingsButton : settingsButton).onClicked(MouseButton.LEFT);
            return true;
        }
        return super.keyPressed(key);
    }

    @Override
    protected void doCancel() {
        closeGui();
    }

    @Override
    protected void doAccept() {
    }

    @Override
    protected int getTopPanelHeight() {
        return 16;
    }

    @Override
    protected int getBottomPanelHeight() {
        // room for the "opened as" line when managing another team
        return openedAs == null ? BOTTOM_PANEL_H - 8 : BOTTOM_PANEL_H;
    }

    @Override
    protected int getScrollbarWidth() {
        return 0;
    }

    @Override
    protected ChunkScreenPanel createMainPanel() {
        return new ChunkScreenPanel(this);
    }

    @Override
    protected Panel createTopPanel() {
        return new HeaderPanel();
    }

    @Override
    protected Panel createBottomPanel() {
        return new FooterPanel();
    }

    private class HeaderPanel extends Panel {
        private final Button unclaimAllButton;
        private final Button adminButton;
        private final Button helpButton;
        private final Button claimModeButton;
        private final Button closeButton;

        HeaderPanel() {
            super(ChunkScreen.this);
            unclaimAllButton = new SimpleButton(this, Component.translatable("penguteams.claims.gui.unclaim_all"), Icons.BIN, (b, mb) -> {
                if (isShiftKeyDown()) {
                    mainPanel.unclaimAll();
                } else {
                    getGui().openYesNo(Component.translatable("penguteams.claims.gui.unclaim_all"),
                            Component.translatable("penguteams.claims.gui.unclaim_all.description"), () -> mainPanel.unclaimAll());
                }
            }).setForceButtonSize(false);
            adminButton = new AdminToggle(this).setForceButtonSize(false);
            helpButton = new SimpleButton(this, Component.translatable("penguteams.claims.gui.chunk_info"), Icons.INFO,
                    (b, mb) -> new HelpScreen().openGui()).setForceButtonSize(false);
            claimModeButton = new SimpleButton(this, ClaimsClientConfig.CLAIM_MODE.get().description(), ClaimsClientConfig.CLAIM_MODE.get().icon(), (b, mb) -> {
                GuiClaimMode mode = ClaimsClientConfig.CLAIM_MODE.get().next();
                ClaimsClientConfig.CLAIM_MODE.set(mode);
                ClaimsClientConfig.save();
                b.setIcon(mode.icon());
                b.setTitle(mode.description());
            });
            closeButton = new SimpleButton(this, Component.translatable("gui.close"), Icons.CANCEL, (b, mb) -> doCancel()).setForceButtonSize(false);
        }

        @Override
        public void addWidgets() {
            add(unclaimAllButton);
            if (openedAs == null && !Minecraft.getInstance().isSingleplayer() && isOp()) {
                add(adminButton);
            }
            add(claimModeButton);
            add(helpButton);
            add(closeButton);
        }

        @Override
        public void alignWidgets() {
            unclaimAllButton.setPosAndSize(2, 2, 12, 12);
            adminButton.setPosAndSize(18, 1, 12, 12);
            claimModeButton.setPosAndSize(width - 48, 2, 12, 12);
            helpButton.setPosAndSize(width - 32, 2, 12, 12);
            closeButton.setPosAndSize(width - 16, 2, 12, 12);
        }

        @Override
        public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            theme.drawPanelBackground(graphics, x, y, w, h);
            Color4I.BLACK.withAlpha(80).draw(graphics, x, y + h - 1, w, 1);
        }
    }

    private class AdminToggle extends ToggleableButton {
        AdminToggle(Panel parent) {
            super(parent, false, Icons.LOCK_OPEN, Icons.LOCK, (b, on) -> mainPanel.setAdminEnabled(on));
            setEnabledText(Component.translatable("penguteams.claims.gui.admin_mode_enabled"));
            setDisabledText(Component.translatable("penguteams.claims.gui.admin_mode_disabled"));
        }

        @Override
        public void addMouseOverText(TooltipList list) {
            super.addMouseOverText(list);
            list.add(Component.translatable("penguteams.claims.gui.admin_mode_info").withStyle(ChatFormatting.GRAY));
        }
    }

    private class FooterPanel extends Panel {
        FooterPanel() {
            super(ChunkScreen.this);
        }

        @Override
        public void addWidgets() {
        }

        @Override
        public void alignWidgets() {
        }

        @Override
        public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            theme.drawPanelBackground(graphics, x, y, w, h);
            Color4I.GRAY.withAlpha(64).draw(graphics, x, y, w, 1);
            SendGeneralDataPayload.GeneralChunkData data = ClaimsClientImpl.INSTANCE.getGeneralData();
            if (data != null) {
                theme.drawString(graphics, usage("penguteams.claims.gui.claimed", data.claimed(), data.maxClaimChunks()), x + 4, y + 4);
                Component loaded = usage("penguteams.claims.gui.force_loaded", data.loaded(), data.maxForceLoadChunks());
                theme.drawString(graphics, loaded, x + w - theme.getStringWidth(loaded) - 2, y + 4);
            }
            if (openedAs != null) {
                Component as = Component.translatable("penguteams.claims.gui.opened_as", openedAs.getName());
                theme.drawString(graphics, as, x + w - theme.getStringWidth(as) - 2, y + h - theme.getFontHeight(), Color4I.WHITE, Theme.SHADOW);
            }
        }

        private static Component usage(String key, int used, int max) {
            ChatFormatting c = used > max ? ChatFormatting.RED : used == max ? ChatFormatting.YELLOW : ChatFormatting.GREEN;
            MutableComponent out = Component.translatable(key).append(": ");
            return out.append(Component.literal(used + " / " + max).withStyle(c));
        }
    }

    private static class HelpScreen extends KeyReferenceScreen {
        HelpScreen() {
            super("penguteams.claims.gui.chunk_info.text");
        }

        @Override
        public Component getTitle() {
            return Component.translatable("penguteams.claims.gui.chunk_info");
        }
    }
}
