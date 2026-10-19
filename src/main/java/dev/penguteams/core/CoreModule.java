package dev.penguteams.core;

import dev.penguteams.core.api.RegisterCustomColorEvent;
import dev.penguteams.core.client.CoreClient;
import dev.penguteams.core.config.CoreClientConfig;
import dev.penguteams.core.config.manager.ConfigManager;
import dev.penguteams.core.integration.permissions.PermissionHelper;
import dev.penguteams.core.integration.stages.StageHelper;
import dev.penguteams.core.net.CoreNet;
import dev.penguteams.core.net.NetworkHelper;
import dev.penguteams.core.net.SyncKnownServerRegistriesPayload;
import dev.penguteams.core.util.KnownServerRegistries;
import dev.penguteams.core.util.text.ExtendableTextColor;
import dev.penguteams.core.util.text.RainbowTextColor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import java.util.HashMap;
import java.util.Map;

/**
 * Core module entry point.
 */
public final class CoreModule {
    private CoreModule() {
    }

    public static void init(IEventBus modBus, ModContainer container, Dist dist) {
        NetworkHelper.init(modBus);
        CoreNet.register();
        CoreItems.register(modBus);
        modBus.addListener(CoreModule::commonSetup);

        ConfigManager cm = ConfigManager.getInstance();
        cm.registerClientConfig(CoreClientConfig.CONFIG, "penguteams.core.client_settings");

        NeoForge.EVENT_BUS.addListener(CoreModule::serverAboutToStart);
        NeoForge.EVENT_BUS.addListener(CoreModule::serverStarted);
        NeoForge.EVENT_BUS.addListener(CoreModule::serverStopped);
        NeoForge.EVENT_BUS.addListener(CoreModule::playerLoggedIn);
        NeoForge.EVENT_BUS.addListener(CoreModule::datapackSync);

        if (dist.isClient()) {
            CoreClient.init(modBus);
        }
    }

    private static void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            PermissionHelper.INSTANCE.autoDetect();
            StageHelper.INSTANCE.autoDetect();
            Map<String, TextColor> colors = new HashMap<>();
            colors.put(RainbowTextColor.NAME, RainbowTextColor.INSTANCE);
            NeoForge.EVENT_BUS.post(new RegisterCustomColorEvent(colors));
            colors.forEach(ExtendableTextColor::addCustomColor);
        });
    }

    private static void serverAboutToStart(ServerAboutToStartEvent event) {
        ConfigManager.getInstance().onServerAboutToStart(event.getServer());
    }

    private static void serverStarted(ServerStartedEvent event) {
        KnownServerRegistries.server = KnownServerRegistries.create(event.getServer());
    }

    private static void serverStopped(ServerStoppedEvent event) {
        KnownServerRegistries.server = null;
    }

    private static void playerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            if (!FMLLoader.isProduction()) {
                sp.sendSystemMessage(Component.literal("Pengu's Teams is running in a development environment")
                        .withStyle(Style.EMPTY.withColor(RainbowTextColor.INSTANCE)));
            }
            ConfigManager.getInstance().onPlayerLoggedIn(sp);
            if (KnownServerRegistries.server == null) {
                KnownServerRegistries.server = KnownServerRegistries.create(sp.server);
            }
            NetworkHelper.sendTo(sp, new SyncKnownServerRegistriesPayload(KnownServerRegistries.server));
            StageHelper.INSTANCE.getProvider().sync(sp);
        }
    }

    private static void datapackSync(OnDatapackSyncEvent event) {
        // advancements may have changed after /reload
        if (event.getPlayer() == null) {
            KnownServerRegistries.server = KnownServerRegistries.create(event.getPlayerList().getServer());
            SyncKnownServerRegistriesPayload p = new SyncKnownServerRegistriesPayload(KnownServerRegistries.server);
            for (ServerPlayer sp : event.getPlayerList().getPlayers()) {
                NetworkHelper.sendTo(sp, p);
            }
        }
    }
}
