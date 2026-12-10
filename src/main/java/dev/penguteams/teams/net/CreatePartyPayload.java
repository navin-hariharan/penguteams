package dev.penguteams.teams.net;

import com.mojang.authlib.GameProfile;
import dev.penguteams.PenguTeams;
import dev.penguteams.teams.api.PartyCreationValidator;
import dev.penguteams.teams.api.TeamsAPI;
import dev.penguteams.teams.data.PlayerTeam;
import net.minecraft.ChatFormatting;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;
import java.util.Set;

/** C2S: the Create Party screen was submitted. */
public record CreatePartyPayload(String name, String description, int color, Set<GameProfile> invited) implements CustomPacketPayload {
    public static final Type<CreatePartyPayload> TYPE = new Type<>(PenguTeams.id("teams/create_party"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CreatePartyPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, CreatePartyPayload::name,
            ByteBufCodecs.STRING_UTF8, CreatePartyPayload::description,
            ByteBufCodecs.INT, CreatePartyPayload::color,
            ByteBufCodecs.GAME_PROFILE.apply(ByteBufCodecs.list()).<Set<GameProfile>>map(Set::copyOf, List::copyOf), CreatePartyPayload::invited,
            CreatePartyPayload::new
    );

    @Override
    public Type<CreatePartyPayload> type() {
        return TYPE;
    }

    public static void handle(CreatePartyPayload p, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player) || !TeamsAPI.api().isManagerLoaded()) {
            return;
        }
        TeamsAPI.api().getManager().getTeamForPlayer(player).ifPresent(team -> {
            PartyCreationValidator.CreationResult res = TeamsAPI.api().validatePartyCreation(player);
            if (!res.isSuccess()) {
                player.displayClientMessage(Component.translatable("penguteams.teams.party_api_only", res.reason().copy().withStyle(ChatFormatting.GOLD))
                        .withStyle(ChatFormatting.RED), false);
            } else if (team instanceof PlayerTeam playerTeam) {
                playerTeam.createParty(player.getUUID(), player, cap(p.name().strip(), 64), cap(p.description().strip(), 512), p.color(), p.invited());
            }
        });
    }

    private static String cap(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }
}
