package dev.penguteams.teams.api;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Hook deciding whether a player may create a party (command, GUI or web). Register with
 * {@code TeamsAPI.api().addPartyCreationValidator(...)}. Validators run in registration order; the
 * first result whose status is not {@link ResultStatus#PASS} decides.
 */
@FunctionalInterface
public interface PartyCreationValidator {
    CreationResult SUCCESS = new CreationResult(ResultStatus.SUCCESS, Component.empty());
    CreationResult PASS = new CreationResult(ResultStatus.PASS, Component.empty());

    CreationResult validatePartyCreation(ServerPlayer player);

    record CreationResult(ResultStatus status, Component reason) {
        public static CreationResult fail(Component reason) {
            return new CreationResult(ResultStatus.FAILURE, reason);
        }

        public boolean isSuccess() {
            return status == ResultStatus.SUCCESS;
        }
    }

    enum ResultStatus {
        SUCCESS,
        PASS,
        FAILURE
    }
}
