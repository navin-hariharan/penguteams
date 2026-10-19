package dev.penguteams.core.client.config;

import dev.penguteams.core.util.TooltipList;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

/** Doubles; input may use K / M / B suffixes and {@code +Inf} / {@code -Inf} when the range allows. */
public class DoubleConfig extends NumberConfig<Double> {
    public DoubleConfig(double min, double max) {
        super(min, max);
        scrollIncrement = 1D;
        defaultValue = 0D;
        value = 0D;
    }

    @Override
    public void addInfo(TooltipList list) {
        super.addInfo(list);
        if (min != Double.NEGATIVE_INFINITY) {
            list.add(info("Min", formatValue(min)));
        }
        if (max != Double.POSITIVE_INFINITY) {
            list.add(info("Max", formatValue(max)));
        }
    }

    @Override
    public String getStringFromValue(@Nullable Double v) {
        if (v == null) {
            return "null";
        }
        if (v == Double.POSITIVE_INFINITY) {
            return "+Inf";
        }
        if (v == Double.NEGATIVE_INFINITY) {
            return "-Inf";
        }
        return super.getStringFromValue(v);
    }

    @Override
    public boolean parse(@Nullable Consumer<Double> callback, String s) {
        String t = s.trim();
        if (isBlankNumber(t)) {
            return min <= 0 && max >= 0 && okValue(callback, 0D);
        }
        if (t.equalsIgnoreCase("+Inf")) {
            return max == Double.POSITIVE_INFINITY && okValue(callback, Double.POSITIVE_INFINITY);
        }
        if (t.equalsIgnoreCase("-Inf")) {
            return min == Double.NEGATIVE_INFINITY && okValue(callback, Double.NEGATIVE_INFINITY);
        }
        double mult = 1D;
        char last = Character.toUpperCase(t.charAt(t.length() - 1));
        if (last == 'K' || last == 'M' || last == 'B') {
            mult = last == 'K' ? 1e3 : last == 'M' ? 1e6 : 1e9;
            t = t.substring(0, t.length() - 1);
        }
        try {
            if (t.toLowerCase(Locale.ROOT).contains("x") || t.contains("n") || t.contains("N")) {
                return false; // no hex floats / NaN / Infinity spelled out
            }
            double v = Double.parseDouble(t) * mult;
            return v >= min && v <= max && okValue(callback, v);
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    @Override
    public Optional<Double> scrollValue(Double current, boolean forward) {
        double v = Mth.clamp(current + (forward ? scrollIncrement : -scrollIncrement), min, max);
        return v != current ? Optional.of(v) : Optional.empty();
    }
}
