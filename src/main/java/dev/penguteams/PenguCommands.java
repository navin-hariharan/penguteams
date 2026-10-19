package dev.penguteams;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.LiteralCommandNode;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

/**
 * Every command of the mod lives under {@code /penguteams}. Modules hand in their own sub-tree
 * ({@code team}, {@code claims}, {@code web}); Brigadier merges sub-trees that share a name.
 */
public final class PenguCommands {
    public static final String ROOT = "penguteams";

    private PenguCommands() {
    }

    /** Registers {@code /penguteams <sub>} and returns the node of {@code sub}. */
    public static LiteralCommandNode<CommandSourceStack> register(CommandDispatcher<CommandSourceStack> dispatcher, LiteralArgumentBuilder<CommandSourceStack> sub) {
        dispatcher.register(Commands.literal(ROOT).then(sub));
        return (LiteralCommandNode<CommandSourceStack>) dispatcher.getRoot().getChild(ROOT).getChild(sub.getLiteral());
    }
}
