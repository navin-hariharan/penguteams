package dev.penguteams.core.client.input;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;

import java.util.ArrayList;
import java.util.List;

/**
 * Creates key mappings and registers them for you: every mapping made here before
 * {@link RegisterKeyMappingsEvent} fires (i.e. during mod construction / init) is registered
 * automatically by the core module. Mappings created later must be registered by the caller.
 */
public final class InputHelper {
    private static final List<KeyMapping> PENDING = new ArrayList<>();
    private static boolean registered = false;

    private InputHelper() {
    }

    /** An unbound key. {@code name} and {@code category} are translation keys. */
    public static KeyMapping createSimpleKeyMapping(String name, String category) {
        return createSimpleKeyMapping(name, category, InputConstants.UNKNOWN.getValue());
    }

    public static KeyMapping createSimpleKeyMapping(String name, String category, int keyCode) {
        return createKeyMapping(name, category, keyCode, KeyModifier.NONE, KeyConflictContext.UNIVERSAL);
    }

    public static KeyMapping createKeyMapping(String name, String category, int keyCode, KeyModifier modifier, IKeyConflictContext context) {
        KeyMapping mapping = new KeyMapping(name, context, modifier, InputConstants.Type.KEYSYM, keyCode, category);
        synchronized (PENDING) {
            if (!registered) {
                PENDING.add(mapping);
            }
        }
        return mapping;
    }

    /** Called by the core module on the mod bus. */
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        synchronized (PENDING) {
            PENDING.forEach(event::register);
            PENDING.clear();
            registered = true;
        }
    }
}
