package dev.penguteams.teams.api;

import dev.penguteams.core.config.NameMap;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;

/**
 * A player's standing relative to a team. Positive ranks compare "at least" upwards, negative ranks
 * (only {@link #ENEMY}) compare downwards: {@code ENEMY.isAtLeast(ENEMY)} is true, {@code NONE.isAtLeast(ENEMY)} false.
 * <p>
 * Rank icons are client-side: see {@code dev.penguteams.teams.client.TeamsClient#getRankIcon(TeamRank)}.
 */
public enum TeamRank implements StringRepresentable {
    ENEMY("enemy", -100),
    NONE("none", 0),
    ALLY("ally", 50),
    INVITED("invited", 75),
    MEMBER("member", 100),
    OFFICER("officer", 500),
    OWNER("owner", 1000);

    public static final NameMap<TeamRank> NAME_MAP = NameMap.of(NONE, values())
            .id(TeamRank::getSerializedName)
            .name(TeamRank::getDisplayName)
            .create();

    private final String name;
    private final int power;

    TeamRank(String name, int power) {
        this.name = name;
        this.power = power;
    }

    @Override
    public String getSerializedName() {
        return name;
    }

    public int getPower() {
        return power;
    }

    public boolean isAtLeast(TeamRank rank) {
        if (rank.power < 0) {
            return power <= rank.power;
        }
        return power >= rank.power;
    }

    public boolean isEnemyOrWorse() {
        return isAtLeast(ENEMY);
    }

    public boolean isNoneOrBetter() {
        return isAtLeast(NONE);
    }

    public boolean isAllyOrBetter() {
        return isAtLeast(ALLY);
    }

    public boolean isInvitedOrBetter() {
        return isAtLeast(INVITED);
    }

    public boolean isMemberOrBetter() {
        return isAtLeast(MEMBER);
    }

    public boolean isOfficerOrBetter() {
        return isAtLeast(OFFICER);
    }

    public boolean isOwner() {
        return isAtLeast(OWNER);
    }

    public Component getDisplayName() {
        return Component.translatable("penguteams.teams.ranks." + name);
    }
}
