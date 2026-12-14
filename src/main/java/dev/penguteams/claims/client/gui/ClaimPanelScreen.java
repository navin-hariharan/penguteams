package dev.penguteams.claims.client.gui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.penguteams.claims.net.ClaimPanelRequestPayload;
import dev.penguteams.core.net.NetworkHelper;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * In-game claim panel: everything a player can set for one claim (name, explosions / mob griefing / entry messages, public
 * access, per-claim trust, abandon) plus their claim mode and allowance. Opened from JourneyMap's map menu, the
 * JourneyMap toolbar, the claim map, or {@code /claimmenu}. The server sends the data ({@code ClaimPanelPayload}) and
 * applies every change, so the screen only shows what the server says and asks it to change things.
 */
public class ClaimPanelScreen extends Screen {
    private static final int W = 300;
    private static final int ROW = 22;
    private static final String[] FLAGS = {"explosions", "mob_griefing", "messages"};
    private static final String[] PUBLIC = {"none", "access", "container", "build"};
    private static final int TRUST_PAGE = 3;

    private JsonObject data;
    @Nullable
    private Component status;
    private boolean statusOk;
    private String nameDraft;
    private String playerDraft = "";
    private String levelDraft = "build";
    private int trustPage;
    @Nullable
    private EditBox nameBox;
    @Nullable
    private EditBox playerBox;

    public ClaimPanelScreen(JsonObject data) {
        super(Component.translatable("penguteams.claims.panel.title"));
        this.data = data;
    }

    /** Called by the client hooks for every panel payload: opens the screen, or refreshes it when it is open. */
    public static void receive(String json) {
        JsonObject o;
        try {
            o = JsonParser.parseString(json).getAsJsonObject();
        } catch (RuntimeException ex) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        boolean open = bool(o, "open");
        ClaimPanelState.update(o);
        if (mc.screen instanceof ClaimPanelScreen screen) {
            screen.update(o);
        } else if (open) {
            mc.setScreen(new ClaimPanelScreen(o));
        } else if (o.has("message") && mc.player != null) {
            // an action from a toolbar button: show the outcome on the action bar
            mc.player.displayClientMessage(Component.literal(str(o, "message")).withStyle(bool(o, "ok") ? ChatFormatting.GREEN : ChatFormatting.RED), true);
        }
    }

    /** Asks the server for the panel of a chunk (and to open it). */
    public static void request(String dim, int cx, int cz) {
        NetworkHelper.sendToServer(new ClaimPanelRequestPayload(dim, cx, cz, "info", "", true));
    }

    private void update(JsonObject o) {
        if (nameBox != null) {
            nameDraft = nameBox.getValue();
        }
        if (playerBox != null) {
            playerDraft = playerBox.getValue();
        }
        JsonObject oldClaim = claim();
        data = o;
        JsonObject newClaim = claim();
        if (oldClaim == null || newClaim == null || oldClaim.get("id").getAsInt() != newClaim.get("id").getAsInt()
                || !str(oldClaim, "name").equals(str(newClaim, "name"))) {
            nameDraft = null; // claim changed or renamed: show the new name
        }
        if (o.has("message")) {
            status = Component.literal(str(o, "message"));
            statusOk = bool(o, "ok");
            if (statusOk && "trust".equals(lastAction)) {
                playerDraft = "";
            }
        }
        rebuildWidgets();
    }

    private String lastAction = "";

    private void send(String action, String arg) {
        lastAction = action;
        NetworkHelper.sendToServer(new ClaimPanelRequestPayload(str(data, "dim"), data.get("cx").getAsInt(), data.get("cz").getAsInt(), action, arg, false));
    }

    @Nullable
    private JsonObject claim() {
        return data.has("claim") && data.get("claim").isJsonObject() ? data.getAsJsonObject("claim") : null;
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return Math.max(8, height / 2 - 120);
    }

