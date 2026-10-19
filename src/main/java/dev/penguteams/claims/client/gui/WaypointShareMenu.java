package dev.penguteams.claims.client.gui;

import com.mojang.authlib.GameProfile;
import dev.penguteams.claims.api.client.waypoint.Waypoint;
import dev.penguteams.claims.client.ClientTeams;
import dev.penguteams.claims.net.ShareWaypointPayload;
import dev.penguteams.claims.net.ShareWaypointPayload.ShareType;
import dev.penguteams.core.client.icon.FaceIcon;
import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.icon.Icons;
import dev.penguteams.core.client.ui.ContextMenuItem;
import dev.penguteams.core.client.ui.NordButton;
import dev.penguteams.core.client.ui.Panel;
import dev.penguteams.core.client.ui.misc.SimpleToast;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.client.ui.misc.AbstractButtonListScreen;
import dev.penguteams.core.net.NetworkHelper;
import dev.penguteams.teams.api.client.KnownClientPlayer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Builds the "Share" sub-menu for a waypoint, offering only the share targets the server allows. */
public final class WaypointShareMenu {
    private WaypointShareMenu() {
    }

    public static Optional<ContextMenuItem> makeShareMenu(Player sharer, Waypoint waypoint) {
        List<ContextMenuItem> entries = new ArrayList<>();
        addEntry(entries, ShareType.SERVER, "server", Icons.BEACON, () -> send(waypoint, ShareType.SERVER, List.of()));
        addEntry(entries, ShareType.PARTY, "party", Icons.FRIENDS_GROUP, () -> send(waypoint, ShareType.PARTY, List.of()));
        addEntry(entries, ShareType.PLAYER, "player", Icons.PLAYER, () -> new PlayerPickerScreen(waypoint, onlineOthers(sharer)).openGui());
        if (entries.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(ContextMenuItem.subMenu(Component.translatable("penguteams.claims.waypoint.share"), Icons.INFO, entries));
    }

    private static void addEntry(List<ContextMenuItem> entries, ShareType type, String key, Icon icon, Runnable action) {
        if (type.isAllowed()) {
            entries.add(new ContextMenuItem(Component.translatable("penguteams.claims.waypoint.share." + key), icon, b -> action.run()));
        }
    }

    private static List<GameProfile> onlineOthers(Player sharer) {
        UUID self = sharer.getUUID();
        return ClientTeams.manager().stream()
                .flatMap(m -> m.knownClientPlayers().stream())
                .filter(KnownClientPlayer::online)
                .filter(p -> !p.id().equals(self))
                .map(KnownClientPlayer::profile)
                .sorted(Comparator.comparing(GameProfile::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private static void send(Waypoint waypoint, ShareType type, List<UUID> targets) {
        NetworkHelper.sendToServer(new ShareWaypointPayload(waypoint.getName(),
                GlobalPos.of(waypoint.getDimension(), waypoint.getPos()), type, targets));
        SimpleToast.info(Component.translatable("penguteams.claims.waypoint.shared_by_you", waypoint.getDisplayName()), Component.empty());
    }

    /** Check-list of online players to send the waypoint to. */
    private static class PlayerPickerScreen extends AbstractButtonListScreen {
        private final Waypoint waypoint;
        private final List<GameProfile> candidates;
        private final Set<UUID> picked = new LinkedHashSet<>();

        PlayerPickerScreen(Waypoint waypoint, List<GameProfile> candidates) {
            this.waypoint = waypoint;
            this.candidates = candidates;
            setTitle(Component.translatable("penguteams.claims.waypoint.share.player"));
        }

        @Override
        public void addButtons(Panel panel) {
            for (GameProfile profile : candidates) {
                panel.add(new NordButton(panel, label(profile, false), FaceIcon.getFace(profile)) {
                    @Override
                    public void onClicked(MouseButton button) {
                        boolean nowPicked = !picked.remove(profile.getId());
                        if (nowPicked) {
                            picked.add(profile.getId());
                        }
                        setTitle(label(profile, nowPicked));
                        playClickSound();
                    }
                });
            }
        }

        private static Component label(GameProfile profile, boolean checked) {
            return checked
                    ? Component.literal("☑ ").withStyle(ChatFormatting.GREEN).append(Component.literal(profile.getName()).withStyle(ChatFormatting.WHITE))
                    : Component.literal("☐ " + profile.getName());
        }

        @Override
        protected void doCancel() {
            closeGui();
        }

        @Override
        protected void doAccept() {
            if (!picked.isEmpty()) {
                send(waypoint, ShareType.PLAYER, List.copyOf(picked));
            }
            closeGui();
        }
    }
}
