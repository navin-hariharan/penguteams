package dev.penguteams.core.client.config;

import dev.penguteams.core.util.TooltipList;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.function.Consumer;

public class IntConfig extends NumberConfig<Integer> {
    public IntConfig(int min, int max) {
        super(min, max);
        scrollIncrement = 1;
        defaultValue = 0;
        value = 0;
    }

    @Override
    public void addInfo(TooltipList list) {
        super.addInfo(list);
        if (min != Integer.MIN_VALUE) {
            list.add(info("Min", formatValue(min)));
        }
        if (max != Integer.MAX_VALUE) {
            list.add(info("Max", formatValue(max)));
        }
    }

    /** Accepts decimal, {@code 0x} hex and {@code #} hex. */
    @Override
    public boolean parse(@Nullable Consumer<Integer> callback, String s) {
        if (isBlankNumber(s)) {
            return min <= 0 && max >= 0 && okValue(callback, 0);
        }
        try {
            int v = Integer.decode(s.trim());
            return v >= min && v <= max && okValue(callback, v);
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    @Override
    protected String formatValue(Integer v) {
        return String.format("%,d", v);
    }

    @Override
    public Optional<Integer> scrollValue(Integer current, boolean forward) {
        long next = (long) current + (forward ? scrollIncrement : -scrollIncrement);
        int v = (int) Mth.clamp(next, min, max);
        return v != current ? Optional.of(v) : Optional.empty();
    }
}
