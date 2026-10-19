package dev.penguteams.claims.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.claims.ClaimsWorldConfig;
import dev.penguteams.core.net.NetworkHelper;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamsAPI;
import net.minecraft.ChatFormatting;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.OutgoingChatMessage;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * C2S: share a waypoint with the server, the sender's party or chosen players. Recipients get a chat line (in the
 * sender's name) that runs {@code /penguteams claims waypoint add ... true} when clicked.
 */
public record ShareWaypointPayload(String name, GlobalPos position, ShareType shareType, List<UUID> targets) implements CustomPacketPayload {
    public static final Type<ShareWaypointPayload> TYPE = new Type<>(PenguTeams.id("claims/share_waypoint"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ShareWaypointPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, ShareWaypointPayload::name,
            GlobalPos.STREAM_CODEC, ShareWaypointPayload::position,
            ShareType.STREAM_CODEC, ShareWaypointPayload::shareType,
            UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs.list()), ShareWaypointPayload::targets,
            ShareWaypointPayload::new
    );

    @Override
    public Type<ShareWaypointPayload> type() {
        return TYPE;
    }

    public static void handle(ShareWaypointPayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sender && msg.shareType.isAllowed()) {
                share(sender, msg);
            }
        });
    }

    private static void share(ServerPlayer sender, ShareWaypointPayload msg) {
        PlayerList playerList = sender.server.getPlayerList();
        Collection<ServerPlayer> recipients = switch (msg.shareType) {
            case SERVER -> playerList.getPlayers();
            case PARTY -> TeamsAPI.api().isManagerLoaded()
                    ? TeamsAPI.api().getManager().getTeamForPlayer(sender).map(Team::getOnlineMembers).orElse(List.of(sender))
                    : List.of(sender);
            case PLAYER -> onlineTargets(playerList, msg.targets);
        };
        String coords = msg.position.pos().getX() + " " + msg.position.pos().getY() + " " + msg.position.pos().getZ();
        String dim = msg.position.dimension().location().toString();
        String command = "/penguteams claims waypoint add \"" + msg.name.replace("\"", "'") + "\" " + coords + " " + dim + " white true";
        Component waypointText = Component.literal(msg.name).withStyle(s -> s.withColor(ChatFormatting.AQUA)
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(dim + " " + coords))));
        Component line = Component.translatable("penguteams.claims.waypoint.shared", waypointText)
                .withStyle(s -> s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command)));
        ChatType.Bound bound = ChatType.bind(ChatType.CHAT, sender).withTargetName(sender.getDisplayName());
        for (ServerPlayer target : recipients) {
            target.sendChatMessage(OutgoingChatMessage.create(PlayerChatMessage.system("").withUnsignedContent(line)), false, bound);
        }
    }

    private static List<ServerPlayer> onlineTargets(PlayerList playerList, List<UUID> ids) {
        List<ServerPlayer> list = new ArrayList<>();
        for (UUID id : ids) {
            ServerPlayer p = playerList.getPlayer(id);
            if (p != null) {
                list.add(p);
            }
        }
        return list;
    }

    public enum ShareType {
        SERVER,
        PARTY,
        PLAYER;

        public static final StreamCodec<FriendlyByteBuf, ShareType> STREAM_CODEC = NetworkHelper.enumStreamCodec(ShareType.class);

        /** Whether the server config permits this kind of sharing. */
        public boolean isAllowed() {
            return switch (this) {
                case SERVER -> ClaimsWorldConfig.WAYPOINT_SHARING_SERVER.get();
                case PARTY -> ClaimsWorldConfig.WAYPOINT_SHARING_PARTY.get();
                case PLAYER -> ClaimsWorldConfig.WAYPOINT_SHARING_PLAYERS.get();
            };
        }
    }
}
