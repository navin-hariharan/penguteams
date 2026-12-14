package dev.penguteams.claims.data;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * A claim offered for sale or rent, paid in items the seller chose ({@code count} x {@code item}; per period for rent).
 * For rent it also holds the current renter and how long they have paid for. Mutable; owned by one {@link ClaimRegion}.
 */
public final class ClaimListing {
    public enum Kind { SALE, RENT }

    public static final long DAY_MS = 86_400_000L;

    public Kind kind;
    public ResourceLocation item;
    public int count;
    /** Rent only: length of one paid period in days, and how many periods may be paid ahead. */
    public int periodDays;
    public int maxPeriods;
    public UUID seller;
    public String sellerName;
    public long created;
    /** Rent: false once the owner stopped renting out (the current rental still runs to its end). */
    public boolean open = true;
    @Nullable
    public UUID renter;
    public String renterName = "";
    public long paidUntil;
    /** Rent: the renter was already warned that the rental ends soon. */
    public boolean warned;
    /** Held for a player who accepted the deal on the web and still has to confirm it in game. */
    @Nullable
    public UUID heldFor;
    public String heldForName = "";
    public long heldUntil;
    /** Who held it last and when that hold ended, so one player can't keep a claim held forever by accepting again. */
    @Nullable
    public UUID lastHeldBy;
    public long lastHoldEnd;

    public ClaimListing(Kind kind, ResourceLocation item, int count, int periodDays, int maxPeriods, UUID seller, String sellerName) {
        this.kind = kind;
        this.item = item;
        this.count = count;
        this.periodDays = periodDays;
        this.maxPeriods = maxPeriods;
        this.seller = seller;
        this.sellerName = sellerName;
        this.created = System.currentTimeMillis();
    }

    public Item itemType() {
        return BuiltInRegistries.ITEM.getOptional(item).orElse(Items.AIR);
    }

    public String itemName() {
        Item i = itemType();
        return i == Items.AIR ? item.toString() : new ItemStack(i).getHoverName().getString();
    }

    public String priceText() {
        return count + " × " + itemName();
    }

    /** The price terms a buyer agreed to; a purchase is refused when these changed since the buyer looked. */
    public String terms() {
        return kind.name().toLowerCase(java.util.Locale.ROOT) + ":" + item + ":" + count + (kind == Kind.RENT ? ":" + periodDays : "");
    }

    public boolean isRented(long now) {
        return renter != null && paidUntil > now;
    }

    /** Held for someone (anyone) right now. */
    public boolean isHeld(long now) {
        return heldFor != null && heldUntil > now;
    }

    /** Held for someone other than this player right now. */
    public boolean isHeldForOther(UUID player, long now) {
        return isHeld(now) && !heldFor.equals(player);
    }

    public void clearHold() {
        if (heldFor != null) {
            lastHeldBy = heldFor;
            lastHoldEnd = Math.min(heldUntil, System.currentTimeMillis());
        }
        heldFor = null;
        heldForName = "";
        heldUntil = 0L;
    }

    public long periodMs() {
        return periodDays * DAY_MS;
    }

    public ClaimListing copy() {
        ClaimListing c = new ClaimListing(kind, item, count, periodDays, maxPeriods, seller, sellerName);
        c.created = created;
        c.open = open;
        c.renter = renter;
        c.renterName = renterName;
        c.paidUntil = paidUntil;
        c.warned = warned;
        c.heldFor = heldFor;
        c.heldForName = heldForName;
        c.heldUntil = heldUntil;
        c.lastHeldBy = lastHeldBy;
        c.lastHoldEnd = lastHoldEnd;
        return c;
    }

    CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("kind", kind.name().toLowerCase());
        t.putString("item", item.toString());
        t.putInt("count", count);
        if (kind == Kind.RENT) {
            t.putInt("period_days", periodDays);
            t.putInt("max_periods", maxPeriods);
            t.putBoolean("open", open);
            if (renter != null) {
                t.putString("renter", renter.toString());
                t.putString("renter_name", renterName);
                t.putLong("paid_until", paidUntil);
                t.putBoolean("warned", warned);
            }
        }
        t.putString("seller", seller.toString());
        t.putString("seller_name", sellerName);
        t.putLong("created", created);
        if (heldFor != null) {
            t.putString("held_for", heldFor.toString());
            t.putString("held_for_name", heldForName);
            t.putLong("held_until", heldUntil);
        }
        if (lastHeldBy != null) {
            t.putString("last_held_by", lastHeldBy.toString());
            t.putLong("last_hold_end", lastHoldEnd);
        }
        return t;
    }

    @Nullable
    static ClaimListing load(CompoundTag t) {
        try {
            Kind kind = "rent".equals(t.getString("kind")) ? Kind.RENT : Kind.SALE;
            ResourceLocation item = ResourceLocation.parse(t.getString("item"));
            ClaimListing l = new ClaimListing(kind, item, Math.max(1, t.getInt("count")), Math.max(1, t.getInt("period_days")),
                    Math.max(1, t.getInt("max_periods")), UUID.fromString(t.getString("seller")), t.getString("seller_name"));
            l.created = t.getLong("created");
            l.open = !t.contains("open") || t.getBoolean("open");
            if (t.contains("held_for")) {
                l.heldFor = UUID.fromString(t.getString("held_for"));
                l.heldForName = t.getString("held_for_name");
                l.heldUntil = t.getLong("held_until");
            }
            if (t.contains("last_held_by")) {
                l.lastHeldBy = UUID.fromString(t.getString("last_held_by"));
                l.lastHoldEnd = t.getLong("last_hold_end");
            }
            if (t.contains("renter")) {
                l.renter = UUID.fromString(t.getString("renter"));
                l.renterName = t.getString("renter_name");
                l.paidUntil = t.getLong("paid_until");
                l.warned = t.getBoolean("warned");
            }
            return l;
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
