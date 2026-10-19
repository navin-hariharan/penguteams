package dev.penguteams.teams.client.gui;

import dev.penguteams.core.client.config.ColorConfig;
import dev.penguteams.core.client.config.ConfigGroup;
import dev.penguteams.core.client.config.ConfigValue;
import dev.penguteams.core.client.config.ui.EditConfigScreen;
import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.icon.Icons;
import dev.penguteams.core.client.ui.BaseScreen;
import dev.penguteams.core.client.ui.Button;
import dev.penguteams.core.client.ui.ColorSelectorPanel;
import dev.penguteams.core.client.ui.Panel;
import dev.penguteams.core.client.ui.SimpleButton;
import dev.penguteams.core.client.ui.TextBox;
import dev.penguteams.core.client.ui.TextField;
import dev.penguteams.core.client.ui.Theme;
import dev.penguteams.core.client.ui.VerticalSpaceWidget;
import dev.penguteams.core.client.ui.Widget;
import dev.penguteams.core.client.ui.WidgetLayout;
import dev.penguteams.core.client.ui.input.Key;
import dev.penguteams.core.client.ui.misc.NordColors;
import dev.penguteams.core.client.util.ClientUtils;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.net.NetworkHelper;
import dev.penguteams.core.util.TooltipList;
import dev.penguteams.teams.api.TeamMessage;
import dev.penguteams.teams.api.TeamRank;
import dev.penguteams.teams.api.client.KnownClientPlayer;
import dev.penguteams.teams.api.property.TeamProperties;
import dev.penguteams.teams.api.property.TeamPropertyCollection;
import dev.penguteams.teams.client.TeamsClient;
import dev.penguteams.teams.config.TeamsServerConfig;
import dev.penguteams.teams.data.ClientTeam;
import dev.penguteams.teams.data.ClientTeamManagerImpl;
import dev.penguteams.teams.data.PlayerPermissions;
import dev.penguteams.teams.data.TeamPropertyCollectionImpl;
import dev.penguteams.teams.net.SendMessagePayload;
import dev.penguteams.teams.net.ToggleChatRedirectionPayload;
import dev.penguteams.teams.net.UpdatePropertiesRequestPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The main team screen: header buttons (colour, info, lives, chat toggle, allies, invite, settings),
 * the member list on the left and team chat on the right.
 */
public class MyTeamScreen extends BaseScreen {
    private static final List<TeamRank> LISTED_RANKS = List.of(TeamRank.OWNER, TeamRank.OFFICER, TeamRank.MEMBER, TeamRank.ALLY);
    private static final int MIN_MEMBER_WIDTH = 80;
    private static final Color4I CHAT_ON_TINT = Color4I.rgb(0xFFA060);

    private final TeamPropertyCollection properties;
    private final PlayerPermissions permissions;
    private final UUID teamId;

    private Button colorButton;
    private Button infoButton;
    @Nullable
    private Button livesButton;
    @Nullable
    private Button missingDataButton;
    private Button chatToggleButton;
    private Button allyButton;
    private Button inviteButton;
    private Button settingsButton;
    private Panel memberPanel;
    private Panel chatPanel;
    private TextBox chatBox;

    public MyTeamScreen(TeamPropertyCollection properties, PlayerPermissions permissions) {
        this.properties = properties;
        this.permissions = permissions;
        this.teamId = selfTeam().getId();
    }

    /** Rebuilds the open My Team screen, or closes it if the local player is no longer in that team. */
    public static void refreshIfOpen() {
        MyTeamScreen screen = ClientUtils.getCurrentGuiAs(MyTeamScreen.class);
        if (screen != null) {
            ClientTeam team = selfTeam();
            if (team != null && team.getId().equals(screen.teamId)) {
                // rebuilding recreates the chat box: keep whatever the player was typing
                String draft = screen.chatBox == null ? "" : screen.chatBox.getText();
                int cursor = screen.chatBox == null ? 0 : screen.chatBox.getCursorPos();
                boolean focused = screen.chatBox != null && screen.chatBox.isFocused();
                screen.refreshWidgets();
                if (screen.chatBox != null && !draft.isEmpty()) {
                    screen.chatBox.setText(draft, false);
                    screen.chatBox.moveCursorTo(Math.min(cursor, draft.length()), false);
                }
                if (screen.chatBox != null && focused) {
                    screen.chatBox.setFocused(true);
                }
            } else {
                screen.closeGui(false);
            }
        }
    }

