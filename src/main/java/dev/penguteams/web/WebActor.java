package dev.penguteams.web;

import com.mojang.authlib.GameProfile;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The player behind a web request, as seen by game code. {@link #source()} builds a command source that acts
 * as the player (their entity when online, their op level either way) and captures every success/failure line
 * the game sends to it, so the panel can show the same text a command or GUI would.
 * Server thread only.
 */
public final class WebActor implements CommandSource {
    private final MinecraftServer server;
    private final UUID id;
    private final String name;
    @Nullable
    private final ServerPlayer player;
    private final boolean admin;
    private final List<Component> messages = new ArrayList<>();

    public WebActor(MinecraftServer server, UUID id, String name, boolean admin) {
        this.server = server;
        this.id = id;
        this.name = name;
        this.player = server.getPlayerList().getPlayer(id);
        this.admin = admin;
    }

    public UUID id() {
        return id;
    }

    public String name() {
        return player != null ? player.getGameProfile().getName() : name;
    }

    @Nullable
    public ServerPlayer player() {
        return player;
    }

    public boolean isOnline() {
        return player != null;
    }

    public boolean admin() {
        return admin;
    }

    public GameProfile profile() {
        return player != null ? player.getGameProfile() : new GameProfile(id, name);
    }

    public Component displayName() {
        return player != null ? player.getName() : Component.literal(name);
    }

    /** Vanilla op level of the player (works offline through the ops list). */
    public int permissionLevel() {
        int level = server.getProfilePermissions(profile());
        return admin ? Math.max(level, Commands.LEVEL_GAMEMASTERS) : level;
    }

    /** A command source acting as this player whose output is captured instead of shown in game. */
    public CommandSourceStack source() {
        ServerLevel level = player != null ? player.serverLevel() : server.overworld();
        Vec3 pos = player != null ? player.position() : Vec3.atBottomCenterOf(level.getSharedSpawnPos());
        Vec2 rot = player != null ? player.getRotationVector() : Vec2.ZERO;
        return new CommandSourceStack(this, pos, rot, level, permissionLevel(), name(), displayName(), server, player);
    }

    /** All captured lines, joined. */
    public String messageText() {
        StringBuilder sb = new StringBuilder();
        for (Component c : messages) {
            if (!sb.isEmpty()) {
                sb.append('\n');
            }
            sb.append(c.getString());
        }
        return sb.toString();
    }

    public List<Component> messages() {
        return messages;
    }

    // ---------------------------------------------------------------- CommandSource

    @Override
    public void sendSystemMessage(Component component) {
        messages.add(component);
    }

    @Override
    public boolean acceptsSuccess() {
        return true;
    }

    @Override
    public boolean acceptsFailure() {
        return true;
    }

    @Override
    public boolean shouldInformAdmins() {
        return false;
    }
}
