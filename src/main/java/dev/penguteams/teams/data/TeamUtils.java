package dev.penguteams.teams.data;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.tree.CommandNode;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.math.MathUtils;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.GameProfileCache;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;

/** Assorted server-side helpers. */
public final class TeamUtils {
    private TeamUtils() {
    }

    @Nullable
    public static ServerPlayer getPlayerByUUID(MinecraftServer server, @Nullable UUID id) {
        if (id == null || id.equals(Util.NIL_UUID)) {
            return null;
        }
        return server.getPlayerList().getPlayer(id);
    }

    /** Bright random hue, as used for new teams. */
    public static Color4I randomColor() {
        return Color4I.hsb(MathUtils.RAND.nextFloat(), 0.65F, 1F);
    }

    /** True if the player can run the command at the dotted literal path, e.g. {@code penguteams.teams.party.invite}. */
    public static boolean canPlayerUseCommand(ServerPlayer player, String dottedPath) {
        CommandNode<CommandSourceStack> node = player.server.getCommands().getDispatcher().findNode(Arrays.asList(dottedPath.split("\\.")));
        return node != null && node.canUse(player.createCommandSourceStack());
    }

    /** Name from the online player, the profile cache, or the UUID string. */
    public static String lookupPlayerName(MinecraftServer server, UUID playerId, @Nullable ServerPlayer player) {
        if (player != null) {
            return player.getGameProfile().getName();
        }
        GameProfileCache cache = server.getProfileCache();
        if (cache != null) {
            Optional<GameProfile> profile = cache.get(playerId);
            if (profile.isPresent() && profile.get().getName() != null) {
                return profile.get().getName();
            }
        }
        return playerId.toString();
    }

    public static String getDefaultPartyName(MinecraftServer server, UUID playerId, @Nullable ServerPlayer player) {
        return lookupPlayerName(server, playerId, player) + "'s Party";
    }

    /** Text that copies itself to the clipboard when clicked. */
    public static MutableComponent copyable(String text) {
        return Component.literal(text).withStyle(style -> style
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("chat.copy.click")))
                .withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, text)));
    }
}
