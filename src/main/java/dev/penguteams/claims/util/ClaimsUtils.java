package dev.penguteams.claims.util;

import dev.penguteams.claims.ClaimsWorldConfig;
import dev.penguteams.claims.api.ChunkProperties;
import dev.penguteams.claims.api.ClaimedChunk;
import dev.penguteams.claims.api.TrustLevel;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.core.math.ChunkDimPos;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Small helpers used by the protection code. */
public final class ClaimsUtils {
    private ClaimsUtils() {
    }

    public static boolean isFake(ServerPlayer player) {
        return player instanceof FakePlayer;
    }

    /** Re-sends the held stack so the client doesn't show a ghost result after a cancelled action. */
    public static void forceHeldItemSync(ServerPlayer sp, InteractionHand hand) {
        if (sp.connection == null) {
            return;
        }
        int slot = hand == InteractionHand.MAIN_HAND ? sp.getInventory().selected : Inventory.SLOT_OFFHAND;
        sp.connection.send(new ClientboundContainerSetSlotPacket(-2, 0, slot, sp.getItemInHand(hand)));
    }

    /** Armor stands extend LivingEntity but are treated as "non-living" decoration. */
    public static boolean isNonLivingOrArmorStand(Entity e) {
        return e instanceof ArmorStand || !(e instanceof LivingEntity);
    }

    /** Damage check for item frames / vehicles (called from mixins): explosions and unauthorised players. */
    public static boolean shouldProtectNonLivingEntity(Entity e, DamageSource source) {
        ClaimedChunkManagerImpl mgr = ClaimedChunkManagerImpl.getInstance();
        if (mgr == null || e.level().isClientSide() || !isNonLivingOrArmorStand(e) || ClaimsWorldConfig.DISABLE_PROTECTION.get()) {
            return false;
        }
        ClaimedChunk cc = mgr.getChunk(new ChunkDimPos(e.level(), e.blockPosition()));
        if (cc == null) {
            return false;
        }
        if (source.is(DamageTypeTags.IS_EXPLOSION) && !cc.getTeamData().canExplosionsDamageTerrain()) {
            return true;
        }
        return source.getEntity() instanceof ServerPlayer sp
                && !mgr.getBypassProtection(sp.getUUID())
                && !cc.getTeamData().canPlayerUse(sp, ChunkProperties.NONLIVING_ENTITY_ATTACK_MODE)
                && !cc.getTeamData().hasTrust(sp, TrustLevel.BUILD);
    }
}
