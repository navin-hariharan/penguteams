package dev.penguteams.claims.client.minimap.components;

import dev.penguteams.claims.api.ClaimsAPI;
import dev.penguteams.claims.api.client.minimap.MinimapContext;
import dev.penguteams.claims.api.client.minimap.MinimapInfoComponent;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import dev.penguteams.claims.client.ClaimsClientImpl;
import dev.penguteams.claims.client.ClientTaskQueue;
import dev.penguteams.claims.client.map.ChunkUpdateTask;
import dev.penguteams.claims.client.map.MapManager;
import dev.penguteams.core.math.XZ;
import net.minecraft.ChatFormatting;

import java.util.ArrayList;
import java.util.List;

/** Map internals: task queue size, current region, memory estimate, update counters. */
public class DebugComponent implements MinimapInfoComponent {
    public static final ResourceLocation ID = ClaimsAPI.rl("debug");
    private static final int LINES = 5;

    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public void render(MinimapContext context, GuiGraphics graphics, Font font) {
        long memory = MapManager.getInstance().map(MapManager::estimateMemoryUsage).orElse(0L);
        XZ chunk = context.mapChunksPos();
        List<Component> lines = new ArrayList<>(LINES);
        lines.add(Component.literal("TQ: " + ClientTaskQueue.queueSize()));
        lines.add(Component.literal("Rgn: " + XZ.regionFromChunk(chunk.x(), chunk.z()).toRegionString()));
        lines.add(Component.literal(String.format("Mem: ~%.2f MB", memory / 1024D / 1024D)));
        lines.add(Component.literal("Updates: " + ClaimsClientImpl.INSTANCE.getRenderedDebugCount()));
        long last = ChunkUpdateTask.getLastDurationNanos();
        if (last > 0L) {
            lines.add(Component.literal(String.format("Last: %,d ns", last)));
        }
        int lineHeight = computeLineHeight(context.minecraft(), 1) + font.lineHeight;
        int y = 0;
        for (Component line : lines) {
            drawCenteredText(font, graphics, line.copy().withStyle(ChatFormatting.GRAY), y);
            y += lineHeight;
        }
    }

    @Override
    public int height(MinimapContext context) {
        return computeLineHeight(context.minecraft(), LINES) + context.minecraft().font.lineHeight;
    }
}