    @Nullable
    private static ClientTeam selfTeam() {
        ClientTeamManagerImpl mgr = ClientTeamManagerImpl.getInstance();
        return mgr == null ? null : mgr.selfTeam();
    }

    @Nullable
    private static KnownClientPlayer selfPlayer() {
        ClientTeamManagerImpl mgr = ClientTeamManagerImpl.getInstance();
        return mgr == null ? null : mgr.self();
    }

    private static boolean inParty() {
        ClientTeam team = selfTeam();
        return team != null && team.isPartyTeam();
    }

    private static boolean selfIsOfficer() {
        ClientTeam team = selfTeam();
        KnownClientPlayer self = selfPlayer();
        return team != null && self != null && team.isOfficerOrBetter(self.id());
    }

    @Override
    public boolean onInit() {
        setWidth(getWindow().getGuiScaledWidth() * 4 / 5);
        setHeight(getWindow().getGuiScaledHeight() * 4 / 5);
        return true;
    }

    @Override
    public void addWidgets() {
        add(settingsButton = new IconOnlyButton(Component.translatable("gui.settings"), Icons.SETTINGS.withTint(NordColors.SNOW_STORM_2), this::openSettings));

        add(infoButton = new TooltipOnlyButton(Icons.INFO) {
            @Override
            public void addMouseOverText(TooltipList list) {
                addTeamInfo(list);
            }
        });

        livesButton = null;
        if (TeamsServerConfig.limitedLives().isPresent() && inParty()) {
            add(livesButton = new TooltipOnlyButton(Icons.HEART) {
                @Override
                public void addMouseOverText(TooltipList list) {
                    list.addAll(TeamsClient.livesTooltip());
                }

                @Override
                public void drawIcon(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
                    super.drawIcon(graphics, theme, x, y, w, h);
                    graphics.pose().pushPose();
                    graphics.pose().translate(x, y, 0F);
                    TeamsClient.renderLivesOverlay(graphics, theme.getFont(), w);
                    graphics.pose().popPose();
                }
            });
        }

        missingDataButton = null;
        if (selfPlayer() == null) {
            add(missingDataButton = new TooltipOnlyButton(Icons.CANCEL) {
                @Override
                public void addMouseOverText(TooltipList list) {
                    list.add(Component.translatable("penguteams.teams.missing_data").withStyle(ChatFormatting.RED));
                }
            });
        }

        add(colorButton = new SimpleButton(this, Component.translatable("gui.color"), swatch(properties.get(TeamProperties.COLOR)), (b, mb) -> pickColor(b)) {
            @Override
            public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
                icon.draw(graphics, x, y, w, h);
            }
        });

        add(chatToggleButton = new SimpleButton(this, Component.translatable("penguteams.teams.gui.toggle_chat"), Icons.CHAT,
                (b, mb) -> NetworkHelper.sendToServer(ToggleChatRedirectionPayload.INSTANCE)) {
            @Override
            public void addMouseOverText(TooltipList list) {
                list.add(Component.translatable("penguteams.teams.message.chat_redirected." + (TeamsClient.isChatRedirected() ? "on" : "off")));
                list.add(Component.translatable("penguteams.teams.gui.toggle_chat").withStyle(ChatFormatting.GRAY));
            }

            @Override
            public void tick() {
                setIcon(TeamsClient.isChatRedirected() ? Icons.CHAT.withTint(CHAT_ON_TINT) : Icons.CHAT);
            }

            @Override
            public boolean isEnabled() {
                return inParty();
            }

            @Override
            public boolean shouldDraw() {
                return isEnabled();
            }
        });

        add(allyButton = new SimpleButton(this, Component.translatable("penguteams.teams.gui.manage_allies"), Icons.FRIENDS, (b, mb) -> new AllyScreen().openGui()) {
            @Override
            public boolean isEnabled() {
                return inParty() && permissions.addAlly() && selfIsOfficer();
            }

            @Override
            public boolean shouldDraw() {
                return isEnabled();
            }
        });

        add(inviteButton = new SimpleButton(this, Component.translatable("penguteams.teams.gui.invite"), Icons.ADD, (b, mb) -> new InviteScreen().openGui()) {
            @Override
            public boolean isEnabled() {
                ClientTeam team = selfTeam();
                return inParty() && permissions.invitePlayer() && !TeamsServerConfig.isPartyFull(team.getMembers().size()) && selfIsOfficer();
            }

            @Override
            public boolean shouldDraw() {
                return isEnabled();
            }
        });

