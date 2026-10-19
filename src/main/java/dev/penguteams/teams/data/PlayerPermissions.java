package dev.penguteams.teams.data;

import dev.penguteams.teams.api.PartyCreationValidator;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;

/** What the GUI may offer the player (computed on the server from command permissions and validators). */
public record PlayerPermissions(boolean createParty, boolean invitePlayer, boolean addAlly, Component partyPreventionReason) {
    public static final StreamCodec<RegistryFriendlyByteBuf, PlayerPermissions> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, PlayerPermissions::createParty,
            ByteBufCodecs.BOOL, PlayerPermissions::invitePlayer,
            ByteBufCodecs.BOOL, PlayerPermissions::addAlly,
            ComponentSerialization.STREAM_CODEC, PlayerPermissions::partyPreventionReason,
            PlayerPermissions::new
    );

    public static PlayerPermissions forPlayer(ServerPlayer player) {
        PartyCreationValidator.CreationResult res = TeamsAPIImpl.INSTANCE.validatePartyCreation(player);
        return new PlayerPermissions(
                TeamUtils.canPlayerUseCommand(player, "penguteams.team.party.create") && res.isSuccess(),
                TeamUtils.canPlayerUseCommand(player, "penguteams.team.party.invite"),
                TeamUtils.canPlayerUseCommand(player, "penguteams.team.party.allies.add"),
                res.reason()
        );
    }
}
