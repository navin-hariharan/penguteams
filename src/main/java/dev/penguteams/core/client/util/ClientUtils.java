package dev.penguteams.core.client.util;

import dev.penguteams.PenguTeams;
import dev.penguteams.core.client.CustomClickEvent;
import dev.penguteams.core.client.config.ConfigManagerClient;
import dev.penguteams.core.client.ui.IScreenWrapper;
import dev.penguteams.core.config.CoreClientConfig;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;

/** Client-side helpers. */
public final class ClientUtils {
    /** True when the local player has permission level 1+ (cheap "is op" check for UI decisions). */
    public static final BooleanSupplier IS_CLIENT_OP = () -> Minecraft.getInstance().player != null && Minecraft.getInstance().player.hasPermissions(1);
    /** Run at the start of the next client tick (drained by CoreClient). */
    public static final List<Runnable> RUN_LATER = new ArrayList<>();
    private static final Map<String, Optional<MethodHandle>> STATIC_METHODS = new ConcurrentHashMap<>();

    private ClientUtils() {
    }

    public static void runLater(Runnable runnable) {
        synchronized (RUN_LATER) {
            RUN_LATER.add(runnable);
        }
    }

    /** Called once per client tick. */
    public static void runPending() {
        List<Runnable> list;
        synchronized (RUN_LATER) {
            if (RUN_LATER.isEmpty()) {
                return;
            }
            list = new ArrayList<>(RUN_LATER);
            RUN_LATER.clear();
        }
        for (Runnable r : list) {
            try {
                r.run();
            } catch (Exception ex) {
                PenguTeams.LOGGER.error("Deferred client task failed", ex);
            }
        }
    }

    /**
     * Opens the editor of the core client config ({@code config/penguteams-client.snbt}).
     * Used by the sidebar's settings button as a {@code static_method} click action.
     */
    public static void openClientConfig() {
        ConfigManagerClient.editConfig(CoreClientConfig.KEY);
    }

    /** Sends a command (with or without leading '/') as the player; optionally records it in chat history. */
    public static void execClientCommand(String command, boolean addToHistory) {
        var player = Minecraft.getInstance().player;
        if (command.isEmpty() || player == null) {
            return;
        }
        String cmd = command.startsWith("/") ? command.substring(1) : command;
        if (addToHistory) {
            Minecraft.getInstance().gui.getChat().addRecentChat(command);
        }
        player.connection.sendCommand(cmd);
    }

    /** The screen itself, or the BaseScreen inside a wrapper, if it is a {@code clazz}. */
    @Nullable
    @SuppressWarnings("unchecked")
    public static <T> T getGuiAs(@Nullable Screen screen, Class<T> clazz) {
        if (screen == null) {
            return null;
        }
        if (screen instanceof IScreenWrapper wrapper && clazz.isInstance(wrapper.getGui())) {
            return (T) wrapper.getGui();
        }
        return clazz.isInstance(screen) ? (T) screen : null;
    }

    @Nullable
    public static <T> T getCurrentGuiAs(Class<T> clazz) {
        return getGuiAs(Minecraft.getInstance().screen, clazz);
    }

    /**
     * Performs a click action: {@code http(s)} (with the vanilla link prompt), {@code file},
     * {@code command} (run as the player), {@code static_method} ({@code class:method}, a public static
     * no-arg method), {@code custom} or any other {@code ns:path} (posts {@link CustomClickEvent}).
     */
    public static boolean handleClick(String scheme, String path) {
        switch (scheme) {
            case "http", "https" -> {
                String url = scheme + ":" + path;
                try {
                    URI uri = new URI(url);
                    Minecraft mc = Minecraft.getInstance();
                    if (mc.options.chatLinksPrompt().get()) {
                        Screen current = mc.screen;
                        mc.setScreen(new ConfirmLinkScreen(ok -> {
                            if (ok) {
                                Util.getPlatform().openUri(uri);
                            }
                            mc.setScreen(current);
                        }, url, false));
                    } else {
                        Util.getPlatform().openUri(uri);
                    }
                    return true;
                } catch (Exception ex) {
                    warn(scheme, path, ex);
                    return false;
                }
            }
            case "file" -> {
                try {
                    Util.getPlatform().openUri(new URI("file:" + path));
                    return true;
                } catch (Exception ex) {
                    warn(scheme, path, ex);
                    return false;
                }
            }
            case "command" -> {
                execClientCommand(path, false);
                return true;
            }
            case "static_method" -> {
                Optional<MethodHandle> handle = STATIC_METHODS.computeIfAbsent(path, p -> {
                    int i = p.lastIndexOf(':');
                    if (i <= 0) {
                        return Optional.empty();
                    }
                    try {
                        Class<?> cls = Class.forName(p.substring(0, i));
                        return Optional.of(MethodHandles.publicLookup().findStatic(cls, p.substring(i + 1), MethodType.methodType(void.class)));
                    } catch (ReflectiveOperationException ex) {
                        warn(scheme, path, ex);
                        return Optional.empty();
                    }
                });
                if (handle.isEmpty()) {
                    return false;
                }
                try {
                    handle.get().invoke();
                    return true;
                } catch (Throwable ex) {
                    warn(scheme, path, ex);
                    return false;
                }
            }
            case "custom" -> {
                return postCustomClick(path);
            }
            default -> {
                return postCustomClick(scheme.isEmpty() ? path : scheme + ":" + path);
            }
        }
    }

    private static boolean postCustomClick(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) {
            return false;
        }
        return NeoForge.EVENT_BUS.post(new CustomClickEvent(rl)).isCanceled();
    }

    private static void warn(String scheme, String path, Throwable ex) {
        PenguTeams.LOGGER.warn("Click action {}:{} failed: {}", scheme, path, ex.toString());
    }

    public static HolderLookup.Provider registryAccess() {
        return Objects.requireNonNull(Minecraft.getInstance().level, "no client level").registryAccess();
    }

    public static ResourceLocation getStillTexture(FluidStack stack) {
        return IClientFluidTypeExtensions.of(stack.getFluid()).getStillTexture(stack);
    }
}