    @Override
    protected void init() {
        int x = left();
        int y = top() + 46;
        JsonObject c = claim();
        if (c != null) {
            boolean canEdit = bool(c, "canEdit");
            // name
            nameBox = new EditBox(font, x, y, W - 64, 18, Component.translatable("penguteams.claims.panel.name"));
            nameBox.setMaxLength(48);
            nameBox.setValue(nameDraft != null ? nameDraft : str(c, "name"));
            nameBox.setHint(Component.literal(str(c, "displayName")).withStyle(ChatFormatting.DARK_GRAY));
            nameBox.setEditable(canEdit);
            addRenderableWidget(nameBox);
            Button save = Button.builder(Component.translatable("penguteams.claims.panel.save"), b -> send("rename", nameBox.getValue().trim()))
                    .bounds(x + W - 60, y - 1, 60, 20).build();
            save.active = canEdit;
            addRenderableWidget(save);
            y += ROW + 4;
            // flags, two per row, then the public trust button
            JsonObject flags = c.getAsJsonObject("flags");
            for (int i = 0; i < FLAGS.length; i++) {
                String id = FLAGS[i];
                JsonObject f = flags.getAsJsonObject(id);
                String value = str(f, "value");
                boolean teamDefault = bool(f, "teamDefault");
                Component label = Component.translatable("penguteams.claims.region.flag." + id).append(": ").append(flagValue(value, teamDefault));
                String next = switch (value) {
                    case "default" -> "allow";
                    case "allow" -> "deny";
                    default -> "default";
                };
                Button b = Button.builder(label, btn -> send("flag", id + "=" + next))
                        .bounds(x + (i % 2) * (W / 2 + 2), y + (i / 2) * ROW, W / 2 - 2, 20)
                        .tooltip(Tooltip.create(Component.translatable("penguteams.claims.panel.flag_tip." + id)))
                        .build();
                b.active = canEdit;
                addRenderableWidget(b);
            }
            String pub = str(c, "public");
            int pi = indexOf(PUBLIC, pub);
            Button pubBtn = Button.builder(Component.translatable("penguteams.claims.panel.public").append(": ")
                            .append(Component.translatable("penguteams.claims.panel.public." + pub)),
                    b -> send("public", PUBLIC[(pi + 1) % PUBLIC.length]))
                    .bounds(x, y + 2 * ROW, W / 2 - 2, 20)
                    .tooltip(Tooltip.create(Component.translatable("penguteams.claims.panel.public_tip")))
                    .build();
            pubBtn.active = canEdit;
            addRenderableWidget(pubBtn);
            y += ROW * 3 + 10;
            // trust
            if (c.has("trusted")) {
                List<String> grantable = new ArrayList<>();
                for (JsonElement e : c.getAsJsonArray("grantable")) {
                    grantable.add(e.getAsString());
                }
                boolean canManage = bool(c, "canManageTrust") && !grantable.isEmpty();
                if (canManage) {
                    if (!grantable.contains(levelDraft)) {
                        levelDraft = grantable.contains("build") ? "build" : grantable.get(0);
                    }
                    playerBox = new EditBox(font, x, y, W - 150, 18, Component.translatable("penguteams.claims.panel.player"));
                    playerBox.setMaxLength(16);
                    playerBox.setValue(playerDraft);
                    playerBox.setHint(Component.translatable("penguteams.claims.panel.player").withStyle(ChatFormatting.DARK_GRAY));
                    addRenderableWidget(playerBox);
                    addRenderableWidget(Button.builder(levelName(levelDraft), b -> {
                        playerDraft = playerBox.getValue();
                        levelDraft = grantable.get((grantable.indexOf(levelDraft) + 1) % grantable.size());
                        rebuildWidgets();
                    }).bounds(x + W - 146, y - 1, 80, 20).build());
                    addRenderableWidget(Button.builder(Component.translatable("penguteams.claims.panel.trust"), b -> {
                        String name = playerBox.getValue().trim();
                        if (!name.isEmpty()) {
                            send("trust", name + "=" + levelDraft);
                        }
                    }).bounds(x + W - 62, y - 1, 62, 20).build());
                    y += ROW;
                } else {
                    playerBox = null;
                }
                JsonArray trusted = c.getAsJsonArray("trusted");
                int pages = Math.max(1, (trusted.size() + TRUST_PAGE - 1) / TRUST_PAGE);
                trustPage = Math.min(trustPage, pages - 1);
                for (int i = trustPage * TRUST_PAGE; i < Math.min(trusted.size(), (trustPage + 1) * TRUST_PAGE); i++) {
                    JsonObject t = trusted.get(i).getAsJsonObject();
                    if (canManage && bool(t, "editable")) {
                        String name = str(t, "name");
                        addRenderableWidget(Button.builder(Component.literal("✕"), b -> send("untrust", name))
                                .bounds(x + W - 20, y + (i % TRUST_PAGE) * 12 - 2, 20, 12)
                                .tooltip(Tooltip.create(Component.translatable("penguteams.claims.panel.untrust", name))).build());
                    }
                }
                if (pages > 1) {
                    int py = y + TRUST_PAGE * 12;
                    Button prev = Button.builder(Component.literal("<"), b -> { trustPage--; rebuildWidgets(); }).bounds(x + W - 44, py, 20, 12).build();
                    Button next = Button.builder(Component.literal(">"), b -> { trustPage++; rebuildWidgets(); }).bounds(x + W - 20, py, 20, 12).build();
                    prev.active = trustPage > 0;
                    next.active = trustPage < pages - 1;
                    addRenderableWidget(prev);
                    addRenderableWidget(next);
                }
            } else {
                playerBox = null;
            }
        } else {
            nameBox = null;
            playerBox = null;
        }
        // bottom row
        int by = top() + 236;
        String mode = str(data, "mode");
        int bw = (W - 8) / 3;
        if (!mode.equals("none")) {
            addRenderableWidget(Button.builder(Component.translatable("penguteams.claims.panel.mode." + mode),
                            b -> send("mode", mode.equals("personal") ? "team" : "personal"))
                    .bounds(x, by, bw, 20)
                    .tooltip(Tooltip.create(Component.translatable("penguteams.claims.panel.mode_tip"))).build());
        }
        if (c != null && bool(c, "canEdit")) {
            String claimName = str(c, "displayName");
            addRenderableWidget(Button.builder(Component.translatable("penguteams.claims.panel.abandon").withStyle(ChatFormatting.RED), b -> {
                Minecraft mc = Minecraft.getInstance();
                mc.setScreen(new ConfirmScreen(yes -> {
                    mc.setScreen(this);
                    if (yes) {
                        send("abandon", "");
                    }
                }, Component.translatable("penguteams.claims.panel.abandon_title", claimName),
                        Component.translatable("penguteams.claims.panel.abandon_text", c.get("chunks").getAsInt())));
            }).bounds(x + bw + 4, by, bw, 20).build());
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose()).bounds(x + 2 * (bw + 4), by, bw, 20).build());
        if (c != null && (bool(c, "canColor") || bool(c, "canEdit"))) {
            java.util.List<ColorPickScreen.Target> targets = new ArrayList<>();
            if (bool(c, "canEdit")) {
                targets.add(new ColorPickScreen.Target(Component.translatable("penguteams.claims.panel.color_target_claim"),
                        c.get("effectiveColor").getAsInt(), c.get("ownColor").getAsInt() >= 0, v -> send("claimcolor", v)));
            }
            if (bool(c, "canColor")) {
                targets.add(new ColorPickScreen.Target(Component.translatable(bool(c, "personal") ? "penguteams.claims.panel.color_target_personal" : "penguteams.claims.panel.color_target_team"),
                        c.get("color").getAsInt(), false, v -> send("color", v)));
            }
            addRenderableWidget(Button.builder(Component.translatable("penguteams.claims.panel.color"),
                            b -> Minecraft.getInstance().setScreen(new ColorPickScreen(this, targets)))
                    .bounds(x + W - 116, top(), 56, 20)
                    .tooltip(Tooltip.create(Component.translatable("penguteams.claims.panel.color_tip"))).build());
        }
        addRenderableWidget(Button.builder(Component.translatable("penguteams.claims.panel.market"), b -> MarketScreen.request())
                .bounds(x + W - 56, top(), 56, 20)
                .tooltip(Tooltip.create(Component.translatable("penguteams.claims.panel.market_tip"))).build());
    }

    private net.minecraft.util.FormattedCharSequence fit(Component text, int width) {
        if (font.width(text) <= width) {
            return text.getVisualOrderText();
        }
        net.minecraft.network.chat.FormattedText cut = font.substrByWidth(text, width - font.width("..."));
        return net.minecraft.locale.Language.getInstance().getVisualOrder(net.minecraft.network.chat.FormattedText.composite(cut, Component.literal("...")));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        int x = left();
        int y = top();
        JsonObject c = claim();
        if (c != null) {
            int color = (c.has("effectiveColor") ? c.get("effectiveColor").getAsInt() : c.get("color").getAsInt()) | 0xFF000000;
            g.fill(x, y + 2, x + 6, y + 10, color);
            int textW = W - 10 - (bool(c, "canColor") || bool(c, "canEdit") ? 120 : 60);
            g.drawString(font, fit(Component.literal(str(c, "displayName")).withStyle(ChatFormatting.BOLD), textW), x + 10, y + 2, 0xFFFFFF);
            Component owner = Component.translatable(bool(c, "personal") ? "penguteams.claims.panel.owner_personal" : "penguteams.claims.panel.owner_team", str(c, "team"));
            g.drawString(font, fit(owner, textW), x + 10, y + 13, 0xAAAAAA);
            Component info = Component.translatable("penguteams.claims.panel.info", c.get("chunks").getAsInt(), c.get("x").getAsInt(), c.get("z").getAsInt(),
                    Component.translatable("penguteams.claims.panel.trust_level." + str(c, "myTrust")));
            g.drawString(font, info, x + 10, y + 24, 0xAAAAAA);
            if (!bool(c, "canEdit")) {
                g.drawString(font, Component.translatable("penguteams.claims.panel.read_only").withStyle(ChatFormatting.GOLD), x, y + 35, 0xFFAA00);
            }
            if (c.has("trusted")) {
                int ty = y + 46 + ROW + 4 + ROW * 3;
                g.drawString(font, Component.translatable("penguteams.claims.panel.trusted_here").withStyle(ChatFormatting.GRAY), x, ty, 0xAAAAAA);
                ty += 10;
                if (playerBox != null) {
                    ty += ROW;
                }
                JsonArray trusted = c.getAsJsonArray("trusted");
                if (trusted.isEmpty()) {
                    g.drawString(font, Component.translatable("penguteams.claims.panel.nobody_trusted"), x, ty, 0x777777);
                }
                for (int i = trustPage * TRUST_PAGE; i < Math.min(trusted.size(), (trustPage + 1) * TRUST_PAGE); i++) {
                    JsonObject t = trusted.get(i).getAsJsonObject();
                    g.drawString(font, Component.literal(str(t, "name")).append(Component.literal("  ").append(levelName(str(t, "level"))).withStyle(ChatFormatting.GRAY)),
                            x, ty + (i % TRUST_PAGE) * 12, 0xFFFFFF);
                }
            }
        } else {
            g.drawString(font, Component.translatable("penguteams.claims.panel.wilderness").withStyle(ChatFormatting.BOLD), x, y + 2, 0xFFFFFF);
            g.drawString(font, Component.translatable("penguteams.claims.panel.wilderness_hint"), x, y + 14, 0xAAAAAA);
        }
        // allowance line above the bottom buttons
        if (data.has("allowance")) {
            JsonObject a = data.getAsJsonObject("allowance");
            Component line = a.has("team")
                    ? Component.translatable("penguteams.claims.panel.allowance_team", a.get("total").getAsInt(), a.get("personalUsed").getAsInt(),
                    a.get("contribution").getAsInt(), str(a, "team"), a.get("teamUsed").getAsInt(), a.get("teamLimit").getAsInt())
                    : Component.translatable("penguteams.claims.panel.allowance", a.get("personalUsed").getAsInt(), a.get("total").getAsInt());
            g.drawString(font, line, x, y + 222, 0xAAAAAA);
        }
        if (status != null) {
            List<net.minecraft.util.FormattedCharSequence> lines = font.split(status, W);
            int sy = y + 262;
            for (var l : lines.subList(0, Math.min(3, lines.size()))) {
                g.drawString(font, l, x, sy, statusOk ? 0x55FF55 : 0xFF5555);
                sy += 10;
            }
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static Component flagValue(String value, boolean teamDefault) {
        return switch (value) {
            case "allow" -> Component.translatable("penguteams.claims.panel.on").withStyle(ChatFormatting.GREEN);
            case "deny" -> Component.translatable("penguteams.claims.panel.off").withStyle(ChatFormatting.RED);
            default -> Component.translatable("penguteams.claims.panel.team_default",
                    Component.translatable(teamDefault ? "penguteams.claims.panel.on" : "penguteams.claims.panel.off")).withStyle(ChatFormatting.GRAY);
        };
    }

    private static Component levelName(String level) {
        return Component.translatable("penguteams.claims.panel.trust_level." + level);
    }

    private static int indexOf(String[] arr, String v) {
        for (int i = 0; i < arr.length; i++) {
            if (arr[i].equals(v)) {
                return i;
            }
        }
        return 0;
    }

    static String str(JsonObject o, String key) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
    }

    static boolean bool(JsonObject o, String key) {
        return o.has(key) && !o.get(key).isJsonNull() && o.get(key).getAsBoolean();
    }
}
