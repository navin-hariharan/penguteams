package dev.penguteams.claims.client.map;

import dev.penguteams.claims.client.ClaimsClientConfig;
import dev.penguteams.claims.client.ClientTeams;
import dev.penguteams.claims.client.map.color.BlockColor;
import dev.penguteams.claims.client.map.color.BlockColors;
import dev.penguteams.claims.client.map.color.ColorUtils;
import dev.penguteams.claims.client.map.color.CustomBlockColor;
import dev.penguteams.claims.net.LoadedChunkViewPayload;
import dev.penguteams.claims.util.HeightUtils;
import dev.penguteams.core.math.XZ;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.property.TeamProperties;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.Random;
import java.util.UUID;

/** Renders a region's raw data into its RGBA map image according to the appearance settings. Map thread. */
public final class RenderMapImageTask implements MapTask {
    private static volatile boolean alwaysRenderClaims;

    private static final int WEAK_TINT = 0xFFB400;
    private static final int STRONG_TINT = 0xFF0000;

    private final MapRegion region;

    public RenderMapImageTask(MapRegion region) {
        this.region = region;
    }

    /** The claim screen shows claims regardless of the "claims on map" settings. */
    public static void setAlwaysRenderChunksOnMap(boolean value) {
        alwaysRenderClaims = value;
    }

    private static int effectiveHeight(MapMode mode, int waterFactor, short wlb, short height) {
        if (MapRegionData.hasWater(wlb) && mode != MapMode.TOPOGRAPHY) {
            if (waterFactor == 0) {
                return 62;
            }
            return Math.floorDiv(height, waterFactor) * waterFactor + waterFactor - 1;
        }
        return height;
    }

