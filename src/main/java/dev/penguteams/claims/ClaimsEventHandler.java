package dev.penguteams.claims;

import dev.penguteams.claims.api.ChunkProperties;
import dev.penguteams.claims.api.ClaimsTags;
import dev.penguteams.claims.api.ClaimedChunk;
import dev.penguteams.claims.api.Protection;
import dev.penguteams.claims.data.ChunkSyncInfo;
import dev.penguteams.claims.data.ChunkTeamDataImpl;
import dev.penguteams.claims.data.ClaimRegion;
import dev.penguteams.claims.data.ClaimExpirationManager;
import dev.penguteams.claims.data.ClaimedChunkImpl;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.claims.forceload.ForceLoading;
import dev.penguteams.claims.net.LoginDataPayload;
import dev.penguteams.claims.net.PlayerDeathPayload;
import dev.penguteams.claims.net.PlayerVisibilityPayload;
import dev.penguteams.claims.net.SendGeneralDataPayload;
import dev.penguteams.claims.net.SendManyChunksPayload;
import dev.penguteams.claims.util.ClaimsUtils;
import dev.penguteams.claims.util.ClaimBoundaryHelper;
import dev.penguteams.claims.util.DimensionFilter;
import dev.penguteams.core.math.ChunkDimPos;
import dev.penguteams.core.net.NetworkHelper;
import dev.penguteams.core.integration.stages.StageHelper;
import dev.penguteams.teams.api.TeamsAPI;
import dev.penguteams.teams.api.event.PlayerJoinedPartyTeamEvent;
import dev.penguteams.teams.api.event.PlayerLeftPartyTeamEvent;
import dev.penguteams.teams.api.event.PlayerLoggedInAfterTeamEvent;
import dev.penguteams.teams.api.event.PlayerTransferredTeamOwnershipEvent;
import dev.penguteams.teams.api.event.TeamAllyEvent;
import dev.penguteams.teams.api.event.TeamCollectPropertiesEvent;
import dev.penguteams.teams.api.event.TeamCreatedEvent;
import dev.penguteams.teams.api.event.TeamEvent;
import dev.penguteams.teams.api.event.TeamManagerEvent;
import dev.penguteams.teams.api.event.TeamPropertiesChangedEvent;
import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.EntityMobGriefingEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** All game-bus listeners of the claims module: team lifecycle, protection, sync and ticking. */
public final class ClaimsEventHandler {
    private ClaimsEventHandler() {
    }

