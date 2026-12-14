package dev.penguteams.teams;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.penguteams.PenguTeams;
import dev.penguteams.core.config.manager.ConfigManager;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamsAPI;
import dev.penguteams.teams.api.event.TeamCollectPropertiesEvent;
import dev.penguteams.teams.api.event.TeamManagerEvent;
import dev.penguteams.teams.api.property.TeamProperties;
import dev.penguteams.teams.api.property.TeamPropertyArgument;
import dev.penguteams.teams.client.TeamsClient;
import dev.penguteams.teams.config.TeamsServerConfig;
import dev.penguteams.teams.data.PartyTeam;
import dev.penguteams.teams.data.TeamArgument;
import dev.penguteams.teams.data.TeamManagerImpl;
import dev.penguteams.teams.data.TeamsAPIImpl;
import dev.penguteams.teams.data.TeamsCommands;
import dev.penguteams.teams.net.TeamsNet;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.commands.synchronization.ArgumentTypeInfo;
import net.minecraft.commands.synchronization.ArgumentTypeInfos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;
import java.util.OptionalInt;

/** Teams module bootstrap: API, registries, payloads, config and server-side event wiring. */
public final class TeamsModule {
    public static final Logger LOGGER = LoggerFactory.getLogger(TeamsAPI.MOD_NAME);

    public static final DeferredRegister<ArgumentTypeInfo<?, ?>> ARGUMENT_TYPES = DeferredRegister.create(Registries.COMMAND_ARGUMENT_TYPE, PenguTeams.MOD_ID);
    public static final DeferredHolder<ArgumentTypeInfo<?, ?>, TeamArgument.Info> TEAM_ARGUMENT = ARGUMENT_TYPES.register("team",
            () -> ArgumentTypeInfos.registerByClass(TeamArgument.class, new TeamArgument.Info()));
    public static final DeferredHolder<ArgumentTypeInfo<?, ?>, TeamPropertyArgument.Info> TEAM_PROPERTY_ARGUMENT = ARGUMENT_TYPES.register("team_property",
            () -> ArgumentTypeInfos.registerByClass(TeamPropertyArgument.class, new TeamPropertyArgument.Info()));

    private TeamsModule() {
    }

    public static void init(IEventBus modBus, ModContainer container, Dist dist) {
        TeamsAPI._init(TeamsAPIImpl.INSTANCE);
        ARGUMENT_TYPES.register(modBus);
        TeamsNet.register();
        ConfigManager.getInstance().registerServerConfig(TeamsServerConfig.CONFIG, "penguteams.teams.config.server", true);

        NeoForge.EVENT_BUS.addListener(TeamsModule::collectBuiltinProperties);
        NeoForge.EVENT_BUS.addListener(TeamsModule::serverAboutToStart);
        NeoForge.EVENT_BUS.addListener(TeamsModule::serverStopped);
        NeoForge.EVENT_BUS.addListener(TeamsModule::registerCommands);
        NeoForge.EVENT_BUS.addListener(TeamsModule::levelSaved);
        NeoForge.EVENT_BUS.addListener(TeamsModule::playerLoggedIn);
        NeoForge.EVENT_BUS.addListener(TeamsModule::playerLoggedOut);
        NeoForge.EVENT_BUS.addListener(TeamsModule::playerCloned);
        NeoForge.EVENT_BUS.addListener(TeamsModule::serverChat);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class, e -> {
            if (TeamManagerImpl.INSTANCE != null) {
                dev.penguteams.teams.data.PartyWars.tick(e.getServer());
            }
        });

