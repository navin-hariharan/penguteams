package dev.penguteams.teams.net;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.penguteams.PenguTeams;
import dev.penguteams.core.net.NetworkHelper;
import dev.penguteams.teams.TeamsModule;
import dev.penguteams.teams.api.TeamRank;
import dev.penguteams.teams.api.TeamsAPI;
import dev.penguteams.teams.data.PartyTeam;
import net.minecraft.ChatFormatting;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** C2S: a member-list context menu action or an invite/ally screen submission. */
public record PlayerGuiOperationPayload(Operation op, List<UUID> targets) implements CustomPacketPayload {
    public static final Type<PlayerGuiOperationPayload> TYPE = new Type<>(PenguTeams.id("teams/player_gui_operation"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PlayerGuiOperationPayload> STREAM_CODEC = StreamCodec.composite(
            NetworkHelper.enumStreamCodec(Operation.class), PlayerGuiOperationPayload::op,
            UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs.list()), PlayerGuiOperationPayload::targets,
            PlayerGuiOperationPayload::new
    );

    public static PlayerGuiOperationPayload forUUID(Operation op, UUID target) {
        return new PlayerGuiOperationPayload(op, List.of(target));
    }

    public static PlayerGuiOperationPayload forGameProfiles(Operation op, Collection<GameProfile> targets) {
        return new PlayerGuiOperationPayload(op, targets.stream().map(GameProfile::getId).toList());
    }

    @Override
    public Type<PlayerGuiOperationPayload> type() {
        return TYPE;
    }

    public static void handle(PlayerGuiOperationPayload p, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer sender) || !TeamsAPI.api().isManagerLoaded()) {
            return;
        }
        TeamsAPI.api().getManager().getTeamForPlayerID(sender.getUUID()).ifPresent(team -> {
            if (team instanceof PartyTeam party) {
                TeamRank senderRank = party.getRankForPlayer(sender.getUUID());
                for (UUID target : p.targets()) {
                    process(sender, senderRank, party, p.op(), target);
                }
            }
        });
    }

    private static void process(ServerPlayer sender, TeamRank senderRank, PartyTeam party, Operation op, UUID targetId) {
        if (op.requiresSameTeam() && !TeamsAPI.api().getManager().arePlayersInSameTeam(sender.getUUID(), targetId)) {
            return;
        }
        TeamRank targetRank = party.getRankForPlayer(targetId);
        TeamsModule.LOGGER.debug("GUI operation {} by {} ({}) on {} ({}) in {}", op, sender.getUUID(), senderRank, targetId, targetRank, party.getShortName());
        List<GameProfile> target = List.of(new GameProfile(targetId, TeamsAPI.api().getManager().getPlayerNameString(targetId).orElse("")));
        try {
            switch (op) {
                case KICK -> {
                    if (senderRank.getPower() > targetRank.getPower()) {
                        party.kick(sender.createCommandSourceStack(), target);
                    }
                }
                case PROMOTE -> {
                    if (senderRank.isOwner() && targetRank == TeamRank.MEMBER) {
                        party.promote(sender, target);
                    }
                }
                case DEMOTE -> {
                    if (senderRank.isOwner() && targetRank == TeamRank.OFFICER) {
                        party.demote(sender, target);
                    }
                }
                case TRANSFER_OWNER -> {
                    if (senderRank.isOwner()) {
                        ServerPlayer newOwner = sender.server.getPlayerList().getPlayer(targetId);
                        party.transferOwnership(sender.createCommandSourceStack(), newOwner != null ? newOwner.getGameProfile() : target.getFirst());
                    }
                }
                case LEAVE -> party.leave(sender.getUUID());
                case INVITE -> {
                    if (senderRank.isOfficerOrBetter()) {
                        ServerPlayer invitee = sender.server.getPlayerList().getPlayer(targetId);
                        if (invitee != null) {
                            party.invite(sender, List.of(invitee.getGameProfile()));
                        }
                    }
                }
                case ADD_ALLY -> {
                    if (senderRank.isOfficerOrBetter() && targetRank.isNoneOrBetter()) {
                        party.addAlly(sender.createCommandSourceStack(), target);
                    }
                }
                case REMOVE_ALLY -> {
                    if (senderRank.isOfficerOrBetter() && targetRank.isAllyOrBetter()) {
                        party.removeAlly(sender.createCommandSourceStack(), target);
                    }
                }
            }
        } catch (CommandSyntaxException ex) {
            sender.displayClientMessage(Component.literal(ex.getMessage()).withStyle(ChatFormatting.RED), false);
        }
    }

    public enum Operation {
        PROMOTE(true),
        DEMOTE(true),
        LEAVE(true),
        KICK(true),
        TRANSFER_OWNER(true),
        INVITE(false),
        ADD_ALLY(false),
        REMOVE_ALLY(false);

        private final boolean requiresSameTeam;

        Operation(boolean requiresSameTeam) {
            this.requiresSameTeam = requiresSameTeam;
        }

        public boolean requiresSameTeam() {
            return requiresSameTeam;
        }
    }
}
