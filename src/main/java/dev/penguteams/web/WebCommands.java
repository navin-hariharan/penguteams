package dev.penguteams.web;

import dev.penguteams.PenguCommands;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /penguteams web} (one-time login link) and {@code /penguteams web logout}. Available to every player;
 * the link is only ever sent to the requesting player and never logged.
 */
final class WebCommands {
    private WebCommands() {
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        PenguCommands.register(dispatcher, Commands.literal("web")
                        .executes(WebCommands::link)
                        .then(Commands.literal("logout").executes(WebCommands::logout)));
    }

    private static int link(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        String url = WebModule.createLoginLink(player);
        if (url == null) {
            ctx.getSource().sendFailure(Component.translatable("penguteams.web.not_running"));
            return 0;
        }
        Component link = Component.translatable("penguteams.web.link").withStyle(Style.EMPTY
                .withColor(ChatFormatting.AQUA)
                .withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, url))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("penguteams.web.link.hover"))));
        // sent directly (not via sendSuccess) so the token never reaches the console or other operators
        player.sendSystemMessage(link);
        player.sendSystemMessage(Component.translatable("penguteams.web.link.expires", WebConfig.TOKEN_TTL_MINUTES.get())
                .withStyle(ChatFormatting.GRAY));
        return 1;
    }

    private static int logout(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        int n = WebModule.logout(player.getUUID());
        player.sendSystemMessage(Component.translatable("penguteams.web.logout", n));
        return n;
    }
}
