package dev.penguteams.core.client.sidebar;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import dev.penguteams.PenguTeams;
import dev.penguteams.core.config.CoreClientConfig;
import dev.penguteams.core.config.manager.ConfigManager;
import dev.penguteams.core.snbt.config.StringSidebarMapValue.SideButtonInfo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.common.NeoForge;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Loads sidebar buttons from {@code assets/<ns>/sidebar_buttons/**.json} and keeps the user's
 * layout (enabled flag + grid cell per button id) in {@link CoreClientConfig#SIDEBAR_BUTTONS}.
 * New buttons are appended four to a row in {@code sort_index} order.
 */
public class SidebarButtonManager extends SimpleJsonResourceReloadListener {
    private static final int NEW_BUTTONS_PER_ROW = 4;

    private final Map<ResourceLocation, RegisteredSidebarButton> buttons = new LinkedHashMap<>();
    private final List<SidebarGuiButton> layout = new ArrayList<>();

    public static final SidebarButtonManager INSTANCE = new SidebarButtonManager();

    private SidebarButtonManager() {
        super(new GsonBuilder().create(), "sidebar_buttons");
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        buttons.clear();
        layout.clear();
        files.forEach((id, json) -> SidebarButtonData.CODEC.parse(JsonOps.INSTANCE, json)
                .resultOrPartial(err -> PenguTeams.LOGGER.error("Bad sidebar button {}: {}", id, err))
                .ifPresent(data -> buttons.put(id, new RegisteredSidebarButton(id, data))));

        Map<String, SideButtonInfo> saved = CoreClientConfig.SIDEBAR_BUTTONS.get();
        Map<String, SideButtonInfo> before = Map.copyOf(saved);
        int nextX = 0;
        int nextY = nextFreeRow(saved);
        List<RegisteredSidebarButton> sorted = buttons.values().stream()
                .sorted(Comparator.comparing(RegisteredSidebarButton::getData).thenComparing(b -> b.getId().toString()))
                .toList();
        for (RegisteredSidebarButton b : sorted) {
            String key = b.getId().toString();
            SideButtonInfo info = saved.get(key);
            if (info == null) {
                if (b.getData().defaultEnabled()) {
                    info = SideButtonInfo.at(nextX, nextY);
                    if (++nextX >= NEW_BUTTONS_PER_ROW) {
                        nextX = 0;
                        nextY++;
                    }
                } else {
                    info = SideButtonInfo.DISABLED;
                }
                saved.put(key, info);
            }
            layout.add(new SidebarGuiButton(new GridLocation(info.xPos(), info.yPos()), info.enabled(), b));
        }
        for (RegisteredSidebarButton b : buttons.values()) {
            NeoForge.EVENT_BUS.post(new SidebarButtonCreatedEvent(b));
        }
        if (!before.equals(saved)) {
            save();
        }
    }

    private static int nextFreeRow(Map<String, SideButtonInfo> saved) {
        int row = 0;
        for (SideButtonInfo i : saved.values()) {
            if (i.enabled()) {
                row = Math.max(row, i.yPos() + 1);
            }
        }
        return row;
    }

    private static void save() {
        ConfigManager.getInstance().save(CoreClientConfig.KEY);
    }

    /**
     * Compacts the layout (rows in order, no gaps) and writes it to the client config.
     * Disabled buttons are stored at (-1, -1).
     */
    public void saveConfigFromButtonList() {
        Map<Integer, List<SidebarGuiButton>> rows = new TreeMap<>();
        for (SidebarGuiButton b : layout) {
            if (b.isEnabled()) {
                rows.computeIfAbsent(b.getGridLocation().y(), k -> new ArrayList<>()).add(b);
            } else {
                b.setGridLocation(GridLocation.OUT_OF_BOUNDS);
            }
        }
        int y = 0;
        for (List<SidebarGuiButton> row : rows.values()) {
            row.sort(Comparator.comparingInt(b -> b.getGridLocation().x()));
            int x = 0;
            for (SidebarGuiButton b : row) {
                b.setGridLocation(x++, y);
            }
            y++;
        }
        Map<String, SideButtonInfo> saved = CoreClientConfig.SIDEBAR_BUTTONS.get();
        Map<String, SideButtonInfo> before = new HashMap<>(saved);
        for (SidebarGuiButton b : layout) {
            saved.put(b.toString(), new SideButtonInfo(b.isEnabled(), b.getGridLocation().x(), b.getGridLocation().y()));
        }
        if (!before.equals(saved)) {
            save();
        }
    }

    /** Enabled buttons; with {@code all} false only those whose visibility conditions currently hold. */
    public List<SidebarGuiButton> getEnabledButtonList(boolean all) {
        return layout.stream().filter(SidebarGuiButton::isEnabled).filter(b -> all || b.getSidebarButton().canSee()).toList();
    }

    public List<SidebarGuiButton> getDisabledButtonList(boolean all) {
        return layout.stream().filter(b -> !b.isEnabled()).filter(b -> all || b.getSidebarButton().canSee()).toList();
    }

    public Collection<RegisteredSidebarButton> getButtons() {
        return buttons.values();
    }

    public Optional<RegisteredSidebarButton> getButton(ResourceLocation id) {
        return Optional.ofNullable(buttons.get(id));
    }
}
