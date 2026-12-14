package dev.penguteams.claims.net;

import dev.penguteams.PenguTeams;
import dev.penguteams.claims.ClaimsModule;
import dev.penguteams.claims.api.ChunkTeamData;
import dev.penguteams.claims.api.ClaimResult;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.claims.data.ChunkTeamDataImpl;
import dev.penguteams.core.math.ChunkDimPos;
import dev.penguteams.core.math.XZ;
import dev.penguteams.core.net.NetworkHelper;
import dev.penguteams.teams.api.TeamsAPI;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * C2S from the claim screen: apply {@code action} to chunks (chunk coordinates) in the player's current dimension.
 * {@code teamId} (admins or members of that team only) acts as another team; {@code tryAdminChanges} lets an op
 * modify chunks owned by other teams. Answered with {@link ChunkChangeResponsePayload} and {@link SendGeneralDataPayload}.
 */
public record RequestChunkChangePayload(ChunkChangeOp action, Set<XZ> chunks, boolean tryAdminChanges, Optional<UUID> teamId) implements CustomPacketPayload {
    public static final Type<RequestChunkChangePayload> TYPE = new Type<>(PenguTeams.id("claims/request_chunk_change"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RequestChunkChangePayload> STREAM_CODEC = StreamCodec.composite(
            ChunkChangeOp.STREAM_CODEC, RequestChunkChangePayload::action,
            XZ.STREAM_CODEC.apply(ByteBufCodecs.collection(HashSet::new)), RequestChunkChangePayload::chunks,
            ByteBufCodecs.BOOL, RequestChunkChangePayload::tryAdminChanges,
            ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC), RequestChunkChangePayload::teamId,
            RequestChunkChangePayload::new
    );

    @Override
    public Type<RequestChunkChangePayload> type() {
        return TYPE;
    }

    public static void handle(RequestChunkChangePayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player && ClaimedChunkManagerImpl.getInstance() != null) {
                apply(player, msg);
            }
        });
    }

    private static void apply(ServerPlayer player, RequestChunkChangePayload msg) {
        ChunkTeamData data = resolveTeamData(player, msg.teamId);
        if (data == null) {
            return;
        }
        CommandSourceStack source = player.createCommandSourceStack();
        Map<String, Integer> problems = new HashMap<>();
        int changed = 0;
        ClaimedChunkManagerImpl mgr = ClaimedChunkManagerImpl.getInstance();
        // without a team override, claims go where /claimmode says and the player's personal chunks count as their own
        ChunkTeamData claimData = msg.teamId.isEmpty() && mgr.getClaimingData(player) != null ? mgr.getClaimingData(player) : data;
        for (XZ xz : msg.chunks) {
            ChunkDimPos pos = xz.dim(player.level());
            ChunkTeamData own = msg.teamId.isEmpty() && data instanceof ChunkTeamDataImpl impl ? mgr.getOwnDataFor(player, pos, impl) : data;
            ClaimResult r = switch (msg.action) {
                case CLAIM -> claimData.claim(source, pos, false);
                case UNCLAIM -> own.unclaim(source, pos, false, msg.tryAdminChanges);
                case LOAD -> own.forceLoad(source, pos, false, msg.tryAdminChanges);
                case UNLOAD -> own.unForceLoad(source, pos, false, msg.tryAdminChanges);
            };
            if (r.isSuccess()) {
                changed++;
            } else {
                ClaimsModule.LOGGER.debug("{} could not {} {}: {}", player.getScoreboardName(), msg.action.getSerializedName(), pos, r.getResultId());
                problems.merge(r.getResultId(), 1, Integer::sum);
            }
        }
        NetworkHelper.sendTo(player, new ChunkChangeResponsePayload(msg.chunks.size(), changed, problems));
        SendGeneralDataPayload.send(data, player);
        if (msg.teamId.isPresent()) {
            SendGeneralDataPayload.send(data, data.getTeam().getOnlineMembers());
        }
    }

    @Nullable
    private static ChunkTeamData resolveTeamData(ServerPlayer player, Optional<UUID> teamId) {
        ClaimedChunkManagerImpl mgr = ClaimedChunkManagerImpl.getInstance();
        if (teamId.isEmpty()) {
            return mgr.getOrCreateData(player);
        }
        return TeamsAPI.api().getManager().getTeamByID(teamId.get()).map(team -> {
            if (!player.hasPermissions(Commands.LEVEL_GAMEMASTERS) && !team.getMembers().contains(player.getUUID())) {
                return null;
            }
            return (ChunkTeamData) mgr.getOrCreateData(team);
        }).orElseGet(() -> {
            player.sendSystemMessage(Component.translatable("penguteams.teams.team_not_found", teamId.get()).withStyle(ChatFormatting.RED));
            return null;
        });
    }

    public enum ChunkChangeOp {
        CLAIM("claim"),
        UNCLAIM("unclaim"),
        LOAD("load"),
        UNLOAD("unload");

        public static final StreamCodec<FriendlyByteBuf, ChunkChangeOp> STREAM_CODEC = NetworkHelper.enumStreamCodec(ChunkChangeOp.class);

        private final String name;

        ChunkChangeOp(String name) {
            this.name = name;
        }

        public String getSerializedName() {
            return name;
        }

        /** Mouse mapping of the claim screen: left = claim / load, right = unclaim / unload, shift = force-load ops. */
        public static ChunkChangeOp create(boolean isLeftMouse, boolean isShift) {
            if (isShift) {
                return isLeftMouse ? LOAD : UNLOAD;
            }
            return isLeftMouse ? CLAIM : UNCLAIM;
        }
    }
}