    public static void register(IEventBus bus) {
        // lifecycle
        bus.addListener(ClaimsEventHandler::teamManagerCreated);
        bus.addListener(ClaimsEventHandler::teamManagerDestroyed);
        bus.addListener(ClaimsEventHandler::levelLoad);
        bus.addListener(ClaimsEventHandler::registerCommands);
        bus.addListener(ClaimsEventHandler::serverTick);

        // teams
        bus.addListener(ClaimsEventHandler::teamCreated);
        bus.addListener(ClaimsEventHandler::teamLoaded);
        bus.addListener(ClaimsEventHandler::teamSaved);
        bus.addListener(ClaimsEventHandler::teamDeleted);
        bus.addListener(ClaimsEventHandler::collectProperties);
        bus.addListener(ClaimsEventHandler::playerLoggedIn);
        bus.addListener(ClaimsEventHandler::playerLoggedOut);
        bus.addListener(ClaimsEventHandler::playerJoinedParty);
        bus.addListener(ClaimsEventHandler::playerLeftParty);
        bus.addListener(ClaimsEventHandler::ownershipTransferred);
        bus.addListener(ClaimsEventHandler::propertiesChanged);
        bus.addListener(ClaimsEventHandler::allianceChanged);
        // a rented claim can't be unclaimed by its owner while the rent is paid (operators still can)
        bus.addListener(dev.penguteams.claims.api.event.ClaimedChunkEvent.BeforeUnclaim.class, e -> {
            if (e.getChunk() instanceof ClaimedChunkImpl c && c.getRegion() != null && c.getRegion().getListing() != null
                    && c.getRegion().getListing().isRented(System.currentTimeMillis()) && !dev.penguteams.core.integration.permissions.CommandPerms.isAdmin(e.getSource())) {
                e.setProblem(dev.penguteams.claims.api.ClaimResult.customProblem("penguteams.claims.market.cant_unclaim_rented"));
            }
        });
        // claim names and relations for client map integrations (JourneyMap)
        bus.addListener(dev.penguteams.claims.api.event.ClaimedChunkEvent.AfterClaim.class, e -> ClaimMapInfo.INSTANCE.teamChanged(e.getChunk().getTeamData().getTeam().getId()));
        bus.addListener(dev.penguteams.claims.api.event.ClaimedChunkEvent.AfterUnclaim.class, e -> ClaimMapInfo.INSTANCE.teamChanged(e.getChunk().getTeamData().getTeam().getId()));
        bus.addListener(dev.penguteams.claims.api.event.ClaimRegionChangedEvent.class, e -> {
            if (e.getRegion() instanceof dev.penguteams.claims.data.ClaimRegion r) {
                ClaimMapInfo.INSTANCE.teamChanged(r.ownerData().getTeam().getId());
            }
        });
        bus.addListener(dev.penguteams.teams.api.event.TeamAllyEvent.class, e -> ClaimMapInfo.INSTANCE.allChanged());
        bus.addListener(dev.penguteams.teams.api.event.PlayerChangedTeamEvent.class, e -> ClaimMapInfo.INSTANCE.allChanged());
        bus.addListener(dev.penguteams.teams.api.event.TeamPropertiesChangedEvent.class, e -> ClaimMapInfo.INSTANCE.teamChanged(e.getTeam().getId()));

        // protection
        bus.addListener(ClaimsEventHandler::leftClickBlock);
        bus.addListener(ClaimsEventHandler::rightClickBlock);
        bus.addListener(ClaimsEventHandler::rightClickItem);
        bus.addListener(ClaimsEventHandler::interactEntity);
        bus.addListener(ClaimsEventHandler::interactEntitySpecific);
        bus.addListener(ClaimsEventHandler::attackEntity);
        bus.addListener(ClaimsEventHandler::blockBreak);
        bus.addListener(ClaimsEventHandler::blockPlace);
        bus.addListener(ClaimsEventHandler::farmlandTrample);
        bus.addListener(ClaimsEventHandler::fluidPlaceBlock);
        bus.addListener(ClaimsEventHandler::mobGriefing);
        bus.addListener(ClaimsEventHandler::explosionDetonate);

        // players
        bus.addListener(ClaimsEventHandler::enteringSection);
        bus.addListener(ClaimsEventHandler::playerCloned);
        bus.addListener(ClaimsEventHandler::playerChangedDimension);
    }

    private static ClaimedChunkManagerImpl mgr() {
        return ClaimedChunkManagerImpl.getInstance();
    }

    private static boolean loaded() {
        return mgr() != null;
    }

    // ---------------------------------------------------------------- lifecycle

    private static void teamManagerCreated(TeamManagerEvent.Created event) {
        ClaimedChunkManagerImpl.init(event.getManager());
        ClaimExpirationManager.INSTANCE.reset();
        LongRangePlayerTracker.INSTANCE.reset();
        DimensionFilter.clearMatcherCaches();
    }

    private static void teamManagerDestroyed(TeamManagerEvent.Destroyed event) {
        ClaimedChunkManagerImpl.shutdown();
        LongRangePlayerTracker.INSTANCE.reset();
    }

