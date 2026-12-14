package dev.penguteams.claims;

import dev.penguteams.PenguCommands;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import dev.penguteams.claims.api.ChunkProperties;
import dev.penguteams.claims.api.ChunkTeamData;
import dev.penguteams.claims.api.ClaimResult;
import dev.penguteams.claims.api.ClaimedChunk;
import dev.penguteams.claims.data.ChunkTeamDataImpl;
import dev.penguteams.claims.data.ClaimedChunkImpl;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.claims.net.AddWaypointPayload;
import dev.penguteams.claims.net.LoadedChunkViewPayload;
import dev.penguteams.claims.net.OpenClaimGuiPayload;
import dev.penguteams.claims.net.SendGeneralDataPayload;
import dev.penguteams.core.math.ChunkDimPos;
import dev.penguteams.core.math.MathUtils;
import dev.penguteams.core.net.NetworkHelper;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamsAPI;
import dev.penguteams.teams.data.TeamArgument;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ColorArgument;
import net.minecraft.commands.arguments.DimensionArgument;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.arguments.coordinates.ColumnPosArgument;
import net.minecraft.commands.arguments.coordinates.Coordinates;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** {@code /penguteams claims ...}; the trust commands and their top-level shortcuts are in {@link TrustCommands}. */
public final class ClaimsCommands {
    private static final SimpleCommandExceptionType NOT_LOADED = new SimpleCommandExceptionType(Component.literal("Claim data is not loaded"));

