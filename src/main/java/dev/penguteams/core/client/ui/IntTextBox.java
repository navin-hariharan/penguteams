package dev.penguteams.core.client.ui;

import net.minecraft.util.Mth;

import java.util.function.Predicate;

/** A {@link TextBox} that only accepts integers in [min, max]; the mouse wheel steps the value. */
public class IntTextBox extends TextBox {
    // "" and "-" must be typeable on the way to a number; they read as 0 (clamped)
    private static final Predicate<String> INTEGERISH = s -> s.matches("-?\\d*");
    private int min = Integer.MIN_VALUE;
    private int max = Integer.MAX_VALUE;

    public IntTextBox(Panel parent) {
        super(parent);
        setFilter(INTEGERISH);
        setStrictValidity(true);
    }

    public int getIntValue() {
        try {
            return Integer.parseInt(getText());
        } catch (NumberFormatException ex) {
            return Mth.clamp(0, min, max);
        }
    }

    public void setMinMax(int min, int max) {
        this.min = min;
        this.max = max;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!allowInput() || !isMouseOver()) {
            return false;
        }
        double d = scrollY != 0 ? scrollY : scrollX;
        setAmount(getIntValue() + (int) Math.signum(d) * (isShiftKeyDown() ? 10 : 1));
        return true;
    }

    public void setAmount(int amount) {
        setText(String.valueOf(Mth.clamp(amount, min, max)));
    }

    @Override
    public void onTextChanged() {
        ensureValue();
    }

    /** Clamps the current value into range (rewriting the text if needed). */
    public void ensureValue() {
        String t = getText();
        if (t.isEmpty() || t.equals("-")) {
            return;
        }
        int v = getIntValue();
        if (v < min || v > max) {
            setAmount(v);
        }
    }
}
