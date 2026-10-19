package dev.penguteams.claims;

import dev.penguteams.claims.api.LevelMinYCalculator;
import dev.penguteams.claims.api.event.CustomMinYEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.OptionalInt;
import java.util.concurrent.CopyOnWriteArrayList;

/** Holds the registered {@link LevelMinYCalculator}s (shared by both logical sides; read from the map thread too). */
public final class CustomMinYRegistryImpl implements CustomMinYEvent.CustomMinYRegistry {
    private static final CustomMinYRegistryImpl INSTANCE = new CustomMinYRegistryImpl();

    private final List<LevelMinYCalculator> calculators = new CopyOnWriteArrayList<>();

    private CustomMinYRegistryImpl() {
    }

    /** The side flag is accepted for API similarity; both sides share one list. */
    public static CustomMinYRegistryImpl getInstance(boolean isClientSide) {
        return INSTANCE;
    }

    @Override
    public void register(LevelMinYCalculator calculator) {
        calculators.add(calculator);
    }

    public int getMinYAt(Level level, BlockPos pos) {
        for (LevelMinYCalculator calc : calculators) {
            OptionalInt y = calc.getLevelMinY(level, pos);
            if (y.isPresent()) {
                return y.getAsInt();
            }
        }
        return level.getMinBuildHeight();
    }
}
