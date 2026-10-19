package dev.penguteams.teams.client.gui;

import com.mojang.authlib.GameProfile;
import dev.penguteams.core.client.icon.FaceIcon;
import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.icon.Icons;
import dev.penguteams.core.client.ui.BaseScreen;
import dev.penguteams.core.client.ui.Button;
import dev.penguteams.core.client.ui.GuiHelper;
import dev.penguteams.core.client.ui.NordButton;
import dev.penguteams.core.client.ui.Panel;
import dev.penguteams.core.client.ui.SimpleButton;
import dev.penguteams.core.client.ui.TextBox;
import dev.penguteams.core.client.ui.TextField;
import dev.penguteams.core.client.ui.Theme;
import dev.penguteams.core.client.ui.VerticalSpaceWidget;
import dev.penguteams.core.client.ui.Widget;
import dev.penguteams.core.client.ui.WidgetLayout;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.client.ui.misc.NordColors;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.net.NetworkHelper;
import dev.penguteams.teams.api.TeamsAPI;
import dev.penguteams.teams.api.client.ClientTeamManager;
import dev.penguteams.teams.api.client.KnownClientPlayer;
import dev.penguteams.teams.api.property.TeamProperties;
import dev.penguteams.teams.data.TeamUtils;
import dev.penguteams.teams.net.CreatePartyPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.HashSet;
import java.util.Set;

/** Party creation: pick name, description and colour, and tick online players to invite. */
public class CreatePartyScreen extends BaseScreen implements InvitationSetup {
    private static final int MIN_LIST_WIDTH = 80;

    private final ClientTeamManager manager;
    private final Set<GameProfile> invited = new HashSet<>();
    private Color4I color;

    private Panel memberList;
    private Panel fields;
    private Button createButton;
    private TextBox nameBox;
    private TextBox descriptionBox;

    public CreatePartyScreen() {
        setSize(300, 200);
        manager = TeamsAPI.api().getClientManager();
        color = manager.selfTeam().getProperty(TeamProperties.COLOR);
    }

    @Override
    public void addWidgets() {
        Button close = new SimpleButton(this, Component.translatable("gui.cancel"), Icons.CANCEL.withTint(NordColors.SNOW_STORM_2), (b, mb) -> closeGui()) {
            @Override
            public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
                drawIcon(graphics, theme, x, y, w, h);
            }
        };
        add(close);

        Button colorButton = new SimpleButton(this, Component.translatable("gui.color"), swatch(color), (b, mb) -> {
            color = TeamUtils.randomColor();
            b.setIcon(swatch(color));
        }) {
            @Override
            public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
                icon.draw(graphics, x, y, w, h);
            }
        };
        add(colorButton);

        add(memberList = new MemberList());
        add(fields = new Fields());
        add(createButton = new NordButton(this, Component.translatable("penguteams.teams.create_party").withColor(NordColors.GREEN.rgb()), Icons.ACCEPT) {
            @Override
            public boolean renderTitleInCenter() {
                return true;
            }

            @Override
            public void onClicked(MouseButton button) {
                closeGui(false);
                NetworkHelper.sendToServer(new CreatePartyPayload(nameBox.getText(), descriptionBox.getText(), color.rgb(), Set.copyOf(invited)));
            }
        });

        close.setPosAndSize(width - 18, 5, 12, 12);
        colorButton.setPosAndSize(5, 5, 12, 12);
        memberList.setPosAndSize(1, 22, MIN_LIST_WIDTH + 9, height - 23);
    }

    private static Icon swatch(Color4I c) {
        return c.toIcon().withBorder(NordColors.POLAR_NIGHT_0, false);
    }

    @Override
    public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        GuiHelper.drawHollowRect(graphics, x, y, w, h, NordColors.POLAR_NIGHT_0, true);
        NordColors.POLAR_NIGHT_1.draw(graphics, x + 1, y + 1, w - 2, h - 2);
        NordColors.POLAR_NIGHT_0.draw(graphics, x + 1, y + 21, w - 2, 1);
        NordColors.POLAR_NIGHT_0.draw(graphics, x + memberList.width + 1, y + memberList.posY, 1, memberList.height);
    }

    @Override
    public void drawForeground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        super.drawForeground(graphics, theme, x, y, w, h);
        theme.drawString(graphics, Component.translatable("penguteams.teams.create_party"), x + w / 2, y + 7, NordColors.SNOW_STORM_1, Theme.CENTERED);
    }

    @Override
    public boolean isInvited(GameProfile profile) {
        return invited.contains(profile);
    }

    @Override
    public void setInvited(GameProfile profile, boolean invite) {
        if (invite) {
            invited.add(profile);
        } else {
            invited.remove(profile);
        }
    }

    private class MemberList extends Panel {
        MemberList() {
            super(CreatePartyScreen.this);
        }

        @Override
        public void addWidgets() {
            add(new TextField(this).addFlags(Theme.CENTERED).setText(Component.translatable("penguteams.teams.gui.add_members")));
            add(new VerticalSpaceWidget(this, 2));

            Minecraft mc = Minecraft.getInstance();
            add(new NordButton(this, Component.literal("✦ ").withStyle(ChatFormatting.GOLD).append(mc.getUser().getName()), FaceIcon.getFace(mc.getGameProfile())) {
                @Override
                public void onClicked(MouseButton button) {
                }
            });

            KnownClientPlayer self = manager.self();
            manager.knownClientPlayers().stream()
                    .filter(p -> p.isOnlineAndNotInParty() && !p.equals(self))
                    .sorted()
                    .forEach(p -> add(new InvitedButton(this, CreatePartyScreen.this, p)));
        }

        @Override
        public void alignWidgets() {
            align(new WidgetLayout.Vertical(4, 2, 1));
            width = MIN_LIST_WIDTH;
            for (Widget w : widgets) {
                width = Math.max(width, w.width);
            }
            for (Widget w : widgets) {
                w.setX(1);
                w.setWidth(width - 2);
            }
            int outerW = CreatePartyScreen.this.width;
            int outerH = CreatePartyScreen.this.height;
            fields.setPosAndSize(width + 3, 23, outerW - width - 5, outerH - 40);
            createButton.setPosAndSize(fields.posX, outerH - 15, fields.width, 13);
        }
    }

    private class Fields extends Panel {
        Fields() {
            super(CreatePartyScreen.this);
        }

        @Override
        public void addWidgets() {
            add(new TextField(this).setMaxWidth(width - 6).setText(Component.translatable("penguteams.teams.gui.party_name")));
            add(nameBox = new DarkTextBox(this));
            add(new VerticalSpaceWidget(this, 4));
            add(new TextField(this).setMaxWidth(width - 6).setText(Component.translatable("penguteams.teams.gui.party_description")));
            add(descriptionBox = new DarkTextBox(this));
            add(new VerticalSpaceWidget(this, 4));

            nameBox.ghostText = Minecraft.getInstance().getUser().getName() + "'s Party";
            descriptionBox.ghostText = "<None>";
        }

        @Override
        public void alignWidgets() {
            for (Widget w : widgets) {
                w.setX(3);
                w.setWidth(width - 6);
            }
            align(new WidgetLayout.Vertical(3, 3, 10));
        }

        @Override
        public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            NordColors.POLAR_NIGHT_2.draw(graphics, x, y, w, h);
        }
    }

    private static class DarkTextBox extends TextBox {
        DarkTextBox(Panel panel) {
            super(panel);
            setHeight(14);
        }

        @Override
        public void drawTextBox(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            NordColors.POLAR_NIGHT_0.draw(graphics, x, y, w, h);
        }
    }
}
