package dev.penguteams.claims.client.map.color;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.MapColor;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Works out a block's map colour from the client's own assets: the top face of its block model (or its particle
 * sprite) is averaged, and if that face is tinted the block colour handler is probed with a fake level whose biome
 * tints are sentinel values. A biome grass / foliage tint maps to the blended {@link BlockColors#GRASS} /
 * {@link BlockColors#FOLIAGE} layers; a constant tint is multiplied into the texture average. Falls back to the
 * block's vanilla map colour.
 */
final class DerivedBlockColors {
    private static final int GRASS_SENTINEL = 0x0A0B0C;
    private static final int FOLIAGE_SENTINEL = 0x0D0E0F;
    private static final int WATER_SENTINEL = 0x101112;
    private static final int DEFAULT_WATER = 0x3F76E4;

    private DerivedBlockColors() {
    }

    static BlockColor derive(Block block) {
        BlockState state = block.defaultBlockState();
        try {
            Minecraft mc = Minecraft.getInstance();
            BakedModel model = mc.getBlockRenderer().getBlockModelShaper().getBlockModel(state);
            TextureAtlasSprite sprite = null;
            int tintIndex = -1;
            List<BakedQuad> quads = model.getQuads(state, Direction.UP, RandomSource.create(42L));
            if (quads.isEmpty()) {
                quads = model.getQuads(state, null, RandomSource.create(42L));
                BakedQuad best = null;
                for (BakedQuad q : quads) {
                    if (q.getDirection() == Direction.UP) {
                        best = q;
                        break;
                    }
                }
                quads = best == null ? List.of() : List.of(best);
            }
            if (!quads.isEmpty()) {
                BakedQuad q = quads.get(0);
                sprite = q.getSprite();
                tintIndex = q.getTintIndex();
            }
            if (sprite == null || isMissing(sprite)) {
                sprite = model.getParticleIcon();
            }
            int average = sprite == null || isMissing(sprite) ? -1 : averageColor(sprite.contents());
            if (tintIndex >= 0 || average == -1) {
                int tint = probeTint(mc, state, Math.max(tintIndex, 0));
                if (tint != -1) {
                    tint &= 0xFFFFFF; // some handlers set the alpha byte
                }
                if (tint == GRASS_SENTINEL) {
                    return BlockColors.GRASS;
                } else if (tint == FOLIAGE_SENTINEL) {
                    return BlockColors.FOLIAGE;
                } else if (tint == WATER_SENTINEL) {
                    tint = DEFAULT_WATER;
                }
                if (tint != -1 && average != -1) {
                    return new CustomBlockColor(ColorUtils.multiply(average, tint & 0xFFFFFF));
                }
            }
            if (average != -1) {
                return new CustomBlockColor(average);
            }
        } catch (Exception ignored) {
            // fall through to the vanilla map colour
        }
        return fallback(block, state);
    }

    private static BlockColor fallback(Block block, BlockState state) {
        try {
            MapColor mc = block.defaultMapColor();
            if (mc != null && mc != MapColor.NONE) {
                return new CustomBlockColor(mc.col);
            }
        } catch (Exception ignored) {
        }
        return state.isAir() ? BlockColors.IGNORED : BlockColors.ERROR;
    }

    private static boolean isMissing(TextureAtlasSprite sprite) {
        return sprite.contents().name().equals(MissingTextureAtlasSprite.getLocation());
    }

    /** Alpha-weighted average RGB of the first animation frame, or -1 when fully transparent. */
    private static int averageColor(SpriteContents contents) {
        NativeImage img = contents.originalImage;
        int w = Math.min(contents.width(), img.getWidth());
        int h = Math.min(contents.height(), img.getHeight());
        long r = 0, g = 0, b = 0, weight = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int abgr = img.getPixelRGBA(x, y);
                int a = (abgr >>> 24) & 0xFF;
                if (a < 16) {
                    continue;
                }
                r += (long) (abgr & 0xFF) * a;
                g += (long) ((abgr >> 8) & 0xFF) * a;
                b += (long) ((abgr >> 16) & 0xFF) * a;
                weight += a;
            }
        }
        if (weight == 0) {
            return -1;
        }
        return (int) (r / weight) << 16 | (int) (g / weight) << 8 | (int) (b / weight);
    }

    private static int probeTint(Minecraft mc, BlockState state, int tintIndex) {
        try {
            return mc.getBlockColors().getColor(state, new ProbeLevel(state), BlockPos.ZERO, tintIndex);
        } catch (Exception ex) {
            return -1;
        }
    }

    /** A one-block "level" that reports sentinel colours for the three vanilla biome tints. */
    private record ProbeLevel(BlockState state) implements BlockAndTintGetter {
        @Override
        public float getShade(Direction direction, boolean shade) {
            return 1F;
        }

        @Override
        @SuppressWarnings("DataFlowIssue")
        public LevelLightEngine getLightEngine() {
            return null;
        }

        @Override
        public int getBlockTint(BlockPos pos, ColorResolver resolver) {
            if (resolver == BiomeColors.GRASS_COLOR_RESOLVER) {
                return GRASS_SENTINEL;
            } else if (resolver == BiomeColors.FOLIAGE_COLOR_RESOLVER) {
                return FOLIAGE_SENTINEL;
            } else if (resolver == BiomeColors.WATER_COLOR_RESOLVER) {
                return WATER_SENTINEL;
            }
            return -1;
        }

        @Nullable
        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return pos.equals(BlockPos.ZERO) ? state : Blocks.AIR.defaultBlockState();
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        @Override
        public int getHeight() {
            return 384;
        }

        @Override
        public int getMinBuildHeight() {
            return -64;
        }
    }
}
