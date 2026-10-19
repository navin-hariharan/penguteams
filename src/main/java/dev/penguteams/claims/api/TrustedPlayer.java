package dev.penguteams.claims.api;

import java.util.UUID;

/**
 * One entry of a team's trust list.
 *
 * @param id    the trusted player
 * @param name  the player's name when last trusted (for display while the player is unknown to the server)
 * @param level what the player may do in all claims of the team
 */
public record TrustedPlayer(UUID id, String name, TrustLevel level) {
}