    private static void levelLoad(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level) {
            if (loaded()) {
                mgr().initForceLoadedChunks(level);
            } else {
                ClaimsModule.LOGGER.warn("Level {} loaded before claim data was ready; its force-loaded chunks were not restored", level.dimension().location());
            }
        }
    }

    private static void registerCommands(RegisterCommandsEvent event) {
        ClaimsCommands.register(event.getDispatcher());
    }

    private static void serverTick(ServerTickEvent.Post event) {
        if (loaded()) {
            ClaimExpirationManager.INSTANCE.tick(event.getServer());
            LongRangePlayerTracker.INSTANCE.tick(event.getServer());
            mgr().processPendingRegionSplits();
            PlaytimeTracker.INSTANCE.tick(event.getServer());
            ClaimEntryTracker.INSTANCE.tick(event.getServer());
            ClaimMapInfo.INSTANCE.tick(event.getServer());
            ClaimMarket.tick(event.getServer());
        }
    }

    // ---------------------------------------------------------------- teams

    private static void teamCreated(TeamCreatedEvent event) {
        if (loaded()) {
            mgr().getOrCreateData(event.getTeam());
        }
    }

    private static void teamLoaded(TeamEvent.Loaded event) {
        if (loaded()) {
            mgr().getOrCreateData(event.getTeam());
        }
    }

    private static void teamSaved(TeamEvent.Saved event) {
        if (loaded()) {
            mgr().getOrCreateData(event.getTeam()).saveNow();
        }
    }

    /**
     * A deleted team's trust list goes with it. Parties were already handled when their last member left; a deleted
     * server team also releases its claims (the team no longer exists, so nothing could own or manage them).
     */
    private static void teamDeleted(TeamEvent.Deleted event) {
        if (!loaded()) {
            return;
        }
        ChunkTeamDataImpl data = mgr().getDataIfLoaded(event.getTeam().getId());
        if (data == null) {
            return;
        }
        int trusted = data.removeTrust(entry -> true);
        if (event.getTeam().isServerTeam()) {
            CommandSourceStack source = mgr().getMinecraftServer().createCommandSourceStack();
            int released = 0;
            for (ClaimedChunkImpl chunk : new ArrayList<>(data.getClaimedChunks())) {
                if (data.unclaim(source, chunk.getPos(), false, true).isSuccess()) {
                    released++;
                }
            }
            mgr().deleteTeam(event.getTeam());
            ClaimsModule.LOGGER.info("Server team {} was deleted: released {} claims, removed {} trust entries", event.getTeam().getShortName(), released, trusted);
        } else if (trusted > 0) {
            data.saveNow();
        }
    }

    private static void collectProperties(TeamCollectPropertiesEvent event) {
        event.add(ChunkProperties.ALLOW_EXPLOSIONS);
        event.add(ChunkProperties.ALLOW_MOB_GRIEFING);
        event.add(ChunkProperties.ALLOW_ALL_FAKE_PLAYERS);
        event.add(ChunkProperties.ALLOW_NAMED_FAKE_PLAYERS);
        event.add(ChunkProperties.ALLOW_FAKE_PLAYERS_BY_ID);
        event.add(ChunkProperties.BLOCK_EDIT_MODE);
        event.add(ChunkProperties.BLOCK_INTERACT_MODE);
        event.add(ChunkProperties.ENTITY_INTERACT_MODE);
        event.add(ChunkProperties.NONLIVING_ENTITY_ATTACK_MODE);
        event.add(ChunkProperties.CLAIM_VISIBILITY);
        event.add(ChunkProperties.LOCATION_MODE);
    }

    private static void playerLoggedIn(PlayerLoggedInAfterTeamEvent event) {
        if (!loaded()) {
            return;
        }
        ServerPlayer player = event.getPlayer();
        ClaimedChunkManagerImpl m = mgr();
        ChunkTeamDataImpl data = m.getOrCreateData(player);
        if (data == null) {
            ClaimsModule.LOGGER.warn("Player {} logged in without a team", player.getGameProfile().getName());
            return;
        }
        ChunkTeamDataImpl personalData = m.getPersonalData(player.getUUID());
        if (personalData != null) {
            PlaytimeTracker.INSTANCE.onLogin(player, personalData);
            if (personalData != data) {
                // personal claims of a party member keep their own limit, idle timer and force-load state
                ClaimExpiry.warnOnLogin(player, personalData, System.currentTimeMillis(), true);
                personalData.setLastLoginTime(System.currentTimeMillis());
                personalData.setForceLoadMember(player.getUUID(), ClaimsWorldConfig.canPlayerOfflineForceload(player));
                personalData.updateLimits();
                if (!personalData.getClaimedChunks().isEmpty() && !personalData.canDoOfflineForceLoading()) {
                    personalData.updateChunkTickets(true);
                }
            }
        }
        data.updateLimits();

        NetworkHelper.sendTo(player, new LoginDataPayload(TeamsAPI.api().getManager().getId()));
        SendGeneralDataPayload.send(data, player);
        ClaimPanel.syncMode(player);

        // every claim the player is allowed to see, grouped per team and dimension
        long now = System.currentTimeMillis();
        Map<UUID, Map<ResourceKey<Level>, List<ChunkSyncInfo>>> byTeam = new HashMap<>();
        for (ClaimedChunkImpl chunk : m.getAllClaimedChunks()) {
            byTeam.computeIfAbsent(chunk.getTeamData().getTeamId(), k -> new HashMap<>())
                    .computeIfAbsent(chunk.getPos().dimension(), k -> new ArrayList<>())
                    .add(ChunkSyncInfo.create(now, chunk.getPos().x(), chunk.getPos().z(), chunk));
        }
        byTeam.forEach((teamId, dims) -> TeamsAPI.api().getManager().getTeamByID(teamId).ifPresent(team -> {
            ChunkTeamDataImpl teamData = m.getOrCreateData(team);
            if (teamData.canPlayerUse(player, ChunkProperties.CLAIM_VISIBILITY)) {
                dims.forEach((dim, list) -> NetworkHelper.sendTo(player, new SendManyChunksPayload(dim, teamId, list)));
            }
        }));

        ClaimMarket.showMissed(player);
        ClaimMarket.showDeals(player);
        ClaimExpiry.warnOnLogin(player, data, now, false);
        data.setLastLoginTime(now);
        data.setForceLoadMember(player.getUUID(), ClaimsWorldConfig.canPlayerOfflineForceload(player));
        if (data.getTeam().getOnlineMembers().size() == 1 && !data.canDoOfflineForceLoading()) {
            // first member online: chunks of a team without offline force-loading come back now
            data.updateChunkTickets(true);
        }
        PlayerVisibilityPayload.syncToLevel(player.level());
        ClaimMapInfo.INSTANCE.playerJoined(player.getUUID());
    }

    private static void playerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !loaded() || !TeamsAPI.api().isManagerLoaded()) {
            return;
        }
        PlayerNotifier.forget(player.getUUID());
        PlaytimeTracker.INSTANCE.forget(player.getUUID());
        ClaimEntryTracker.INSTANCE.forget(player.getUUID());
        LongRangePlayerTracker.INSTANCE.stopTracking(player);
        ChunkTeamDataImpl data = mgr().getOrCreateData(player);
        if (data == null) {
            ClaimsModule.LOGGER.warn("Player {} logged out without a team", player.getGameProfile().getName());
            return;
        }
        data.forgetPlayerPosition(player.getUUID());
        data.setForceLoadMember(player.getUUID(), ClaimsWorldConfig.canPlayerOfflineForceload(player));
        ChunkTeamDataImpl personalData = mgr().getPersonalData(player.getUUID());
        if (personalData != null && personalData != data) {
            personalData.setForceLoadMember(player.getUUID(), ClaimsWorldConfig.canPlayerOfflineForceload(player));
            if (!personalData.canDoOfflineForceLoading()) {
                personalData.updateChunkTickets(false);
            }
        }
        mgr().clearForceLoadedCache();
        if (data.getTeam().getOnlineMembers().size() == 1 && !data.canDoOfflineForceLoading()) {
            // last member going offline: release tickets if the team can't force-load offline
            data.updateChunkTickets(false);
        }
    }

    private static void playerJoinedParty(PlayerJoinedPartyTeamEvent event) {
        if (!loaded()) {
            return;
        }
        ChunkTeamDataImpl personal = mgr().getOrCreateData(event.getPreviousTeam());
        ChunkTeamDataImpl party = mgr().getOrCreateData(event.getTeam());
        party.addMemberData(event.getPlayer(), personal);
        // members don't need trust; drop a leftover entry so the trust list stays accurate
        party.setTrust(event.getPlayer().getUUID(), event.getPlayer().getGameProfile().getName(), null);
        UUID joined = event.getPlayer().getUUID();
        for (ClaimRegion region : party.getRegions()) {
            if (region.getTrustLevel(joined) != null) {
                region.setTrust(joined, event.getPlayer().getGameProfile().getName(), null);
            }
        }
        party.updateLimits();
        // the party remembers who brought which claims, so they can be returned when the player leaves;
        // with personal claims (the default) they stay with the player instead
        if (ClaimsWorldConfig.MOVE_CLAIMS_ON_PARTY_JOIN.get() || !ClaimsWorldConfig.PERSONAL_CLAIMS_ENABLED.get()) {
            transferClaims(personal, party, new ArrayList<>(personal.getClaimedChunks()));
        } else {
            personal.updateLimits();
            party.updateLimits();
        }
        party.setForceLoadMember(event.getPlayer().getUUID(), ClaimsWorldConfig.canPlayerOfflineForceload(event.getPlayer()));
        PlayerVisibilityPayload.syncToLevel(event.getPlayer().level());
        party.syncChunksToPlayer(event.getPlayer());
        ClaimPanel.syncMode(event.getPlayer());
    }

    private static void playerLeftParty(PlayerLeftPartyTeamEvent event) {
        if (!loaded()) {
            return;
        }
        ChunkTeamDataImpl party = mgr().getOrCreateData(event.getTeam());
        TeamsAPI.api().getManager().getPlayerTeamForPlayerID(event.getPlayerId()).ifPresent(personalTeam -> {
            ChunkTeamDataImpl personal = mgr().getOrCreateData(personalTeam);
            if (event.getTeamDeleted()) {
                // the last member takes whatever the party still owns, then the party's data goes away
                transferClaims(party, personal, new ArrayList<>(party.getClaimedChunks()));
                mgr().deleteTeam(event.getTeam());
            } else {
                transferClaims(party, personal, new ArrayList<>(party.getOriginalClaims(event.getPlayerId())));
            }
            party.deleteMemberData(event.getPlayerId());
            party.updateLimits();
            ServerPlayer player = event.getPlayer();
            if (player != null) {
                PlayerVisibilityPayload.syncToLevel(player.level());
                SendGeneralDataPayload.send(personal, player);
            }
            personal.setPersonalClaimMode(false); // a new party starts in team mode
            if (player != null) {
                ClaimPanel.syncMode(player);
            }
        });
    }

    /** Moves claims between teams; claims beyond the receiver's limit are released instead. */
    private static void transferClaims(ChunkTeamDataImpl from, ChunkTeamDataImpl to, Collection<ClaimedChunkImpl> chunks) {
        transferClaims(from, to, chunks, true);
    }

    /** Moves claims between teams; with {@code respectLimit}, claims beyond the receiver's limit are released instead. */
    static void transferClaims(ChunkTeamDataImpl from, ChunkTeamDataImpl to, Collection<ClaimedChunkImpl> chunks, boolean respectLimit) {
        if (chunks.isEmpty()) {
            return;
        }
        MinecraftServer server = mgr().getMinecraftServer();
        CommandSourceStack source = server.createCommandSourceStack();
        from.clearClaimCaches();
        to.clearClaimCaches();
        long now = System.currentTimeMillis();
        int before = to.getClaimedChunks().size();
        int total = before;
        int moved = 0;
        int released = 0;
        Map<ResourceKey<Level>, List<ChunkSyncInfo>> movedSync = new HashMap<>();
        Map<ResourceKey<Level>, List<ChunkSyncInfo>> releasedSync = new HashMap<>();
        ClaimsModule.LOGGER.debug("Transferring {} chunks from {} to {}", chunks.size(), from.getTeam().getShortName(), to.getTeam().getShortName());
        for (ClaimedChunkImpl chunk : chunks) {
            ChunkDimPos pos = chunk.getPos();
            boolean wasForced = chunk.isForceLoaded();
            if (respectLimit && !to.getTeam().isServerTeam() && total >= to.getMaxClaimChunks()) {
                chunk.unclaim(source, false);
                releasedSync.computeIfAbsent(pos.dimension(), k -> new ArrayList<>()).add(ChunkSyncInfo.create(now, pos.x(), pos.z(), null));
                released++;
            } else {
                chunk.setTeamData(to);
                movedSync.computeIfAbsent(pos.dimension(), k -> new ArrayList<>()).add(ChunkSyncInfo.create(now, pos.x(), pos.z(), chunk));
                moved++;
                total++;
            }
            if (wasForced) {
                // tickets are keyed by team id: drop the old team's and re-add under the new one if still loaded
                ServerLevel level = server.getLevel(pos.dimension());
                if (level != null) {
                    ForceLoading.forceChunk(level, from.getTeamId(), pos.x(), pos.z(), false);
                    if (chunk.getTeamData() == to && chunk.isActuallyForceLoaded()) {
                        ForceLoading.forceChunk(level, to.getTeamId(), pos.x(), pos.z(), true);
                    }
                }
            }
        }
        from.clearClaimCaches();
        to.clearClaimCaches();
        mgr().clearForceLoadedCache();
        from.updateLimits();
        to.updateLimits();
        from.markDirty();
        to.markDirty();
        movedSync.forEach((dim, list) -> new SendManyChunksPayload(dim, to.getTeamId(), list).sendToAll(server, to));
        releasedSync.forEach((dim, list) -> NetworkHelper.sendToAll(server, new SendManyChunksPayload(dim, Util.NIL_UUID, list)));
        ClaimsModule.LOGGER.info("Moved {} chunks to {} ({} -> {}), released {} over the limit", moved, to.getTeam().getShortName(), before, before + moved, released);
    }

    private static void ownershipTransferred(PlayerTransferredTeamOwnershipEvent event) {
        if (loaded()) {
            mgr().getOrCreateData(event.getTeam()).updateLimits();
        }
    }

    private static void propertiesChanged(TeamPropertiesChangedEvent event) {
        if (!loaded()) {
            return;
        }
        ChunkTeamDataImpl data = mgr().getOrCreateData(event.getTeam());
        if (event.getPreviousProperties().get(ChunkProperties.LOCATION_MODE) != event.getTeam().getProperty(ChunkProperties.LOCATION_MODE)) {
            PlayerVisibilityPayload.syncToAll();
        }
        if (event.getPreviousProperties().get(ChunkProperties.CLAIM_VISIBILITY) != event.getTeam().getProperty(ChunkProperties.CLAIM_VISIBILITY)) {
            data.syncChunksToAll(mgr().getMinecraftServer());
        }
        data.clearFakePlayerNameCache();
    }

    private static void allianceChanged(TeamAllyEvent event) {
        if (!loaded()) {
            return;
        }
        ChunkTeamDataImpl data = mgr().getOrCreateData(event.getTeam());
        List<ServerPlayer> players = new ArrayList<>();
        event.getPlayers().forEach(profile -> {
            ServerPlayer p = mgr().getMinecraftServer().getPlayerList().getPlayer(profile.getId());
            if (p != null) {
                data.syncChunksToPlayer(p);
                players.add(p);
            }
        });
        PlayerVisibilityPayload.syncToPlayers(players);
    }

    // ---------------------------------------------------------------- protection

    private static boolean prevent(Entity actor, InteractionHand hand, BlockPos pos, Protection protection, Entity target) {
        return actor instanceof ServerPlayer && loaded() && mgr().shouldPreventInteraction(actor, hand, pos, protection, target);
    }

    private static void leftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (prevent(event.getEntity(), event.getHand(), event.getPos(), Protection.EDIT_BLOCK, null)) {
            event.setCanceled(true);
        }
    }

    private static void rightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || !loaded()) {
            return;
        }
        InteractionHand hand = event.getHand();
        BlockPos pos = event.getPos();
        boolean holdingBlock = sp.getItemInHand(hand).getItem() instanceof BlockItem;
        // a held block item also needs edit rights, since the click may place it
        if (mgr().shouldPreventInteraction(sp, hand, pos, Protection.INTERACT_BLOCK, null)
                || holdingBlock && mgr().shouldPreventInteraction(sp, hand, pos, Protection.EDIT_BLOCK, null)) {
            ClaimsUtils.forceHeldItemSync(sp, hand);
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
        }
    }

    private static void rightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || !loaded()) {
            return;
        }
        InteractionHand hand = event.getHand();
        ItemStack stack = event.getItemStack();
        boolean prevented = mgr().shouldPreventInteraction(sp, hand, BlockPos.containing(sp.getEyePosition(1F)), Protection.RIGHT_CLICK_ITEM, null);
        if (!prevented && stack.getItem() instanceof BucketItem) {
            // picking up or placing fluid in a claimed chunk
            boolean empty = stack.is(Items.BUCKET);
            HitResult hit = sp.pick(sp.blockInteractionRange(), 1F, empty);
            if (hit instanceof BlockHitResult bhr && hit.getType() == HitResult.Type.BLOCK) {
                prevented = mgr().shouldPreventInteraction(sp, hand, bhr.getBlockPos(), Protection.EDIT_FLUID, null);
            }
        }
        if (prevented) {
            ClaimsUtils.forceHeldItemSync(sp, hand);
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
        }
    }

    private static void interactEntity(PlayerInteractEvent.EntityInteract event) {
        if (prevent(event.getEntity(), event.getHand(), event.getTarget().blockPosition(), Protection.INTERACT_ENTITY, event.getTarget())) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
        }
    }

    /** Covers armor stands and other entities interacted with at a specific point. */
    private static void interactEntitySpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (prevent(event.getEntity(), event.getHand(), event.getEntity().blockPosition(), Protection.INTERACT_ENTITY, event.getTarget())) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
        }
    }

    /** Only non-living entities (frames, paintings, vehicles...) are protected from attacks; armor stands are not. */
    private static void attackEntity(AttackEntityEvent event) {
        Entity target = event.getTarget();
        if (!(target instanceof LivingEntity)
                && prevent(event.getEntity(), InteractionHand.MAIN_HAND, target.blockPosition(), Protection.ATTACK_NONLIVING_ENTITY, target)) {
            event.setCanceled(true);
        }
    }

    private static void blockBreak(BlockEvent.BreakEvent event) {
        if (prevent(event.getPlayer(), InteractionHand.MAIN_HAND, event.getPos(), Protection.EDIT_BLOCK, null)) {
            event.setCanceled(true);
        }
    }

    private static void blockPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && prevent(sp, InteractionHand.MAIN_HAND, event.getPos(), Protection.EDIT_BLOCK, null)) {
            ClaimsUtils.forceHeldItemSync(sp, InteractionHand.MAIN_HAND);
            event.setCanceled(true);
        }
    }

    private static void farmlandTrample(BlockEvent.FarmlandTrampleEvent event) {
        if (prevent(event.getEntity(), InteractionHand.MAIN_HAND, event.getPos(), Protection.EDIT_BLOCK, null)) {
            event.setCanceled(true);
        }
    }

    /** Lava setting things alight across a claim border. */
    private static void fluidPlaceBlock(BlockEvent.FluidPlaceBlockEvent event) {
        if (event.getNewState().getBlock() instanceof BaseFireBlock
                && ClaimBoundaryHelper.shouldPreventFireSpread(event.getLevel(), event.getLiquidPos(), event.getPos())) {
            event.setCanceled(true);
        }
    }

    private static void mobGriefing(EntityMobGriefingEvent event) {
        Entity entity = event.getEntity();
        if (entity.level().isClientSide() || !loaded() || !entity.getType().is(ClaimsTags.Entities.ENTITY_MOB_GRIEFING_BLACKLIST_TAG)) {
            return;
        }
        ClaimedChunkImpl chunk = mgr().getChunk(new ChunkDimPos(entity));
        if (chunk != null && !chunk.allowMobGriefing()) {
            event.setCanGrief(false);
        }
    }

    private static void explosionDetonate(ExplosionEvent.Detonate event) {
        Level level = event.getLevel();
        Explosion explosion = event.getExplosion();
        List<BlockPos> affected = event.getAffectedBlocks();
        if (level.isClientSide() || !loaded() || ClaimsWorldConfig.DISABLE_PROTECTION.get() || affected.isEmpty()) {
            return;
        }
        if (explosion.getDirectSourceEntity() == null && !ClaimsWorldConfig.PROTECT_UNKNOWN_EXPLOSIONS.get()) {
            return;
        }
        // TNT lit (or a crystal hit) by a player at war with the claim owner may damage that claim
        java.util.UUID warRaider = explosion.getIndirectSourceEntity() instanceof Player p ? p.getUUID() : null;
        // one claim lookup per chunk, keyed by packed chunk position (no per-block allocation)
        ClaimedChunkManagerImpl m = mgr();
        ResourceKey<Level> dim = level.dimension();
        Long2BooleanOpenHashMap allowed = new Long2BooleanOpenHashMap();
        affected.removeIf(pos -> {
            int cx = pos.getX() >> 4;
            int cz = pos.getZ() >> 4;
            long key = ChunkPos.asLong(cx, cz);
            if (allowed.containsKey(key)) {
                return !allowed.get(key);
            }
            ClaimedChunkImpl chunk = m.getChunk(new ChunkDimPos(dim, cx, cz));
            boolean ok = chunk == null || chunk.allowExplosions()
                    || warRaider != null && dev.penguteams.teams.data.PartyWars.canRaid(warRaider, chunk.getTeamData().getTeam());
            allowed.put(key, ok);
            return !ok;
        });
    }

    // ---------------------------------------------------------------- players

    /** Fires before login too, so everything is guarded. */
    private static void enteringSection(EntityEvent.EnteringSection event) {
        if (!event.didChunkChange() || !(event.getEntity() instanceof ServerPlayer player) || ClaimsUtils.isFake(player)
                || !TeamsAPI.api().isManagerLoaded() || !loaded()) {
            return;
        }
        int cx = event.getNewPos().x();
        int cz = event.getNewPos().z();
        TeamsAPI.api().getManager().getTeamForPlayerID(player.getUUID())
                .ifPresent(team -> mgr().getOrCreateData(team).checkForChunkChange(player, cx, cz));
    }

    /** Cloning (not the cancellable death event) is the reliable point to report where the player died. */
    private static void playerCloned(PlayerEvent.Clone event) {
        if (event.isWasDeath() && event.getEntity() instanceof ServerPlayer player) {
            player.getLastDeathLocation().ifPresent(loc -> {
                int deaths = player.getStats().getValue(Stats.CUSTOM.get(Stats.DEATHS));
                NetworkHelper.sendTo(player, new PlayerDeathPayload(loc, deaths));
            });
        }
    }

    private static void playerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LongRangePlayerTracker.INSTANCE.stopTracking(player);
            StageHelper.getInstance().getProvider().sync(player);
        }
    }
}
