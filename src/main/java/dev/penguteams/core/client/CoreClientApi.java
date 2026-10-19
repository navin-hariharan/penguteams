package dev.penguteams.core.client;

import net.minecraft.client.gui.screens.Screen;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Client-side hooks for other modules. */
public final class CoreClientApi {
    private static final CoreClientApi INSTANCE = new CoreClientApi();
    private final Set<String> sidebarBlacklist = ConcurrentHashMap.newKeySet();

    private CoreClientApi() {
    }

    public static CoreClientApi get() {
        return INSTANCE;
    }

    public boolean isSidebarScreenBlacklisted(@Nullable Screen screen) {
        return screen != null && sidebarBlacklist.contains(screen.getClass().getName());
    }
}