    /** Copies a colour layer into a grid padded with {@code blend} pixels taken from the neighbouring regions. */
    private int[][] padded(int blend, MapRegionData data, ColorsFromRegion layer) {
        int size = 512 + blend * 2;
        int[][] grid = new int[size][size];
        int[] own = layer.getColors(data);
        for (int z = 0; z < 512; z++) {
            for (int x = 0; x < 512; x++) {
                grid[x + blend][z + blend] = own[x + z * 512];
            }
        }
        if (blend == 0) {
            return grid;
        }
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                int[] other = region.dimension.getColors(region.pos.x() + dx, region.pos.z() + dz, layer);
                if (other == null) {
                    continue;
                }
                int x0 = dx < 0 ? 0 : dx > 0 ? 512 + blend : blend;
                int z0 = dz < 0 ? 0 : dz > 0 ? 512 + blend : blend;
                int w = dx == 0 ? 512 : blend;
                int h = dz == 0 ? 512 : blend;
                int sx = dx < 0 ? 512 - blend : 0;
                int sz = dz < 0 ? 512 - blend : 0;
                for (int z = 0; z < h; z++) {
                    for (int x = 0; x < w; x++) {
                        grid[x0 + x][z0 + z] = other[(sx + x) + (sz + z) * 512];
                    }
                }
            }
        }
        return grid;
    }

    @Nullable
    private MapChunk neighbour(MapChunk c, int dx, int dz) {
        XZ p = c.getActualPos().offset(dx, dz);
        XZ rp = XZ.regionFromChunk(p.x(), p.z());
        MapRegion r = rp.equals(region.pos) ? region : region.dimension.getRegions().get(rp);
        if (r == null) {
            return null;
        }
        if (r != region) {
            r.getDataBlocking();
        }
        return r.getMapChunk(XZ.of(p.x() & 31, p.z() & 31));
    }

    private boolean connects(MapChunk c, int dx, int dz) {
        MapChunk n = neighbour(c, dx, dz);
        Team a = c.getTeam().orElse(null);
        Team b = n == null ? null : n.getTeam().orElse(null);
        return a == null ? b == null : b != null && a.getTeamId().equals(b.getTeamId());
    }

    @Override
    public void runMapTask() {
        try {
            render();
        } finally {
            region.afterImageRenderTask();
        }
    }

    private void render() {
        MapManager manager = region.dimension.getManager();
        if (manager.isInvalid()) {
            return;
        }
        MapRegionData data = region.getDataBlocking();

        MapMode mode = ClaimsClientConfig.MAP_MODE.get();
        BiomeBlendMode blend = ClaimsClientConfig.BIOME_BLEND.get();
        int waterFactor = ClaimsClientConfig.WATER_HEIGHT_FACTOR.get();
        float noise = ClaimsClientConfig.NOISE.get().floatValue();
        float shadows = ClaimsClientConfig.SHADOWS.get().floatValue();
        float saturation = ClaimsClientConfig.SATURATION.get().floatValue();
        float foliageDark = ClaimsClientConfig.FOLIAGE_DARKNESS.get() / 255F;
        float grassDark = ClaimsClientConfig.GRASS_DARKNESS.get() / 255F;
        float waterVis = ClaimsClientConfig.WATER_VISIBILITY.get() / 255F;
        boolean reduced = ClaimsClientConfig.REDUCED_COLOR_PALETTE.get();
        boolean grid = ClaimsClientConfig.CHUNK_GRID.get();
        boolean ownClaims = ClaimsClientConfig.OWN_CLAIMED_CHUNKS_ON_MAP.get();
        boolean otherClaims = ClaimsClientConfig.CLAIMED_CHUNKS_ON_MAP.get();
        UUID selfTeam = ClientTeams.selfTeamId();

        ClientLevel level = Minecraft.getInstance().level;
        int minY = -64, maxY = 320;
        if (level != null && level.dimension().equals(region.dimension.dimension)) {
            minY = level.getMinBuildHeight();
            maxY = level.getMaxBuildHeight();
        }

        // edge rows of the west / north neighbours, for shading the first column / row
        short[] heightW = new short[512], wlbW = new short[512], heightN = new short[512], wlbN = new short[512];
        MapRegion west = region.dimension.getRegions().get(region.pos.offset(-1, 0));
        MapRegionData westData = west == null ? data : west.getDataBlocking();
        int westCol = west == null ? 0 : 511;
        for (int i = 0; i < 512; i++) {
            heightW[i] = westData.height[westCol + i * 512];
            wlbW[i] = westData.waterLightAndBiome[westCol + i * 512];
        }
        MapRegion north = region.dimension.getRegions().get(region.pos.offset(0, -1));
        MapRegionData northData = north == null ? data : north.getDataBlocking();
        int northRow = north == null ? 0 : 511 * 512;
        System.arraycopy(northData.height, northRow, heightN, 0, 512);
        System.arraycopy(northData.waterLightAndBiome, northRow, wlbN, 0, 512);

        int[][] foliage = null, grass = null, water = null;
        float[] hsb = new float[3];
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        String dimId = region.dimension.dimension.location().toString();
        for (int cz = 0; cz < 32; cz++) {
            for (int cx = 0; cx < 32; cx++) {
                int loaded = region.dimension.getLoadedView(region, cx, cz);
                MapChunk c = region.getMapChunk(XZ.of(cx, cz));
                Random random = new Random(region.pos.toLong() * 31L + (cx | (long) cz << 5));

                int claimRgb = -1;
                boolean edgeN = false, edgeS = false, edgeW = false, edgeE = false;
                Team team = c == null ? null : c.getTeam().orElse(null);
                if (team != null && c.getClaimedDate().isPresent()) {
                    boolean own = team.getTeamId().equals(selfTeam);
                    if (alwaysRenderClaims || (own ? ownClaims : otherClaims)) {
                        int ownRgb = dev.penguteams.claims.client.ClaimMapInfoCache.colorAt(team.getTeamId(), dimId,
                                net.minecraft.world.level.ChunkPos.asLong(region.pos.x() * 32 + cx, region.pos.z() * 32 + cz));
                        claimRgb = ownRgb >= 0 ? ownRgb : team.getProperty(TeamProperties.COLOR).rgb() & 0xFFFFFF;
                        edgeN = !connects(c, 0, -1);
                        edgeS = !connects(c, 0, 1);
                        edgeW = !connects(c, -1, 0);
                        edgeE = !connects(c, 1, 0);
                    }
                }
                boolean scanned = c != null && c.getModified() > 0L;

                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        int ax = cx * 16 + x;
                        int az = cz * 16 + z;
                        int index = ax + az * 512;
                        boolean checker = ax % 4 == (az % 2 == 0 ? 0 : 2);

                        if (!scanned) {
                            int rgb = -1;
                            if (claimRgb != -1) {
                                rgb = ColorUtils.tint(0x000000, claimRgb, (edgeN && z == 0) || (edgeS && z == 15) || (edgeW && x == 0) || (edgeE && x == 15) ? 1F : 100 / 255F);
                            }
                            if (loaded == LoadedChunkViewPayload.LOADED) {
                                rgb = ColorUtils.tint(rgb == -1 ? 0 : rgb, WEAK_TINT, checker ? 100 / 255F : 20 / 255F);
                            } else if (loaded == LoadedChunkViewPayload.FORCE_LOADED) {
                                rgb = ColorUtils.tint(rgb == -1 ? 0 : rgb, STRONG_TINT, checker ? 140 / 255F : 60 / 255F);
                            }
                            region.setImagePixel(ax, az, rgb == -1 ? 0 : ColorUtils.convertToNative(0xFF000000 | rgb));
                            continue;
                        }

                        short wlb = data.waterLightAndBiome[index];
                        short rawHeight = data.height[index];
                        boolean hasWater = MapRegionData.hasWater(wlb);
                        int light = MapRegionData.light(wlb);
                        int by = effectiveHeight(mode, waterFactor, wlb, rawHeight);
                        int blockIndex = data.getBlockIndex(index);
                        int col;

                        if (claimRgb != -1 && mode != MapMode.TOPOGRAPHY && mode != MapMode.BLOCKS && mode != MapMode.LIGHT_SOURCES
                                && ((edgeN && z == 0) || (edgeS && z == 15) || (edgeW && x == 0) || (edgeE && x == 15))) {
                            region.setImagePixel(ax, az, ColorUtils.convertToNative(0xFF000000 | claimRgb));
                            continue;
                        }

                        if (mode == MapMode.TOPOGRAPHY) {
                            col = ColorUtils.topography(rawHeight == HeightUtils.UNKNOWN ? minY : rawHeight, minY, maxY, hasWater);
                        } else if (mode == MapMode.BLOCKS) {
                            col = blockIndex & 0xFFFFFF;
                        } else if (mode == MapMode.LIGHT_SOURCES) {
                            col = ColorUtils.lightSource(light);
                        } else {
                            BlockColor bc = manager.getBlockColor(blockIndex);
                            if (bc instanceof CustomBlockColor custom) {
                                col = custom.rgb();
                            } else if (bc == BlockColors.FOLIAGE) {
                                if (foliage == null) {
                                    foliage = padded(blend.getBlendRadius(), data, ColorsFromRegion.FOLIAGE);
                                }
                                col = ColorUtils.tint(blend.blend(foliage, ax, az), 0, foliageDark);
                            } else if (bc == BlockColors.GRASS) {
                                if (grass == null) {
                                    grass = padded(blend.getBlendRadius(), data, ColorsFromRegion.GRASS);
                                }
                                col = ColorUtils.tint(blend.blend(grass, ax, az), 0, grassDark);
                            } else if (level != null) {
                                pos.set(region.pos.x() * 512 + ax, by, region.pos.z() * 512 + az);
                                col = bc.getBlockColor(level, pos).rgb() & 0xFFFFFF;
                            } else {
                                col = 0;
                            }
                            if (mode == MapMode.NIGHT) {
                                col = ColorUtils.tint(col, ColorUtils.nightTint(light), 230 / 255F);
                            }
                            if (hasWater) {
                                if (water == null) {
                                    water = padded(blend.getBlendRadius(), data, ColorsFromRegion.WATER);
                                }
                                col = ColorUtils.tint(col, blend.blend(water, ax, az), waterVis);
                            }
                            if (reduced) {
                                col = ColorUtils.reduce(col);
                            }
                        }

                        if (saturation < 1F) {
                            col = ColorUtils.desaturate(col, saturation, hsb);
                        }

                        float brightness = 0F;
                        if (shadows > 0F) {
                            int hn = az == 0 ? effectiveHeight(mode, waterFactor, wlbN[ax], heightN[ax])
                                    : effectiveHeight(mode, waterFactor, data.waterLightAndBiome[index - 512], data.height[index - 512]);
                            int hw = ax == 0 ? effectiveHeight(mode, waterFactor, wlbW[az], heightW[az])
                                    : effectiveHeight(mode, waterFactor, data.waterLightAndBiome[index - 1], data.height[index - 1]);
                            float s = shadows * (hasWater ? 0.6F : 1F);
                            if (by > hn || by > hw) {
                                brightness += s;
                            }
                            if (by < hn || by < hw) {
                                brightness -= s;
                            }
                        }
                        if (noise > 0F) {
                            brightness += random.nextFloat() * noise - noise / 2F;
                        }
                        if (brightness != 0F) {
                            col = ColorUtils.addBrightness(col, brightness);
                        }
                        if (grid && (x == 0 || z == 0)) {
                            col = ColorUtils.tint(col, MapRegion.GRID_COLOR.rgb(), MapRegion.GRID_COLOR.alphai() / 255F);
                        }
                        if (loaded == 0 && claimRgb != -1) {
                            col = ColorUtils.tint(col, claimRgb, 100 / 255F);
                        } else if (loaded == LoadedChunkViewPayload.LOADED) {
                            col = ColorUtils.tint(col, WEAK_TINT, checker ? 100 / 255F : 20 / 255F);
                        } else if (loaded == LoadedChunkViewPayload.FORCE_LOADED) {
                            col = ColorUtils.tint(col, STRONG_TINT, checker ? 140 / 255F : 60 / 255F);
                        }
                        region.setImagePixel(ax, az, ColorUtils.convertToNative(0xFF000000 | col));
                    }
                }
            }
        }
    }

    @Override
    public String toString() {
        return "RenderMapImageTask[" + region.pos + "]";
    }
}
