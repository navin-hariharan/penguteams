package dev.penguteams.teams.client.gui;

import com.mojang.authlib.GameProfile;

/** A screen holding a set of players ticked for invitation (party creation, invites, allies). */
public interface InvitationSetup {
    boolean isInvited(GameProfile profile);

    void setInvited(GameProfile profile, boolean invited);
}
