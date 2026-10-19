package dev.penguteams.teams.data;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.penguteams.teams.api.Team;
import net.minecraft.commands.CommandSourceStack;

/** Parsed team argument, resolved against the server when the command runs. */
@FunctionalInterface
public interface TeamArgumentProvider {
    Team getTeam(CommandSourceStack source) throws CommandSyntaxException;
}
