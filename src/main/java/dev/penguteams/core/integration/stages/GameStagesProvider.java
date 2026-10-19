package dev.penguteams.core.integration.stages;

import dev.penguteams.PenguTeams;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;

/**
 * Game Stages integration via reflection on {@code net.darkhax.gamestages.GameStageHelper}.
 */
public class GameStagesProvider implements StageProvider {
    @Nullable
    private final Method hasStage;
    @Nullable
    private final Method addStage;
    @Nullable
    private final Method removeStage;
    @Nullable
    private final Method syncPlayer;

    public GameStagesProvider() {
        Method has = null, add = null, rem = null, sync = null;
        try {
            Class<?> c = Class.forName("net.darkhax.gamestages.GameStageHelper");
            has = c.getMethod("hasStage", Player.class, String.class);
            add = c.getMethod("addStage", ServerPlayer.class, String[].class);
            rem = c.getMethod("removeStage", ServerPlayer.class, String[].class);
            try {
                sync = c.getMethod("syncPlayer", ServerPlayer.class);
            } catch (NoSuchMethodException ignored) {
            }
        } catch (Exception ex) {
            PenguTeams.LOGGER.warn("Game Stages is loaded but its API could not be found ({})", ex.toString());
        }
        hasStage = has;
        addStage = add;
        removeStage = rem;
        syncPlayer = sync;
    }

    public boolean isUsable() {
        return hasStage != null && addStage != null && removeStage != null;
    }

    @Override
    public boolean has(Player player, String stage) {
        try {
            return hasStage != null && (boolean) hasStage.invoke(null, player, stage);
        } catch (Exception ex) {
            return false;
        }
    }

    @Override
    public void add(ServerPlayer player, String stage) {
        invoke(addStage, player, new String[]{stage});
    }

    @Override
    public void remove(ServerPlayer player, String stage) {
        invoke(removeStage, player, new String[]{stage});
    }

    @Override
    public void sync(ServerPlayer player) {
        if (syncPlayer != null) {
            try {
                syncPlayer.invoke(null, player);
            } catch (Exception ignored) {
            }
        }
    }

    private static void invoke(@Nullable Method m, ServerPlayer player, String[] stages) {
        if (m != null) {
            try {
                m.invoke(null, player, stages);
            } catch (Exception ex) {
                PenguTeams.LOGGER.warn("Game Stages call failed: {}", ex.toString());
            }
        }
    }

    @Override
    public String getName() {
        return "Game Stages";
    }
}
