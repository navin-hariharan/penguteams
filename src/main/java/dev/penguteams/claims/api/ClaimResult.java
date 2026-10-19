package dev.penguteams.claims.api;

import dev.penguteams.core.config.NameMap;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.Optional;

/**
 * Outcome of a claim / unclaim / force-load / unforce-load request. A successful result is the
 * {@link ClaimedChunk} itself; failures are {@link StandardProblem}s or {@link #customProblem custom problems}
 * whose id doubles as a translation key.
 */
public interface ClaimResult {
    String getResultId();

    default boolean isSuccess() {
        return false;
    }

    default MutableComponent getMessage() {
        return Component.translatable(getResultId());
    }

    static ClaimResult customProblem(String translationKey) {
        return new CustomProblem(translationKey);
    }

    /** "No problem" is represented by null, and callers substitute the chunk. */
    static ClaimResult success() {
        return null;
    }

    enum StandardProblem implements ClaimResult {
        NOT_OWNER("not_owner"),
        NOT_ENOUGH_POWER("not_enough_power"),
        ALREADY_CLAIMED("already_claimed"),
        DIMENSION_FORBIDDEN("dimension_forbidden"),
        NOT_CLAIMED("not_claimed"),
        ALREADY_LOADED("already_loaded"),
        NOT_LOADED("not_loaded");

        public static final NameMap<StandardProblem> NAME_MAP = NameMap.of(NOT_OWNER, values()).baseNameKey("penguteams.claims.standard_problem").create();

        private final String resultId;

        StandardProblem(String id) {
            resultId = "penguteams.claims.claim_result." + id;
        }

        public static Optional<StandardProblem> forName(String name) {
            return Optional.ofNullable(NAME_MAP.getNullable(name));
        }

        @Override
        public String getResultId() {
            return resultId;
        }
    }

    final class CustomProblem implements ClaimResult {
        private final String key;

        private CustomProblem(String key) {
            this.key = key;
        }

        @Override
        public String getResultId() {
            return key;
        }

        @Override
        public String toString() {
            return key;
        }
    }
}
