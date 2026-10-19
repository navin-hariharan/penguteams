package dev.penguteams.claims;

import dev.penguteams.claims.api.ClaimsAPI;
import dev.penguteams.claims.api.event.CustomMinYEvent;
import dev.penguteams.claims.client.ClaimsClient;
import dev.penguteams.claims.forceload.ForceLoading;
import dev.penguteams.claims.net.ClaimsNet;
import dev.penguteams.core.config.manager.ConfigManager;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Entry point of the claims module, called from {@code PenguTeams}. */
public final class ClaimsModule {
    public static final Logger LOGGER = LoggerFactory.getLogger("Pengu's Teams/Claims");

    private ClaimsModule() {
    }

    public static void init(IEventBus modBus, ModContainer container, Dist dist) {
        ClaimsAPI._init(ClaimsAPIImpl.INSTANCE);
        ClaimsNet.register();
        ClaimsWorldConfig.bootstrap();
        ConfigManager.getInstance().registerServerConfig(ClaimsWorldConfig.CONFIG, "penguteams.claims.config.server", true,
                ClaimsWorldConfig::onConfigChanged);

        ForceLoading.setup(modBus);
        modBus.addListener(ClaimsModule::commonSetup);

        ClaimsEventHandler.register(NeoForge.EVENT_BUS);

        if (dist.isClient()) {
            ClaimsClient.init(modBus);
        }
    }

    private static void commonSetup(FMLCommonSetupEvent event) {
        // let other mods register custom minimum-Y calculators (used for map height scanning)
        event.enqueueWork(() -> NeoForge.EVENT_BUS.post(new CustomMinYEvent(CustomMinYRegistryImpl.getInstance(false))));
    }
}
