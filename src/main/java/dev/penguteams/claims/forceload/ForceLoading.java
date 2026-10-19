package dev.penguteams.claims.forceload;

import dev.penguteams.claims.ClaimsModule;
import dev.penguteams.claims.api.ClaimsAPI;
import dev.penguteams.claims.data.ClaimedChunkImpl;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.core.math.ChunkDimPos;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.neoforged.neoforge.common.world.chunk.TicketHelper;
import net.neoforged.neoforge.common.world.chunk.TicketSet;

import java.util.HashMap;
import java.util.Map;

import java.util.UUID;

/**
 * Chunk force-loading through a NeoForge {@link TicketController}. Tickets are owned by the team UUID ("entity"
 * tickets) and are always ticking (controller id {@code penguteams:default}).
 */
public final class ForceLoading {
    private static TicketController controller;

    private ForceLoading() {
    }

    public static void setup(IEventBus modBus) {
        modBus.addListener(ForceLoading::registerControllers);
    }

    private static void registerControllers(RegisterTicketControllersEvent event) {
        controller = new TicketController(ClaimsAPI.rl("default"), ForceLoading::validate);
        event.register(controller);
    }

    /** Adds or removes the team's ticking ticket for one chunk. */
    public static void forceChunk(ServerLevel level, UUID owner, int chunkX, int chunkZ, boolean add) {
        if (controller == null) {
            ClaimsModule.LOGGER.error("Ticket controller not registered; cannot force-load [{}, {}]", chunkX, chunkZ);
            return;
        }
        boolean ok = controller.forceChunk(level, owner, chunkX, chunkZ, add, true);
        ClaimsModule.LOGGER.debug("force chunk: owner={} chunk=({}, {}) add={} -> {}", owner, chunkX, chunkZ, add, ok);
    }

    /** Drops saved tickets that no longer match a claimed, actually-force-loaded chunk of the same team. */
    private static void validate(ServerLevel level, TicketHelper helper) {
        ClaimedChunkManagerImpl mgr = ClaimedChunkManagerImpl.getInstance();
        if (mgr == null) {
            ClaimsModule.LOGGER.warn("Validating force-load tickets for {} before claim data is available; keeping them", level.dimension().location());
            return;
        }
        Map<UUID, TicketSet> all = new HashMap<>(helper.getEntityTickets());
        for (Map.Entry<UUID, TicketSet> entry : all.entrySet()) {
            UUID owner = entry.getKey();
            LongList stale = new LongArrayList(entry.getValue().nonTicking());
            for (long pos : stale) {
                helper.removeTicket(owner, pos, false);
            }
            if (!stale.isEmpty()) {
                ClaimsModule.LOGGER.info("Removed {} non-ticking force-load tickets of {} in {}", stale.size(), owner, level.dimension().location());
            }
            LongList invalid = new LongArrayList();
            for (long pos : new LongArrayList(entry.getValue().ticking())) {
                ClaimedChunkImpl cc = mgr.getChunk(new ChunkDimPos(level.dimension(), new ChunkPos(pos)));
                if (cc == null || !cc.getTeamData().getTeamId().equals(owner) || !cc.isActuallyForceLoaded()) {
                    invalid.add(pos);
                }
            }
            for (long pos : invalid) {
                helper.removeTicket(owner, pos, true);
            }
            if (!invalid.isEmpty()) {
                ClaimsModule.LOGGER.info("Removed {} stale force-load tickets of {} in {}", invalid.size(), owner, level.dimension().location());
            }
        }
    }
}
