package dev.penguteams.core.client.config;

import dev.penguteams.core.math.MathUtils;
import dev.penguteams.core.util.TooltipList;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.function.Consumer;

public class LongConfig extends NumberConfig<Long> {
    public LongConfig(long min, long max) {
        super(min, max);
        scrollIncrement = 1L;
        defaultValue = 0L;
        value = 0L;
    }

    @Override
    public void addInfo(TooltipList list) {
        super.addInfo(list);
        if (min != Long.MIN_VALUE) {
            list.add(info("Min", formatValue(min)));
        }
        if (max != Long.MAX_VALUE) {
            list.add(info("Max", formatValue(max)));
        }
    }

    @Override
    public boolean parse(@Nullable Consumer<Long> callback, String s) {
        if (isBlankNumber(s)) {
            return min <= 0 && max >= 0 && okValue(callback, 0L);
        }
        try {
            long v = Long.decode(s.trim());
            return v >= min && v <= max && okValue(callback, v);
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    @Override
    protected String formatValue(Long v) {
        return String.format("%,d", v);
    }

    @Override
    public Optional<Long> scrollValue(Long current, boolean forward) {
        long step = scrollIncrement == null ? 1L : scrollIncrement;
        long next;
        try {
            next = forward ? Math.addExact(current, step) : Math.subtractExact(current, step);
        } catch (ArithmeticException ex) {
            next = forward ? Long.MAX_VALUE : Long.MIN_VALUE;
        }
        long v = MathUtils.clamp(next, min, max);
        return v != current ? Optional.of(v) : Optional.empty();
    }
}