        add(memberPanel = new MemberPanel());
        add(chatPanel = new ChatPanel());
        add(chatBox = new ChatBox());
    }

    @Override
    public void alignWidgets() {
        super.alignWidgets();

        colorButton.setPosAndSize(5, 5, 12, 12);
        infoButton.setPosAndSize(20, 3, 16, 16);
        if (livesButton != null) {
            livesButton.setPosAndSize(40, 3, 16, 16);
        }
        if (missingDataButton != null) {
            missingDataButton.setPosAndSize(60, 3, 16, 16);
        }

        settingsButton.setPosAndSize(width - 19, 3, 16, 16);
        inviteButton.setPosAndSize(width - 37, 3, 16, 16);
        allyButton.setPosAndSize(width - 55, 3, 16, 16);
        chatToggleButton.setPosAndSize(width - 73, 3, 16, 16);

        memberPanel.setPosAndSize(1, 22, Math.max(memberPanel.width, MIN_MEMBER_WIDTH), height - 23);
    }

    @Override
    public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        super.drawBackground(graphics, theme, x, y, w, h);
        NordColors.POLAR_NIGHT_0.draw(graphics, x, y + 21, w, 1);
        NordColors.POLAR_NIGHT_0.draw(graphics, x + memberPanel.width + 1, y + memberPanel.posY, 1, memberPanel.height + 1);
    }

    @Override
    public void drawForeground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        super.drawForeground(graphics, theme, x, y, w, h);
        theme.drawString(graphics, properties.get(TeamProperties.DISPLAY_NAME), x + w / 2, y + 7, NordColors.SNOW_STORM_1, Theme.CENTERED);
    }

    @Override
    public boolean keyPressed(Key key) {
        if (key.is(GLFW.GLFW_KEY_TAB)) {
            chatBox.setFocused(true);
            return true;
        }
        return super.keyPressed(key);
    }

    /** Re-lays out the chat after a new message arrived. */
    public void refreshChat() {
        chatPanel.refreshWidgets();
    }

    private static Icon swatch(Color4I c) {
        return c.toIcon().withBorder(NordColors.POLAR_NIGHT_0, false);
    }

    private void pickColor(SimpleButton button) {
        ColorConfig config = new ColorConfig();
        config.setValue(properties.get(TeamProperties.COLOR));
        ColorSelectorPanel.popupAtMouse(getGui(), config, accepted -> {
            if (accepted) {
                Color4I c = config.getValue();
                properties.set(TeamProperties.COLOR, c);
                button.setIcon(swatch(c));
                TeamPropertyCollectionImpl update = new TeamPropertyCollectionImpl();
                update.set(TeamProperties.COLOR, c);
                NetworkHelper.sendToServer(new UpdatePropertiesRequestPayload(update));
            }
        });
    }

    private void openSettings() {
        ConfigGroup root = new ConfigGroup("penguteamsconfig", accepted -> {
            if (accepted) {
                NetworkHelper.sendToServer(new UpdatePropertiesRequestPayload(properties.copy()));
            }
            openGui();
        });
        Map<String, ConfigGroup> groups = new HashMap<>();
        properties.forEach((key, value) -> {
            if (!key.isHidden()) {
                ConfigGroup group = groups.computeIfAbsent(key.getId().getNamespace(), root::getOrCreateSubgroup);
                ConfigValue<?> cv = key.config(group, value);
                if (cv != null && !key.isPlayerEditable()) {
                    cv.setCanEdit(false);
                }
            }
        });
        new EditConfigScreen(root).openGui();
    }

    private void addTeamInfo(TooltipList list) {
        ClientTeamManagerImpl mgr = ClientTeamManagerImpl.getInstance();
        ClientTeam team = selfTeam();
        if (mgr == null || team == null) {
            return;
        }
        list.add(Component.translatable(team.getTypeTranslationKey()).withStyle(ChatFormatting.AQUA));
        list.add(Component.translatable("penguteams.teams.info.id", Component.literal(team.getId().toString()).withStyle(ChatFormatting.YELLOW)));
        list.add(Component.translatable("penguteams.teams.info.short_id", Component.literal(team.getShortName()).withStyle(ChatFormatting.YELLOW)));
        if (!team.getOwner().equals(Util.NIL_UUID)) {
            list.add(Component.translatable("penguteams.teams.info.owner", mgr.formatName(team.getOwner())));
        }
    }

    /** A header button that only draws its icon and runs an action. */
    private class IconOnlyButton extends SimpleButton {
        IconOnlyButton(Component title, Icon icon, Runnable action) {
            super(MyTeamScreen.this, title, icon, (b, mb) -> action.run());
        }

        @Override
        public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            drawIcon(graphics, theme, x, y, w, h);
        }
    }

    /** A header button that exists only for its tooltip (no click sound, no action). */
    private class TooltipOnlyButton extends SimpleButton {
        TooltipOnlyButton(Icon icon) {
            super(MyTeamScreen.this, Component.empty(), icon, (b, mb) -> {
            });
        }

        @Override
        public void playClickSound() {
        }
    }

    private class MemberPanel extends Panel {
        MemberPanel() {
            super(MyTeamScreen.this);
        }

        @Override
        public void addWidgets() {
            ClientTeamManagerImpl mgr = ClientTeamManagerImpl.getInstance();
            ClientTeam team = selfTeam();
            if (mgr == null || !mgr.isValid() || team == null) {
                return;
            }
            Map<TeamRank, List<KnownClientPlayer>> byRank = new EnumMap<>(TeamRank.class);
            team.getPlayersByRank(TeamRank.NONE).forEach((id, rank) ->
                    mgr.getKnownPlayer(id).ifPresent(p -> byRank.computeIfAbsent(rank, r -> new ArrayList<>()).add(p)));
            for (TeamRank rank : LISTED_RANKS) {
                List<KnownClientPlayer> players = byRank.getOrDefault(rank, List.of());
                players.stream()
                        .sorted(Comparator.comparing(KnownClientPlayer::name, String.CASE_INSENSITIVE_ORDER))
                        .forEach(p -> add(new MemberButton(this, p)));
            }
            if (team.isPlayerTeam()) {
                add(new CreatePartyButton(this, permissions));
            }
        }

        @Override
        public void alignWidgets() {
            align(new WidgetLayout.Vertical(1, 2, 1));
            width = MIN_MEMBER_WIDTH;
            for (Widget w : widgets) {
                width = Math.max(width, w.width);
            }
            for (Widget w : widgets) {
                w.setX(1);
                w.setWidth(width - 2);
            }
            int outerW = MyTeamScreen.this.width;
            int outerH = MyTeamScreen.this.height;
            chatPanel.setPosAndSize(width + 3, 23, outerW - width - 5, outerH - 40);
            chatBox.setPosAndSize(chatPanel.posX, outerH - 15, chatPanel.width, 13);
        }
    }

    private class ChatPanel extends Panel {
        ChatPanel() {
            super(MyTeamScreen.this);
        }

        @Override
        public void addWidgets() {
            ClientTeamManagerImpl mgr = ClientTeamManagerImpl.getInstance();
            ClientTeam team = selfTeam();
            if (mgr == null || team == null) {
                return;
            }
            UUID lastSender = null;
            for (TeamMessage msg : team.getMessageHistory()) {
                if (!msg.sender().equals(lastSender)) {
                    add(new VerticalSpaceWidget(this, 2));
                    add(new TextField(this).setMaxWidth(width).setText(mgr.formatName(msg.sender()).copy().append(":")));
                    lastSender = msg.sender();
                }
                add(new TextField(this) {
                    @Override
                    public void addMouseOverText(TooltipList list) {
                        list.add(Component.literal(DateFormat.getInstance().format(new Date(msg.date()))));
                    }
                }.setMaxWidth(width).setText(Component.literal("  ").append(msg.text())));
            }
            if (!widgets.isEmpty()) {
                add(new TextField(this).setMaxWidth(width).setText(Component.empty()));
            }
        }

        @Override
        public void alignWidgets() {
            align(new WidgetLayout.Vertical(2, 1, 1));
            movePanelScroll(0, getContentHeight());
        }

        @Override
        public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            NordColors.POLAR_NIGHT_2.draw(graphics, x, y, w, h);
        }
    }

    private class ChatBox extends TextBox {
        ChatBox() {
            super(MyTeamScreen.this);
        }

        @Override
        public void drawTextBox(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            NordColors.POLAR_NIGHT_3.draw(graphics, x, y, w, h);
        }

        @Override
        public void onEnterPressed() {
            String text = getText();
            if (!text.isBlank()) {
                NetworkHelper.sendToServer(new SendMessagePayload(text));
            }
            setText("");
            setFocused(true);
        }
    }
}
