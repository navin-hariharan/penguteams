package dev.penguteams.core.util;

/**
 * Human-readable durations.
 */
public final class TimeUtils {
    private TimeUtils() {
    }

    /** "1 hour and 5 minutes", "3 days and 2 hours", "45 seconds"; at most two units. */
    public static String prettyTimeString(long seconds) {
        if (seconds <= 0L) {
            return "0 seconds";
        }
        long[] sizes = {86400L, 3600L, 60L, 1L};
        String[] names = {"day", "hour", "minute", "second"};
        for (int i = 0; i < sizes.length; i++) {
            if (seconds >= sizes[i]) {
                long n = seconds / sizes[i];
                String first = n + " " + names[i] + (n == 1 ? "" : "s");
                long rest = seconds % sizes[i];
                if (rest > 0 && i < sizes.length - 1) {
                    for (int j = i + 1; j < sizes.length; j++) {
                        if (rest >= sizes[j]) {
                            long m = rest / sizes[j];
                            return first + " and " + m + " " + names[j] + (m == 1 ? "" : "s");
                        }
                    }
                }
                return first;
            }
        }
        return "0 seconds";
    }
}
