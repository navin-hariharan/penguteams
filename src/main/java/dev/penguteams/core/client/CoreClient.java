package dev.penguteams.core.client;

import dev.penguteams.core.client.icon.EntityIconLoader;
import dev.penguteams.core.client.icon.FaceIcon;
import dev.penguteams.core.client.input.InputHelper;
import dev.penguteams.core.client.sidebar.SidebarButtonManager;
import dev.penguteams.core.client.sidebar.SidebarGroupGuiButton;
import dev.penguteams.core.client.util.ClientUtils;
import dev.penguteams.core.config.CoreClientConfig;
import dev.penguteams.core.config.manager.ConfigManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/** Client entry point of the core module (called from {@code CoreModule.init} on the client). */
public final class CoreClient {
    private CoreClient() {
    }

    public static void init(IEventBus modBus) {
        modBus.addListener(CoreClient::clientSetup);
        modBus.addListener(CoreClient::registerReloadListeners);
        modBus.addListener((RegisterKeyMappingsEvent e) -> InputHelper.onRegisterKeyMappings(e));
        NeoForge.EVENT_BUS.addListener(CoreClient::screenInit);
        NeoForge.EVENT_BUS.addListener(CoreClient::clientTick);
        NeoForge.EVENT_BUS.addListener(CoreClient::loggedOut);
    }

    private static void clientSetup(FMLClientSetupEvent event) {
        // configs registered during mod construction are loaded now; later registrations load immediately
        ConfigManager.getInstance().onClientLoaded();
    }

    private static void registerReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new SidebarListener());
        event.registerReloadListener(new EntityIconLoader());
    }

    /** Makes sure the layout config is loaded before sidebar buttons are matched against it. */
    private static final class SidebarListener implements PreparableReloadListener {
        @Override
        public CompletableFuture<Void> reload(PreparationBarrier barrier, ResourceManager manager,
                                              ProfilerFiller prepProfiler, ProfilerFiller applyProfiler,
                                              Executor background, Executor main) {
            ConfigManager.getInstance().onClientLoaded();
            return SidebarButtonManager.INSTANCE.reload(barrier, manager, prepProfiler, applyProfiler, background, main);
        }

        @Override
        public String getName() {
            return "penguteams sidebar buttons";
        }
    }

    private static void screenInit(ScreenEvent.Init.Post event) {
        if (areButtonsVisible(event.getScreen())) {
            event.addListener(new SidebarGroupGuiButton());
        }
    }

    private static void clientTick(ClientTickEvent.Post event) {
        ClientUtils.runPending();
    }

    private static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        FaceIcon.clearCache();
    }

    /** Whether the sidebar is shown on this screen. */
    public static boolean areButtonsVisible(@Nullable Screen screen) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !CoreClientConfig.SIDEBAR_ENABLED.get()) {
            return false;
        }
        return screen instanceof AbstractContainerScreen<?>
                && !SidebarButtonManager.INSTANCE.getButtons().isEmpty()
                && !CoreClientApi.get().isSidebarScreenBlacklisted(screen);
    }
}
