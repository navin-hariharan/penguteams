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

    /** {@code /penguteams permissions [filter]}: lists the permission node of every command (and who has it by default). */
    public static void registerPermissionsCommand(CommandDispatcher<CommandSourceStack> dispatcher) {
        register(dispatcher, Commands.literal("permissions").requires(dev.penguteams.core.integration.permissions.CommandPerms.op())
                .executes(ctx -> listPermissions(ctx.getSource(), ""))
                .then(Commands.argument("filter", com.mojang.brigadier.arguments.StringArgumentType.word())
                        .executes(ctx -> listPermissions(ctx.getSource(), com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "filter")))));
    }

    private static int listPermissions(CommandSourceStack source, String filter) {
        var known = dev.penguteams.core.integration.permissions.CommandPerms.known();
        int[] n = {0};
        source.sendSuccess(() -> net.minecraft.network.chat.Component.translatable("penguteams.permissions.header",
                dev.penguteams.core.integration.permissions.CommandPerms.ADMIN_NODE).withStyle(net.minecraft.ChatFormatting.GOLD), false);
        known.forEach((node, def) -> {
            if (filter.isEmpty() || node.contains(filter)) {
                n[0]++;
                source.sendSuccess(() -> net.minecraft.network.chat.Component.literal(node).withStyle(net.minecraft.ChatFormatting.WHITE)
                        .append(net.minecraft.network.chat.Component.literal("  " + def).withStyle(def.equals("op") ? net.minecraft.ChatFormatting.RED : net.minecraft.ChatFormatting.GREEN)), false);
            }
        });
        dev.penguteams.PenguTeams.LOGGER.info("Permission nodes: {}", known);
        return n[0];
    }

    /** Registers {@code /penguteams <sub>} and returns the node of {@code sub}. */
    public static LiteralCommandNode<CommandSourceStack> register(CommandDispatcher<CommandSourceStack> dispatcher, LiteralArgumentBuilder<CommandSourceStack> sub) {
        dispatcher.register(Commands.literal(ROOT).then(dev.penguteams.core.integration.permissions.CommandPerms.apply(sub, sub.getLiteral())));
        return (LiteralCommandNode<CommandSourceStack>) dispatcher.getRoot().getChild(ROOT).getChild(sub.getLiteral());
    }
}
