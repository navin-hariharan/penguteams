package dev.penguteams.core.util;

import java.util.function.BooleanSupplier;

@FunctionalInterface
public interface ChainedBooleanSupplier extends BooleanSupplier {
    ChainedBooleanSupplier TRUE = () -> true;
    ChainedBooleanSupplier FALSE = () -> false;

    default ChainedBooleanSupplier not() {
        return () -> !getAsBoolean();
    }

    default ChainedBooleanSupplier or(BooleanSupplier other) {
        return () -> getAsBoolean() || other.getAsBoolean();
    }

    default ChainedBooleanSupplier and(BooleanSupplier other) {
        return () -> getAsBoolean() && other.getAsBoolean();
    }
}
