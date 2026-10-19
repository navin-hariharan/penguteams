package dev.penguteams.teams.client;

import dev.penguteams.PenguTeams;
import dev.penguteams.core.client.CustomClickEvent;
import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.icon.Icons;
import dev.penguteams.core.client.input.InputHelper;
import dev.penguteams.core.client.sidebar.SidebarButtonCreatedEvent;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.net.NetworkHelper;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamRank;
import dev.penguteams.teams.api.TeamsAPI;
import dev.penguteams.teams.api.property.TeamProperties;
import dev.penguteams.teams.config.TeamsServerConfig;
import dev.penguteams.teams.data.ClientTeamManagerImpl;
import dev.penguteams.teams.net.OpenGuiPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Client bootstrap: key binding, click ids, sidebar buttons and small client-side state. */
public final class TeamsClient {
    /** Click id opening the My Team screen ({@code "penguteams:open_gui"} in sidebar buttons / chat). */
    public static final ResourceLocation OPEN_GUI_ID = TeamsAPI.rl("open_gui");
    public static final ResourceLocation TEAM_LIVES_BUTTON_ID = PenguTeams.id("teams/team_lives");

    public static final KeyMapping OPEN_TEAMS_KEY = InputHelper.createSimpleKeyMapping("key.penguteams.teams.open_gui", "key.categories.penguteams.teams");

    private static boolean chatRedirected = false;

    private TeamsClient() {
    }

    public static void init(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(TeamsClient::customClick);
        NeoForge.EVENT_BUS.addListener(TeamsClient::clientTick);
        NeoForge.EVENT_BUS.addListener(TeamsClient::sidebarButtonCreated);
        NeoForge.EVENT_BUS.addListener(TeamsClient::loggedOut);
    }

    private static void customClick(CustomClickEvent event) {
        if (event.id().equals(OPEN_GUI_ID)) {
            requestOpenGui();
            event.setHandled();
        }
    }

    private static void clientTick(ClientTickEvent.Post event) {
        while (OPEN_TEAMS_KEY.consumeClick()) {
            if (Minecraft.getInstance().getConnection() != null) {
                requestOpenGui();
            }
        }
    }

    private static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientTeamManagerImpl.reset();
        chatRedirected = false;
    }

    private static void sidebarButtonCreated(SidebarButtonCreatedEvent event) {
        if (event.getButton().getId().equals(TEAM_LIVES_BUTTON_ID)) {
            event.getButton().addVisibilityCondition(() -> TeamsServerConfig.limitedLives().isPresent()
                    && selfTeam().map(Team::isPartyTeam).orElse(false));
            event.getButton().setTooltipOverride(TeamsClient::livesTooltip);
            event.getButton().addOverlayRender(TeamsClient::renderLivesOverlay);
        }
    }

    public static void requestOpenGui() {
        NetworkHelper.sendToServer(OpenGuiPayload.INSTANCE);
    }

    public static Optional<Team> selfTeam() {
        ClientTeamManagerImpl mgr = ClientTeamManagerImpl.getInstance();
        return mgr == null ? Optional.empty() : Optional.ofNullable(mgr.selfTeam());
    }

    /** Minecraft's logged-in user id (the id the server knows us by in online mode). */
    public static UUID localPlayerId() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null ? mc.player.getUUID() : mc.getUser().getProfileId();
    }

    public static boolean isChatRedirected() {
        return chatRedirected;
    }

    static void setChatRedirected(boolean redirected) {
        chatRedirected = redirected;
    }

    /** Icon shown next to members of the given rank (empty for ranks without one). */
    public static Optional<Icon> getRankIcon(TeamRank rank) {
        return switch (rank) {
            case ALLY -> Optional.of(Icons.FRIENDS);
            case MEMBER -> Optional.of(Icons.ACCEPT_GRAY);
            case OFFICER -> Optional.of(Icons.SHIELD);
            case OWNER -> Optional.of(Icons.DIAMOND);
            default -> Optional.empty();
        };
    }

    public static int livesRemaining() {
        return selfTeam().map(t -> t.getProperty(TeamProperties.LIVES_REMAINING)).orElse(0);
    }

    public static List<Component> livesTooltip() {
        List<Component> lines = new ArrayList<>();
        int lives = livesRemaining();
        lines.add(Component.translatable("penguteams.teams.message.limited_lives", lives, TeamsServerConfig.LIMITED_LIVES.get()));
        if (lives == 0) {
            lines.add(Component.translatable("penguteams.teams.message.limited_lives.warn").withStyle(ChatFormatting.RED));
        }
        return lines;
    }

    /** Lives counter badge in the bottom-right corner of a button of the given size. */
    public static void renderLivesOverlay(GuiGraphics graphics, Font font, int buttonSize) {
        String text = Integer.toString(livesRemaining());
        int w = font.width(text);
        graphics.pose().pushPose();
        graphics.pose().translate(buttonSize - w * 0.75F - 1, buttonSize - font.lineHeight * 0.75F, 0);
        graphics.pose().scale(0.75F, 0.75F, 1F);
        Color4I.rgb(0x208020).draw(graphics, 0, 0, w + 1, font.lineHeight);
        graphics.drawString(font, text, 1, 1, 0xFFFFFFFF);
        graphics.pose().popPose();
    }
}
