package dev.penguteams.teams.api.event;

import dev.penguteams.teams.api.Team;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;

/** {@code /penguteams team info} ran; listeners may {@link #add} extra lines. */
public class TeamInfoEvent extends TeamEvent {
    private final CommandSourceStack source;

    public TeamInfoEvent(Team team, CommandSourceStack source) {
        super(team);
        this.source = source;
    }

    public CommandSourceStack getSource() {
        return source;
    }

    public void add(Component line) {
        source.sendSuccess(() -> line, false);
    }
}