    private ClaimsCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> claims = Commands.literal("claims")
                .then(Commands.literal("claim")
                        .executes(ctx -> claim(ctx.getSource(), claimTeam(ctx.getSource()), 0))
                        .then(radiusArg().executes(ctx -> claim(ctx.getSource(), claimTeam(ctx.getSource()), radius(ctx)))))
                .then(Commands.literal("unclaim")
                        .executes(ctx -> unclaim(ctx.getSource(), selfTeam(ctx.getSource()), 0))
                        .then(radiusArg().executes(ctx -> unclaim(ctx.getSource(), selfTeam(ctx.getSource()), radius(ctx)))))
                .then(Commands.literal("load")
                        .executes(ctx -> load(ctx.getSource(), 0))
                        .then(radiusArg().executes(ctx -> load(ctx.getSource(), radius(ctx)))))
                .then(Commands.literal("unload")
                        .executes(ctx -> unload(ctx.getSource(), 0))
                        .then(radiusArg().executes(ctx -> unload(ctx.getSource(), radius(ctx)))))
                .then(Commands.literal("unclaim_all")
                        .executes(ctx -> unclaimAll(ctx.getSource(), selfTeam(ctx.getSource())))
                        .then(forTeam(ClaimsCommands::unclaimAll)))
                .then(Commands.literal("unload_all")
                        .executes(ctx -> unloadAll(ctx.getSource(), selfTeam(ctx.getSource())))
                        .then(forTeam(ClaimsCommands::unloadAll)))
                .then(Commands.literal("info")
                        .executes(ctx -> info(ctx.getSource(), new ChunkDimPos(ctx.getSource().getLevel(), BlockPos.containing(ctx.getSource().getPosition()))))
                        .then(Commands.argument("x", IntegerArgumentType.integer())
                                .then(Commands.argument("z", IntegerArgumentType.integer())
                                        .executes(ctx -> info(ctx.getSource(), new ChunkDimPos(ctx.getSource().getLevel().dimension(),
                                                IntegerArgumentType.getInteger(ctx, "x") >> 4, IntegerArgumentType.getInteger(ctx, "z") >> 4)))
                                        .then(dimArg()
                                                .executes(ctx -> info(ctx.getSource(), new ChunkDimPos(dim(ctx).dimension(),
                                                        IntegerArgumentType.getInteger(ctx, "x") >> 4, IntegerArgumentType.getInteger(ctx, "z") >> 4)))))))
                .then(Commands.literal("admin")
                        .requires(dev.penguteams.core.integration.permissions.CommandPerms.op())
                        .then(Commands.literal("bypass_protection")
                                .executes(ctx -> bypassProtection(ctx.getSource())))
                        .then(Commands.literal("extra_claim_chunks")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(Commands.literal("get")
                                                .executes(ctx -> getExtra(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"), false)))
                                        .then(Commands.literal("set")
                                                .then(Commands.argument("number", IntegerArgumentType.integer(0))
                                                        .executes(ctx -> setExtra(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"), IntegerArgumentType.getInteger(ctx, "number"), false, false))))
                                        .then(Commands.literal("add")
                                                .then(Commands.argument("number", IntegerArgumentType.integer())
                                                        .executes(ctx -> setExtra(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"), IntegerArgumentType.getInteger(ctx, "number"), true, false))))))
                        .then(Commands.literal("extra_force_load_chunks")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(Commands.literal("get")
                                                .executes(ctx -> getExtra(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"), true)))
                                        .then(Commands.literal("set")
                                                .then(Commands.argument("number", IntegerArgumentType.integer(0))
                                                        .executes(ctx -> setExtra(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"), IntegerArgumentType.getInteger(ctx, "number"), false, true))))
                                        .then(Commands.literal("add")
                                                .then(Commands.argument("number", IntegerArgumentType.integer())
                                                        .executes(ctx -> setExtra(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"), IntegerArgumentType.getInteger(ctx, "number"), true, true))))))
                        .then(Commands.literal("claim_as")
                                .then(Commands.argument("team", TeamArgument.create())
                                        .executes(ctx -> claim(ctx.getSource(), TeamArgument.get(ctx, "team"), 0))
                                        .then(radiusArg()
                                                .executes(ctx -> claim(ctx.getSource(), TeamArgument.get(ctx, "team"), radius(ctx)))
                                                .then(anchorArg()
                                                        .executes(ctx -> claim(ctx.getSource(), TeamArgument.get(ctx, "team"), radius(ctx), anchor(ctx), ctx.getSource().getLevel()))
                                                        .then(dimArg()
                                                                .executes(ctx -> claim(ctx.getSource(), TeamArgument.get(ctx, "team"), radius(ctx), anchor(ctx), dim(ctx))))))))
                        .then(Commands.literal("unclaim_as")
                                .then(Commands.argument("team", TeamArgument.create())
                                        .executes(ctx -> unclaim(ctx.getSource(), TeamArgument.get(ctx, "team"), 0))
                                        .then(radiusArg()
                                                .executes(ctx -> unclaim(ctx.getSource(), TeamArgument.get(ctx, "team"), radius(ctx)))
                                                .then(anchorArg()
                                                        .executes(ctx -> unclaim(ctx.getSource(), TeamArgument.get(ctx, "team"), radius(ctx), anchor(ctx), ctx.getSource().getLevel()))
                                                        .then(dimArg()
                                                                .executes(ctx -> unclaim(ctx.getSource(), TeamArgument.get(ctx, "team"), radius(ctx), anchor(ctx), dim(ctx))))))))
                        .then(Commands.literal("unclaim_everything")
                                .executes(ctx -> unclaimEverything(ctx.getSource())))
                        .then(Commands.literal("unclaim_dimension")
                                .executes(ctx -> unclaimDimension(ctx.getSource(), ctx.getSource().getLevel().dimension()))
                                .then(Commands.argument("dimension", DimensionArgument.dimension())
                                        .executes(ctx -> unclaimDimension(ctx.getSource(), DimensionArgument.getDimension(ctx, "dimension").dimension()))))
                        .then(Commands.literal("unload_everything")
                                .executes(ctx -> unloadEverything(ctx.getSource())))
                        .then(Commands.literal("view_loaded_chunks")
                                .executes(ctx -> viewLoadedChunks(ctx.getSource(), ctx.getSource().getLevel()))
                                .then(Commands.literal("reset")
                                        .executes(ctx -> resetLoadedChunks(ctx.getSource(), ctx.getSource().getLevel()))
                                        .then(Commands.argument("dimension", DimensionArgument.dimension())
                                                .executes(ctx -> resetLoadedChunks(ctx.getSource(), DimensionArgument.getDimension(ctx, "dimension")))))
                                .then(Commands.argument("dimension", DimensionArgument.dimension())
                                        .executes(ctx -> viewLoadedChunks(ctx.getSource(), DimensionArgument.getDimension(ctx, "dimension")))))
                        .then(Commands.literal("open_claim_gui_as")
                                .then(Commands.argument("team", TeamArgument.create())
                                        .executes(ClaimsCommands::openClaimGuiAs))))
                .then(Commands.literal("waypoint")
                        .then(Commands.literal("add")
                                .then(Commands.argument("name", StringArgumentType.string())
                                        .then(Commands.argument("position", BlockPosArgument.blockPos())
                                                .executes(ctx -> addWaypoint(ctx.getSource(), StringArgumentType.getString(ctx, "name"), ctx.getSource().getLevel(), BlockPosArgument.getBlockPos(ctx, "position"), null, false))
                                                .then(Commands.argument("dimension", DimensionArgument.dimension())
                                                        .executes(ctx -> addWaypoint(ctx.getSource(), StringArgumentType.getString(ctx, "name"), DimensionArgument.getDimension(ctx, "dimension"), BlockPosArgument.getBlockPos(ctx, "position"), null, false))
                                                        .then(Commands.argument("color", ColorArgument.color())
                                                                .executes(ctx -> addWaypoint(ctx.getSource(), StringArgumentType.getString(ctx, "name"), DimensionArgument.getDimension(ctx, "dimension"), BlockPosArgument.getBlockPos(ctx, "position"), ColorArgument.getColor(ctx, "color"), false))
                                                                .then(Commands.argument("gui", BoolArgumentType.bool())
                                                                        .executes(ctx -> addWaypoint(ctx.getSource(), StringArgumentType.getString(ctx, "name"), DimensionArgument.getDimension(ctx, "dimension"), BlockPosArgument.getBlockPos(ctx, "position"), ColorArgument.getColor(ctx, "color"), BoolArgumentType.getBool(ctx, "gui"))))))))));
        TrustCommands.addSubcommands(claims);
        PenguCommands.register(dispatcher, claims);
        TrustCommands.registerShortcuts(dispatcher);
    }

    // ---------------------------------------------------------------- helpers

    static ClaimedChunkManagerImpl mgr() throws CommandSyntaxException {
        ClaimedChunkManagerImpl m = ClaimedChunkManagerImpl.getInstance();
        if (m == null) {
            throw NOT_LOADED.create();
        }
        return m;
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Integer> radiusArg() {
        return Commands.argument("radius_in_blocks", IntegerArgumentType.integer(0, 512));
    }

    private static int radius(CommandContext<CommandSourceStack> ctx) {
        return IntegerArgumentType.getInteger(ctx, "radius_in_blocks");
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Coordinates> anchorArg() {
        return Commands.argument("anchor", ColumnPosArgument.columnPos());
    }

    private static ColumnPos anchor(CommandContext<CommandSourceStack> ctx) {
        return ColumnPosArgument.getColumnPos(ctx, "anchor");
    }

    private static RequiredArgumentBuilder<CommandSourceStack, ResourceLocation> dimArg() {
        return Commands.argument("dimension", DimensionArgument.dimension());
    }

    private static ServerLevel dim(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return DimensionArgument.getDimension(ctx, "dimension");
    }

    interface TeamCommand {
        int run(CommandSourceStack source, Team team) throws CommandSyntaxException;
    }

    static RequiredArgumentBuilder<CommandSourceStack, ?> forTeam(TeamCommand cmd) {
        return Commands.argument("team", TeamArgument.create())
                .requires(dev.penguteams.core.integration.permissions.CommandPerms.op())
                .executes(ctx -> cmd.run(ctx.getSource(), TeamArgument.get(ctx, "team")));
    }

    private static ColumnPos toColumn(Vec3 pos) {
        BlockPos bp = BlockPos.containing(pos);
        return new ColumnPos(bp.getX(), bp.getZ());
    }

    static Team selfTeam(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        return TeamsAPI.api().getManager().getTeamForPlayer(player).orElseThrow(() -> TeamArgument.TEAM_NOT_FOUND.create(player.getUUID()));
    }

    /** The team new claims of the player go to (their personal team in personal claim mode). */
    static Team claimTeam(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ChunkTeamDataImpl data = mgr().getClaimingData(player);
        return data != null ? data.getTeam() : selfTeam(source);
    }

    /** For the player's own unclaim / load / unload: chunks they own personally are handled by their personal team. */
    private static ChunkTeamDataImpl own(CommandSourceStack source, ChunkTeamDataImpl data, ChunkDimPos pos) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayer();
        return player == null || !data.getTeam().equals(selfTeam(source)) ? data : mgr().getOwnDataFor(player, pos, data);
    }

    private interface ChunkCallback {
        void accept(ChunkTeamDataImpl data, ChunkDimPos pos) throws CommandSyntaxException;
    }

    /** All chunks within the radius (blocks, rounded down to chunks) around the anchor, nearest first. */
    private static void forEachChunk(Team team, Level level, ColumnPos anchor, int radiusBlocks, ChunkCallback callback) throws CommandSyntaxException {
        ChunkTeamDataImpl data = mgr().getOrCreateData(team);
        ResourceKey<Level> dimension = level.dimension();
        int cx = anchor.x() >> 4;
        int cz = anchor.z() >> 4;
        int r = radiusBlocks >> 4;
        List<ChunkDimPos> list = new ArrayList<>();
        for (int dz = -r; dz <= r; dz++) {
            for (int dx = -r; dx <= r; dx++) {
                list.add(new ChunkDimPos(dimension, cx + dx, cz + dz));
            }
        }
        list.sort(Comparator.comparingDouble(p -> MathUtils.distSq(cx, cz, p.x(), p.z())));
        for (ChunkDimPos pos : list) {
            callback.accept(data, pos);
        }
    }

    private static void forEachOwnChunk(CommandSourceStack source, int radiusBlocks, ChunkCallback callback) throws CommandSyntaxException {
        forEachChunk(selfTeam(source), source.getLevel(), toColumn(source.getPosition()), radiusBlocks, callback);
    }

    // ---------------------------------------------------------------- claim / load
    // Unclaim / load / unload pass adminOverride = true: an op (level 2) running them can
    // affect chunks owned by other teams; for everyone else the ownership check still applies.

    static int claim(CommandSourceStack source, Team team, int r) throws CommandSyntaxException {
        return claim(source, team, r, toColumn(source.getPosition()), source.getLevel());
    }

    private static int claim(CommandSourceStack source, Team team, int r, ColumnPos anchor, Level level) throws CommandSyntaxException {
        int[] count = {0};
        ClaimResult[] problem = {null};
        forEachChunk(team, level, anchor, r, (data, pos) -> {
            ClaimResult res = data.claim(source, pos, false);
            if (res.isSuccess()) {
                count[0]++;
            } else {
                problem[0] = res;
            }
        });
        if (reportSingleChunkProblem(source, r, count[0], problem[0])) {
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("penguteams.claims.commands.claimed", count[0]), false);
        ClaimsModule.LOGGER.info("{} claimed {} chunks around {} for team {}", source.getTextName(), count[0],
                new ChunkDimPos(level.dimension(), anchor.x() >> 4, anchor.z() >> 4), team.getShortName());
        return count[0];
    }

    static int unclaim(CommandSourceStack source, Team team, int r) throws CommandSyntaxException {
        return unclaim(source, team, r, toColumn(source.getPosition()), source.getLevel());
    }

    private static int unclaim(CommandSourceStack source, Team team, int r, ColumnPos anchor, Level level) throws CommandSyntaxException {
        int[] count = {0};
        ClaimResult[] problem = {null};
        forEachChunk(team, level, anchor, r, (data, pos) -> {
            ClaimResult res = own(source, data, pos).unclaim(source, pos, false, true);
            if (res.isSuccess()) {
                count[0]++;
            } else {
                problem[0] = res;
            }
        });
        if (reportSingleChunkProblem(source, r, count[0], problem[0])) {
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("penguteams.claims.commands.unclaimed", count[0]), false);
        ClaimsModule.LOGGER.info("{} unclaimed {} chunks around {} for team {}", source.getTextName(), count[0],
                new ChunkDimPos(level.dimension(), anchor.x() >> 4, anchor.z() >> 4), team.getShortName());
        return count[0];
    }

    /** A failed single-chunk request reports why (limit reached, already claimed...) instead of "0 chunks". */
    private static boolean reportSingleChunkProblem(CommandSourceStack source, int radiusBlocks, int changed, ClaimResult problem) {
        if (changed == 0 && problem != null && radiusBlocks >> 4 == 0) {
            source.sendFailure(problem.getMessage());
            return true;
        }
        return false;
    }

    private static int load(CommandSourceStack source, int r) throws CommandSyntaxException {
        int[] count = {0};
        forEachOwnChunk(source, r, (data, pos) -> {
            if (own(source, data, pos).forceLoad(source, pos, false, true).isSuccess()) {
                count[0]++;
            }
        });
        source.sendSuccess(() -> Component.translatable("penguteams.claims.commands.force_loaded", count[0]), false);
        ClaimsModule.LOGGER.info("{} force-loaded {} chunks at {}", source.getTextName(), count[0], new ChunkDimPos(source.getPlayerOrException()));
        return count[0];
    }

    private static int unload(CommandSourceStack source, int r) throws CommandSyntaxException {
        int[] count = {0};
        forEachOwnChunk(source, r, (data, pos) -> {
            if (own(source, data, pos).unForceLoad(source, pos, false, true).isSuccess()) {
                count[0]++;
            }
        });
        source.sendSuccess(() -> Component.translatable("penguteams.claims.command.unloaded", count[0]), false);
        ClaimsModule.LOGGER.info("{} un-force-loaded {} chunks at {}", source.getTextName(), count[0], new ChunkDimPos(source.getPlayerOrException()));
        return count[0];
    }

    static int unclaimAll(CommandSourceStack source, Team team) throws CommandSyntaxException {
        ChunkTeamDataImpl data = mgr().getOrCreateData(team);
        int n = 0;
        for (ClaimedChunkImpl c : new ArrayList<>(data.getClaimedChunks())) {
            if (data.unclaim(source, c.getPos(), false, true).isSuccess()) {
                n++;
            }
        }
        data.markDirty();
        int total = n;
        source.sendSuccess(() -> Component.translatable("penguteams.claims.commands.unclaimed", total), true);
        return Command.SINGLE_SUCCESS;
    }

    private static int unloadAll(CommandSourceStack source, Team team) throws CommandSyntaxException {
        ChunkTeamDataImpl data = mgr().getOrCreateData(team);
        int n = 0;
        for (ClaimedChunkImpl c : new ArrayList<>(data.getClaimedChunks())) {
            if (data.unForceLoad(source, c.getPos(), false, true).isSuccess()) {
                n++;
            }
        }
        data.markDirty();
        int total = n;
        source.sendSuccess(() -> Component.translatable("penguteams.claims.command.unloaded", total), true);
        return Command.SINGLE_SUCCESS;
    }

    // ---------------------------------------------------------------- info

    private static int info(CommandSourceStack source, ChunkDimPos pos) throws CommandSyntaxException {
        ClaimedChunk chunk = mgr().getChunk(pos);
        // ops and players always see the details
        boolean canKnow = dev.penguteams.core.integration.permissions.CommandPerms.isAdmin(source) || source.isPlayer()
                || chunk != null && chunk.getTeamData().canPlayerUse(source.getPlayerOrException(), ChunkProperties.CLAIM_VISIBILITY);
        if (!canKnow) {
            source.sendSuccess(() -> Component.translatable("penguteams.claims.commands.cant_determined"), false);
            return Command.SINGLE_SUCCESS;
        }
        if (chunk == null) {
            source.sendSuccess(() -> Component.translatable("penguteams.claims.commands.not_claimed"), false);
            return Command.SINGLE_SUCCESS;
        }
        source.sendSuccess(() -> {
            Team team = chunk.getTeamData().getTeam();
            String owner = team.getColoredName().getString() + " / " + team.getId().toString().replace("-", "");
            String location = pos.dimension().location() + " [" + pos.x() + ", " + pos.z() + "]";
            return Component.translatable("penguteams.claims.commands.location", location)
                    .append("\n")
                    .append(Component.translatable("penguteams.claims.commands.owner").append(owner))
                    .append("\n")
                    .append(Component.translatable("penguteams.claims.commands.is_force_loaded", String.valueOf(chunk.isForceLoaded())))
                    .append(chunk instanceof ClaimedChunkImpl impl && impl.getRegion() != null
                            ? Component.literal("\n").append(Component.translatable("penguteams.claims.region.info.header",
                                    impl.getRegion().getDisplayComponent(), impl.getRegion().getId()))
                            : Component.empty());
        }, true);
        return Command.SINGLE_SUCCESS;
    }

    // ---------------------------------------------------------------- admin

    static int bypassProtection(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ClaimedChunkManagerImpl m = mgr();
        boolean now = !m.getBypassProtection(player.getUUID());
        m.setBypassProtection(player.getUUID(), now);
        source.sendSuccess(() -> Component.translatable("penguteams.claims.command.bypass_protection_" + (now ? "enabled" : "disabled")), true);
        return Command.SINGLE_SUCCESS;
    }

    private static int getExtra(CommandSourceStack source, ServerPlayer player, boolean forceLoads) throws CommandSyntaxException {
        ChunkTeamData personal = mgr().getPersonalData(player.getUUID());
        if (personal == null) {
            source.sendFailure(Component.translatable("penguteams.claims.commands.no_personal_info", player.getDisplayName()));
            return 0;
        }
        int value = forceLoads ? personal.getExtraForceLoadChunks() : personal.getExtraClaimChunks();
        String key = forceLoads ? "penguteams.claims.command.extra_forceload_chunks" : "penguteams.claims.command.extra_chunks_claimed";
        source.sendSuccess(() -> Component.translatable(key, player.getDisplayName(), value), true);
        return value;
    }

    /** Extras are always stored on the player's personal team, even while in a party. */
    private static int setExtra(CommandSourceStack source, ServerPlayer player, int number, boolean adding, boolean forceLoads) throws CommandSyntaxException {
        ClaimedChunkManagerImpl m = mgr();
        ChunkTeamDataImpl personal = m.getPersonalData(player.getUUID());
        if (personal == null) {
            source.sendFailure(Component.translatable("penguteams.claims.commands.no_personal_info", player.getDisplayName()));
            return 0;
        }
        int value;
        if (forceLoads) {
            value = Math.max(0, number + (adding ? personal.getExtraForceLoadChunks() : 0));
            personal.setExtraForceLoadChunks(value);
        } else {
            value = Math.max(0, number + (adding ? personal.getExtraClaimChunks() : 0));
            personal.setExtraClaimChunks(value);
        }
        personal.markDirty();
        ChunkTeamDataImpl teamData = m.getOrCreateData(player);
        if (teamData != null) {
            teamData.updateLimits();
            SendGeneralDataPayload.send(teamData, player);
        }
        String key = forceLoads ? "penguteams.claims.command.set_extra_forceload_chunks" : "penguteams.claims.command.set_extra_chunks_claimed";
        source.sendSuccess(() -> Component.translatable(key, value, player.getDisplayName()), true);
        return value;
    }

    public static int unclaimEverything(CommandSourceStack source) throws CommandSyntaxException {
        int n = 0;
        for (ClaimedChunkImpl c : new ArrayList<>(mgr().getAllClaimedChunks())) {
            c.getTeamData().unclaim(source, c.getPos(), false, true);
            n++;
        }
        int total = n;
        source.sendSuccess(() -> Component.translatable("penguteams.claims.commands.unclaimed", total), true);
        return Command.SINGLE_SUCCESS;
    }

    public static int unclaimDimension(CommandSourceStack source, ResourceKey<Level> dimension) throws CommandSyntaxException {
        int n = 0;
        for (ClaimedChunkImpl c : new ArrayList<>(mgr().getAllClaimedChunks())) {
            if (c.getPos().dimension().equals(dimension)) {
                c.getTeamData().unclaim(source, c.getPos(), false, true);
                n++;
            }
        }
        int total = n;
        source.sendSuccess(() -> Component.translatable("penguteams.claims.commands.unclaimed", total), true);
        return Command.SINGLE_SUCCESS;
    }

    public static int unloadEverything(CommandSourceStack source) throws CommandSyntaxException {
        int unloaded = 0;
        int total = 0;
        for (ClaimedChunkImpl c : new ArrayList<>(mgr().getAllClaimedChunks())) {
            if (c.isForceLoaded()) {
                c.getTeamData().unForceLoad(source, c.getPos(), false, true);
                unloaded++;
            }
            total++;
        }
        int u = unloaded;
        int t = total;
        source.sendSuccess(() -> Component.translatable("penguteams.claims.commands.unloaded", u, t), true);
        return Command.SINGLE_SUCCESS;
    }

    private static int viewLoadedChunks(CommandSourceStack source, ServerLevel level) throws CommandSyntaxException {
        Long2IntOpenHashMap chunks = new Long2IntOpenHashMap();
        for (ChunkHolder holder : level.getChunkSource().chunkMap.updatingChunkMap.values()) {
            chunks.put(holder.getPos().toLong(), LoadedChunkViewPayload.LOADED);
        }
        for (long pos : mgr().getForceLoadedChunks(level.dimension()).keySet()) {
            if (chunks.get(pos) == LoadedChunkViewPayload.LOADED) {
                chunks.put(pos, LoadedChunkViewPayload.FORCE_LOADED);
            }
        }
        for (long pos : level.getForcedChunks()) {
            if (chunks.get(pos) == LoadedChunkViewPayload.LOADED) {
                chunks.put(pos, LoadedChunkViewPayload.FORCE_LOADED);
            }
        }
        source.sendSuccess(() -> Component.translatable("penguteams.claims.command.view_loaded", chunks.size()), false);
        NetworkHelper.sendTo(source.getPlayerOrException(), new LoadedChunkViewPayload(level.dimension(), chunks));
        return Command.SINGLE_SUCCESS;
    }

    private static int resetLoadedChunks(CommandSourceStack source, ServerLevel level) throws CommandSyntaxException {
        NetworkHelper.sendTo(source.getPlayerOrException(), new LoadedChunkViewPayload(level.dimension(), new Long2IntOpenHashMap()));
        return Command.SINGLE_SUCCESS;
    }

    private static int openClaimGuiAs(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Team team = TeamArgument.get(ctx, "team");
        NetworkHelper.sendTo(ctx.getSource().getPlayerOrException(), new OpenClaimGuiPayload(team.getTeamId()));
        return Command.SINGLE_SUCCESS;
    }

    // ---------------------------------------------------------------- waypoints

    private static int addWaypoint(CommandSourceStack source, String name, ServerLevel level, BlockPos pos, ChatFormatting color, boolean gui) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ChatFormatting c = color;
        if (c == null) {
            ChatFormatting[] all = ChatFormatting.values();
            c = all[player.getRandom().nextInt(all.length)];
        }
        Integer rgb = c.getColor();
        if (rgb != null) {
            NetworkHelper.sendTo(player, new AddWaypointPayload(name, GlobalPos.of(level.dimension(), pos), rgb, gui));
            source.sendSuccess(() -> Component.translatable("penguteams.claims.command.waypoint_added", name), true);
        }
        return Command.SINGLE_SUCCESS;
    }
}