        if (dist.isClient()) {
            TeamsClient.init(modBus);
        }
    }

    private static void collectBuiltinProperties(TeamCollectPropertiesEvent event) {
        event.add(TeamProperties.DISPLAY_NAME);
        event.add(TeamProperties.DESCRIPTION);
        event.add(TeamProperties.COLOR);
        event.add(TeamProperties.FREE_TO_JOIN);
        event.add(TeamProperties.MAX_MSG_HISTORY_SIZE);
        event.add(TeamProperties.TEAM_STAGES);
        event.add(TeamProperties.LIVES_REMAINING);
    }

    private static void serverAboutToStart(ServerAboutToStartEvent event) {
        TeamManagerImpl mgr = new TeamManagerImpl(event.getServer());
        TeamManagerImpl.INSTANCE = mgr;
        NeoForge.EVENT_BUS.post(new TeamManagerEvent.Created(mgr));
        mgr.load();
    }

    private static void serverStopped(ServerStoppedEvent event) {
        TeamManagerImpl mgr = TeamManagerImpl.INSTANCE;
        if (mgr != null) {
            NeoForge.EVENT_BUS.post(new TeamManagerEvent.Destroyed(mgr));
        }
        TeamManagerImpl.INSTANCE = null;
        dev.penguteams.teams.data.PartyWars.clear();
    }

    private static void registerCommands(RegisterCommandsEvent event) {
        TeamsCommands.register(event.getDispatcher());
        TeamsCommands.registerAllyChat(event.getDispatcher());
        dev.penguteams.PenguCommands.registerPermissionsCommand(event.getDispatcher());
    }

    private static void levelSaved(LevelEvent.Save event) {
        if (event.getLevel() instanceof ServerLevel && TeamManagerImpl.INSTANCE != null) {
            TeamManagerImpl.INSTANCE.saveNow();
        }
    }

    private static void playerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && TeamManagerImpl.INSTANCE != null) {
            TeamManagerImpl.INSTANCE.playerLoggedIn(player, player.getUUID(), player.getScoreboardName());
        }
    }

    private static void playerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && TeamManagerImpl.INSTANCE != null) {
            TeamManagerImpl.INSTANCE.playerLoggedOut(player);
        }
    }

    /** Limited lives: each death of a party member costs a life; dying with none left removes the member. */
    private static void playerCloned(PlayerEvent.Clone event) {
        if (!event.isWasDeath() || !(event.getEntity() instanceof ServerPlayer player) || TeamManagerImpl.INSTANCE == null) {
            return;
        }
        OptionalInt maxLives = TeamsServerConfig.limitedLives();
        if (maxLives.isEmpty()) {
            return;
        }
        Optional<Team> team = TeamManagerImpl.INSTANCE.getTeamForPlayer(player);
        if (team.isEmpty() || !(team.get() instanceof PartyTeam party)) {
            return;
        }
        MinecraftServer server = player.server;
        // run a tick later: the respawned player must be in the world to receive the syncs
        server.tell(new TickTask(server.getTickCount(), () -> {
            if (!party.isValid()) {
                return;
            }
            int remaining = party.getProperty(TeamProperties.LIVES_REMAINING) - 1;
            if (remaining >= 0) {
                party.setProperty(TeamProperties.LIVES_REMAINING, remaining);
                party.syncOnePropertyToTeam(TeamProperties.LIVES_REMAINING, remaining);
                party.sendMessage(Util.NIL_UUID, Component.translatable("penguteams.teams.lost_a_life", remaining, maxLives.getAsInt()).withStyle(ChatFormatting.RED));
            } else {
                removeForNoLives(player, party);
            }
        }));
    }

    private static void removeForNoLives(ServerPlayer player, PartyTeam party) {
        try {
            if (party.getOnlineMembers().size() > 1) {
                party.sendMessage(Util.NIL_UUID, Component.translatable("penguteams.teams.kicked_no_lives", player.getName()).withStyle(ChatFormatting.RED));
            } else {
                party.sendMessage(Util.NIL_UUID, Component.translatable("penguteams.teams.disbanded_no_lives").withStyle(ChatFormatting.RED));
            }
            party.kickPlayerForcibly(player);
        } catch (CommandSyntaxException ex) {
            LOGGER.error("Could not remove {} from party {} after running out of lives: {}", player.getUUID(), party.getId(), ex.getMessage());
        }
    }


    private static void serverChat(ServerChatEvent event) {
        TeamManagerImpl mgr = TeamManagerImpl.INSTANCE;
        ServerPlayer player = event.getPlayer();
        if (mgr != null && player != null && mgr.isChatRedirected(player)) {
            mgr.getTeamForPlayer(player).ifPresent(team -> {
                team.sendMessage(player.getUUID(), event.getMessage());
                event.setCanceled(true);
            });
        }
    }
}
