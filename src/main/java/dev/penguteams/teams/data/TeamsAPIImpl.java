package dev.penguteams.teams.data;

import dev.penguteams.teams.api.PartyCreationValidator;
import dev.penguteams.teams.api.TeamMessage;
import dev.penguteams.teams.api.TeamsAPI;
import dev.penguteams.teams.api.client.ClientTeamManager;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

public enum TeamsAPIImpl implements TeamsAPI.API {
    INSTANCE;

    private final List<PartyCreationValidator> validators = new CopyOnWriteArrayList<>();

    @Override
    public boolean isManagerLoaded() {
        return TeamManagerImpl.INSTANCE != null;
    }

    @Override
    public TeamManagerImpl getManager() {
        return Objects.requireNonNull(TeamManagerImpl.INSTANCE, "team manager not loaded");
    }

    @Override
    public boolean isClientManagerLoaded() {
        return ClientTeamManagerImpl.getInstance() != null;
    }

    @Override
    public ClientTeamManager getClientManager() {
        return Objects.requireNonNull(ClientTeamManagerImpl.getInstance(), "client team manager not loaded");
    }

    @Override
    public void addPartyCreationValidator(PartyCreationValidator validator) {
        validators.add(validator);
    }

    @Override
    public PartyCreationValidator.CreationResult validatePartyCreation(ServerPlayer player) {
        for (PartyCreationValidator v : validators) {
            PartyCreationValidator.CreationResult r = v.validatePartyCreation(player);
            if (r.status() != PartyCreationValidator.ResultStatus.PASS) {
                return r;
            }
        }
        return PartyCreationValidator.SUCCESS;
    }

    @Override
    public TeamMessage createMessage(UUID sender, Component text) {
        return new TeamMessageImpl(sender, System.currentTimeMillis(), text);
    }
}
