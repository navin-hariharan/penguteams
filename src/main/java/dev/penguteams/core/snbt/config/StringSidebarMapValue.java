package dev.penguteams.core.snbt.config;

import dev.penguteams.core.snbt.SNBTCompoundTag;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/** Persisted sidebar layout: button id → enabled flag and grid position. */
public class StringSidebarMapValue extends BaseValue<Map<String, StringSidebarMapValue.SideButtonInfo>> {
    public StringSidebarMapValue(@Nullable SNBTConfig parent, String key, Map<String, SideButtonInfo> def) {
        super(parent, key, def);
        super.set(new HashMap<>(def));
    }

    @Override
    public void write(SNBTCompoundTag tag) {
        SNBTCompoundTag map = new SNBTCompoundTag();
        get().forEach((id, info) -> {
            SNBTCompoundTag e = new SNBTCompoundTag();
            e.putBoolean("enabled", info.enabled());
            e.putInt("x", info.xPos());
            e.putInt("y", info.yPos());
            map.put(id, e);
        });
        tag.put(key, map);
    }

    @Override
    public void read(SNBTCompoundTag tag) {
        SNBTCompoundTag c = tag.getCompound(key);
        Map<String, SideButtonInfo> map = new HashMap<>();
        for (String id : c.getAllKeys()) {
            SNBTCompoundTag e = c.getCompound(id);
            map.put(id, new SideButtonInfo(e.getBoolean("enabled"), e.getInt("x"), e.getInt("y")));
        }
        set(map);
    }

    public record SideButtonInfo(boolean enabled, int xPos, int yPos) {
        public static final SideButtonInfo DISABLED = new SideButtonInfo(false, -1, -1);

        public static SideButtonInfo at(int x, int y) {
            return new SideButtonInfo(true, x, y);
        }
    }
}
