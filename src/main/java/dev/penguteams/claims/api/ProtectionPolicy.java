package dev.penguteams.claims.api;

/** Verdict of a {@link Protection} check. CHECK means "no opinion, apply the default rule". */
public enum ProtectionPolicy {
    CHECK,
    DENY,
    ALLOW;

    public boolean isOverride() {
        return this != CHECK;
    }

    public boolean shouldPreventInteraction() {
        return this == DENY;
    }
}
