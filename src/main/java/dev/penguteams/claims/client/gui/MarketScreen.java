package dev.penguteams.claims.client.gui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.penguteams.claims.net.MarketRequestPayload;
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
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;

/**
 * In-game claim market ({@code /claimmarket}): browse claims for sale or rent and buy / rent them, put your own claims
 * on the market, confirm or cancel deals accepted on the web, and collect earnings. The server sends all data
 * ({@code MarketPanelPayload}) and does every action through the same code as the commands and the web panel; the
 * screen never decides anything itself. Every payment goes through a confirmation dialog that states the exact price,
 * and the server refuses it if the price changed in the meantime.
 */
public class MarketScreen extends Screen {
    private static final int W = 340;
    private static final int H = 250;
    private static final int ROW_H = 30;
    private static final int PER_PAGE = 5;

    private enum Tab { BROWSE, SELL, DEALS, EARNINGS }

    private JsonObject data;
    private Tab tab = Tab.BROWSE;
    private int page;
    /** The claim opened in the browse or sell tab ("teamId/region"), or null for the list. */
    @Nullable
    private String selected;
    private int periods = 1;
    // sell form drafts (kept across refreshes)
    private boolean formRent;
    private String formItem = "";
    private String formCount = "";
    private String formDays = "7";
    private String formPeriods = "4";
    @Nullable
    private String formFor;
    @Nullable
    private EditBox itemBox;
    @Nullable
    private EditBox countBox;
    @Nullable
    private EditBox daysBox;
    @Nullable
    private EditBox periodsBox;
    @Nullable
    private Component status;
    private boolean statusOk;
    private boolean waiting;

    public MarketScreen(JsonObject data) {
        super(Component.translatable("penguteams.claims.mgui.title"));
        this.data = data;
        if (arr("deals").size() > 0) {
            tab = Tab.DEALS;
        }
    }

    /** Called for every market payload: opens the screen, or refreshes it when it is open. */
    public static void receive(String json) {
        JsonObject o;
        try {
            o = JsonParser.parseString(json).getAsJsonObject();
        } catch (RuntimeException ex) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof MarketScreen screen) {
            screen.update(o);
        } else if (mc.screen instanceof ConfirmScreen && lastOpen != null) {
            lastOpen.update(o); // the answer arrived while a confirm dialog of ours is up
        } else if (bool(o, "open")) {
            mc.setScreen(new MarketScreen(o));
        }
    }

    @Nullable
    private static MarketScreen lastOpen;

    @Override
    protected void init() {
        lastOpen = this;
        saveDrafts();
        int x = left();
        int y = top();
        // tabs
        Tab[] tabs = Tab.values();
        int tw = (W - 3 * 4) / 4;
        for (int i = 0; i < tabs.length; i++) {
            Tab t = tabs[i];
            Component label = switch (t) {
                case BROWSE -> Component.translatable("penguteams.claims.mgui.tab.browse");
                case SELL -> Component.translatable("penguteams.claims.mgui.tab.sell");
                case DEALS -> Component.translatable("penguteams.claims.mgui.tab.deals", String.valueOf(arr("deals").size()));
                case EARNINGS -> Component.translatable("penguteams.claims.mgui.tab.earnings", String.valueOf(arr("payouts").size()));
            };
            Button b = Button.builder(label, btn -> {
                tab = t;
                page = 0;
                selected = null;
                status = null;
                rebuildWidgets();
            }).bounds(x + i * (tw + 4), y + 14, tw, 20).build();
            b.active = tab != t;
            addRenderableWidget(b);
        }
        itemBox = countBox = daysBox = periodsBox = null;
        if (!bool(data, "enabled")) {
            addBottom(x);
            return;
        }
        switch (tab) {
            case BROWSE -> initBrowse(x, y + 42);
            case SELL -> initSell(x, y + 42);
            case DEALS -> initDeals(x, y + 42);
            case EARNINGS -> initEarnings(x, y + 42);
        }
        addBottom(x);
    }

    private void addBottom(int x) {
        int by = top() + H - 20;
        addRenderableWidget(Button.builder(Component.translatable("penguteams.claims.mgui.refresh"), b -> send("info", new JsonObject()))
                .bounds(x, by, 80, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose()).bounds(x + W - 80, by, 80, 20).build());
    }

    // ---------------------------------------------------------------- browse

    private List<JsonObject> browseRows() {
        List<JsonObject> rows = new ArrayList<>();
        for (JsonElement e : arr("rentals")) {
            rows.add(e.getAsJsonObject());
        }
        for (JsonElement e : arr("offers")) {
            rows.add(e.getAsJsonObject());
        }
        return rows;
    }

    private void initBrowse(int x, int y) {
        JsonObject sel = find(browseRows(), selected);
        if (selected != null && sel != null && sel.has("listing")) {
            initOffer(x, y, sel);
            return;
        }
        selected = null;
        List<JsonObject> rows = browseRows();
        pager(x, rows.size());
        for (int i = page * PER_PAGE, n = 0; i < Math.min(rows.size(), (page + 1) * PER_PAGE); i++, n++) {
            JsonObject c = rows.get(i);
            JsonObject l = c.getAsJsonObject("listing");
            boolean rental = isMyRental(c);
            Component label;
            boolean active = true;
            if (bool(l, "held")) {
                label = Component.translatable("penguteams.claims.mgui.reserved");
                active = false;
            } else if (rental) {
                label = Component.translatable("penguteams.claims.mgui.extend");
                active = l.get("periodsLeft").getAsInt() > 0;
            } else {
                label = Component.translatable("rent".equals(str(l, "kind")) ? "penguteams.claims.mgui.rent" : "penguteams.claims.mgui.buy");
            }
            String key = key(c);
            Button b = Button.builder(label, btn -> {
                selected = key;
                periods = 1;
                status = null;
                rebuildWidgets();
            }).bounds(x + W - 70, y + n * ROW_H + 4, 70, 20).build();
            b.active = active;
            addRenderableWidget(b);
        }
    }

    private boolean isMyRental(JsonObject c) {
        for (JsonElement e : arr("rentals")) {
            if (key(e.getAsJsonObject()).equals(key(c))) {
                return true;
            }
        }
        return false;
    }

    private void initOffer(int x, int y, JsonObject c) {
        JsonObject l = c.getAsJsonObject("listing");
        boolean rent = "rent".equals(str(l, "kind"));
        int maxPeriods = Math.max(1, l.get("periodsLeft").getAsInt());
        periods = Math.max(1, Math.min(periods, maxPeriods));
        int ry = y + 66;
        if (rent) {
            Button minus = Button.builder(Component.literal("-"), b -> { periods--; rebuildWidgets(); }).bounds(x + 120, ry, 20, 20).build();
            Button plus = Button.builder(Component.literal("+"), b -> { periods++; rebuildWidgets(); }).bounds(x + 176, ry, 20, 20).build();
            minus.active = periods > 1;
            plus.active = periods < maxPeriods;
            addRenderableWidget(minus);
            addRenderableWidget(plus);
        }
        int total = l.get("count").getAsInt() * (rent ? periods : 1);
        int have = l.get("have").getAsInt();
        String price = total + " × " + str(l, "itemName");
        Component payLabel = Component.translatable(rent ? "penguteams.claims.mgui.pay_rent" : "penguteams.claims.mgui.pay_buy", price);
        Button pay = Button.builder(payLabel, b -> {
            Minecraft mc = Minecraft.getInstance();
            int chosen = periods;
            String terms = str(l, "terms");
            Component title = Component.translatable(rent ? "penguteams.claims.mgui.confirm_rent_title" : "penguteams.claims.mgui.confirm_buy_title", str(c, "name"));
            Component text = rent
                    ? Component.translatable("penguteams.claims.mgui.confirm_rent_text", price, String.valueOf(chosen * l.get("periodDays").getAsInt()))
                    : Component.translatable("penguteams.claims.mgui.confirm_buy_text", price, String.valueOf(c.get("chunks").getAsInt()));
            mc.setScreen(new ConfirmScreen(yes -> {
                mc.setScreen(this);
                if (yes) {
                    JsonObject a = ids(c);
                    a.addProperty("periods", chosen);
                    a.addProperty("terms", terms);
                    send("buy", a);
                }
            }, title, text));
        }).bounds(x, y + 96, W - 84, 20).build();
        pay.active = have >= total && !bool(l, "held") && (!rent || l.get("periodsLeft").getAsInt() > 0) && !waiting;
        if (have < total) {
            pay.setTooltip(Tooltip.create(Component.translatable("penguteams.claims.mgui.need_items", price, String.valueOf(have))));
        }
        addRenderableWidget(pay);
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> { selected = null; status = null; rebuildWidgets(); })
                .bounds(x + W - 80, y + 96, 80, 20).build());
    }

    // ---------------------------------------------------------------- sell

    private List<JsonObject> ownRows() {
        List<JsonObject> rows = new ArrayList<>();
        for (JsonElement e : arr("own")) {
            rows.add(e.getAsJsonObject());
        }
        // the claim you stand in first
        rows.sort((a, b) -> Boolean.compare(bool(b, "here"), bool(a, "here")));
        return rows;
    }

    private void initSell(int x, int y) {
        JsonObject sel = find(ownRows(), selected);
        if (selected != null && sel != null) {
            initForm(x, y, sel);
            return;
        }
        selected = null;
        List<JsonObject> rows = ownRows();
        pager(x, rows.size());
        for (int i = page * PER_PAGE, n = 0; i < Math.min(rows.size(), (page + 1) * PER_PAGE); i++, n++) {
            JsonObject c = rows.get(i);
            String key = key(c);
            boolean listed = c.has("listing") && bool(c.getAsJsonObject("listing"), "open");
            addRenderableWidget(Button.builder(Component.translatable(listed ? "penguteams.claims.mgui.edit" : "penguteams.claims.mgui.sell"), b -> {
                selected = key;
                formFor = null; // load the form from this claim
                status = null;
                rebuildWidgets();
            }).bounds(x + W - 70, y + n * ROW_H + 4, 70, 20).build());
        }
    }

    private void initForm(int x, int y, JsonObject c) {
        JsonObject l = c.has("listing") ? c.getAsJsonObject("listing") : null;
        String key = key(c);
        if (!key.equals(formFor)) {
            formFor = key;
            if (l != null) {
                formRent = "rent".equals(str(l, "kind"));
                formItem = str(l, "item");
                formCount = String.valueOf(l.get("count").getAsInt());
                formDays = String.valueOf(l.get("periodDays").getAsInt());
                formPeriods = String.valueOf(l.get("maxPeriods").getAsInt());
            } else {
                formRent = false;
                formItem = str(data, "heldItem").isEmpty() ? "minecraft:diamond" : str(data, "heldItem");
                formCount = "";
                formDays = "7";
                formPeriods = "4";
            }
        }
        boolean rented = l != null && bool(l, "rented");
        int fy = y + 26;
        Button kind = Button.builder(Component.translatable(formRent ? "penguteams.claims.mgui.kind_rent" : "penguteams.claims.mgui.kind_sale"), b -> {
            saveDrafts();
            formRent = !formRent;
            rebuildWidgets();
        }).bounds(x + 90, fy, 120, 20).tooltip(Tooltip.create(Component.translatable("penguteams.claims.mgui.kind_tip"))).build();
        kind.active = !rented; // a rented claim can only change its rent terms
        addRenderableWidget(kind);
        fy += 24;
        itemBox = new EditBox(font, x + 90, fy, 150, 18, Component.translatable("penguteams.claims.mgui.item"));
        itemBox.setMaxLength(100);
        itemBox.setValue(formItem);
        itemBox.setHint(Component.literal("minecraft:diamond").withStyle(ChatFormatting.DARK_GRAY));
        addRenderableWidget(itemBox);
        Button heldBtn = Button.builder(Component.translatable("penguteams.claims.mgui.use_held"), b -> {
            saveDrafts();
            formItem = str(data, "heldItem");
            rebuildWidgets();
        }).bounds(x + 244, fy - 1, 96, 20).build();
        heldBtn.active = !str(data, "heldItem").isEmpty();
        addRenderableWidget(heldBtn);
        fy += 24;
        countBox = numberBox(x + 90, fy, formCount, Component.translatable("penguteams.claims.mgui.price"));
        fy += 24;
        if (formRent) {
            daysBox = numberBox(x + 90, fy, formDays, Component.translatable("penguteams.claims.mgui.days"));
            periodsBox = numberBox(x + 250, fy, formPeriods, Component.translatable("penguteams.claims.mgui.max_periods"));
        }
        int by = y + 128;
        boolean listed = l != null && bool(l, "open");
        Button put = Button.builder(Component.translatable(listed ? "penguteams.claims.mgui.update" : "penguteams.claims.mgui.put_on_market"), b -> {
            saveDrafts();
            JsonObject a = ids(c);
            a.addProperty("kind", formRent ? "rent" : "sale");
            a.addProperty("item", formItem.trim());
            a.addProperty("count", parse(formCount));
            a.addProperty("days", parse(formDays));
            a.addProperty("periods", parse(formPeriods));
            send("list", a);
        }).bounds(x, by, 130, 20).build();
        put.active = !waiting;
        addRenderableWidget(put);
        Button off = Button.builder(Component.translatable("penguteams.claims.mgui.take_off"), b -> send("unlist", ids(c))).bounds(x + 134, by, 120, 20).build();
        off.active = listed && !waiting;
        addRenderableWidget(off);
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> { saveDrafts(); selected = null; status = null; rebuildWidgets(); })
                .bounds(x + W - 80, by, 80, 20).build());
    }

    private EditBox numberBox(int x, int y, String value, Component label) {
        EditBox box = new EditBox(font, x, y, 60, 18, label);
        box.setMaxLength(5);
        box.setFilter(s -> s.chars().allMatch(Character::isDigit));
        box.setValue(value);
        addRenderableWidget(box);
        return box;
    }

    private void saveDrafts() {
        if (itemBox != null) {
            formItem = itemBox.getValue();
        }
        if (countBox != null) {
            formCount = countBox.getValue();
        }
        if (daysBox != null) {
            formDays = daysBox.getValue();
        }
        if (periodsBox != null) {
            formPeriods = periodsBox.getValue();
        }
    }

    // ---------------------------------------------------------------- deals

    private void initDeals(int x, int y) {
        JsonArray deals = arr("deals");
        pager(x, deals.size());
        for (int i = page * PER_PAGE, n = 0; i < Math.min(deals.size(), (page + 1) * PER_PAGE); i++, n++) {
            JsonObject d = deals.get(i).getAsJsonObject();
            int id = d.get("id").getAsInt();
            boolean valid = bool(d, "valid");
            int ry = y + n * ROW_H + 4;
            if (valid) {
                int need = d.get("need").getAsInt();
                int have = d.get("have").getAsInt();
                Button confirm = Button.builder(Component.translatable("penguteams.claims.mgui.confirm"), b -> {
                    Minecraft mc = Minecraft.getInstance();
                    mc.setScreen(new ConfirmScreen(yes -> {
                        mc.setScreen(this);
                        if (yes) {
                            JsonObject a = new JsonObject();
                            a.addProperty("deal", id);
                            send("confirm", a);
                        }
                    }, Component.translatable(bool(d, "rent") ? "penguteams.claims.mgui.confirm_rent_title" : "penguteams.claims.mgui.confirm_buy_title", str(d, "claim")),
                            Component.translatable("penguteams.claims.mgui.confirm_deal_text", str(d, "price"))));
                }).bounds(x + W - 134, ry, 70, 20).build();
                confirm.active = have >= need && !waiting;
                if (have < need) {
                    confirm.setTooltip(Tooltip.create(Component.translatable("penguteams.claims.mgui.need_items", str(d, "price"), String.valueOf(have))));
                }
                addRenderableWidget(confirm);
            }
            Button cancel = Button.builder(Component.translatable(valid ? "gui.cancel" : "penguteams.claims.mgui.dismiss"), b -> {
                JsonObject a = new JsonObject();
                a.addProperty("deal", id);
                send("cancel", a);
            }).bounds(x + W - 60, ry, 60, 20).build();
            cancel.active = !waiting;
            addRenderableWidget(cancel);
        }
    }

    // ---------------------------------------------------------------- earnings

    private void initEarnings(int x, int y) {
        Button collect = Button.builder(Component.translatable("penguteams.claims.mgui.collect"), b -> send("collect", new JsonObject()))
                .bounds(x + W - 110, y, 110, 20).build();
        collect.active = arr("payouts").size() > 0 && !waiting;
        addRenderableWidget(collect);
    }

    // ---------------------------------------------------------------- rendering

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        int x = left();
        int y = top();
        g.drawString(font, Component.translatable("penguteams.claims.mgui.title").withStyle(ChatFormatting.BOLD), x, y, 0xFFFFFF);
        int cy = y + 42;
        if (!bool(data, "enabled")) {
            g.drawString(font, Component.translatable("penguteams.claims.market.disabled"), x, cy, 0xFF5555);
        } else {
            switch (tab) {
                case BROWSE -> renderBrowse(g, x, cy);
                case SELL -> renderSell(g, x, cy);
                case DEALS -> renderDeals(g, x, cy);
                case EARNINGS -> renderEarnings(g, x, cy);
            }
        }
        if (status != null) {
            List<FormattedCharSequence> lines = font.split(status, W);
            int sy = y + H - 46;
            for (FormattedCharSequence l : lines.subList(0, Math.min(2, lines.size()))) {
                g.drawString(font, l, x, sy, statusOk ? 0x55FF55 : 0xFF5555);
                sy += 10;
            }
        }
    }

    private void renderBrowse(GuiGraphics g, int x, int y) {
        JsonObject sel = find(browseRows(), selected);
        if (sel != null && sel.has("listing")) {
            renderOffer(g, x, y, sel);
            return;
        }
        List<JsonObject> rows = browseRows();
        if (rows.isEmpty()) {
            g.drawString(font, Component.translatable("penguteams.claims.market.empty"), x, y + 4, 0x999999);
            return;
        }
        for (int i = page * PER_PAGE, n = 0; i < Math.min(rows.size(), (page + 1) * PER_PAGE); i++, n++) {
            JsonObject c = rows.get(i);
            JsonObject l = c.getAsJsonObject("listing");
            int ry = y + n * ROW_H;
            g.drawString(font, claimTitle(c), x, ry + 2, 0xFFFFFF);
            MutableComponent line;
            if (isMyRental(c)) {
                line = Component.translatable("penguteams.claims.mgui.your_rental", time(l.get("left").getAsLong()));
            } else if ("rent".equals(str(l, "kind"))) {
                line = Component.translatable("penguteams.claims.mgui.for_rent", priceOf(l), String.valueOf(l.get("periodDays").getAsInt()));
            } else {
                line = Component.translatable("penguteams.claims.mgui.for_sale", priceOf(l));
            }
            if (bool(l, "held")) {
                line.append(" · ").append(Component.translatable("penguteams.claims.mgui.reserved_for", time(l.get("heldLeft").getAsLong())));
            }
            g.drawString(font, line, x, ry + 13, isMyRental(c) ? 0x55FFFF : 0xFFDD55);
            g.drawString(font, Component.literal(place(c)), x, ry + 22, 0x777777);
        }
    }

    private void renderOffer(GuiGraphics g, int x, int y, JsonObject c) {
        JsonObject l = c.getAsJsonObject("listing");
        boolean rent = "rent".equals(str(l, "kind"));
        g.drawString(font, claimTitle(c), x, y, 0xFFFFFF);
        g.drawString(font, Component.literal(place(c)), x, y + 11, 0x999999);
        g.drawString(font, Component.translatable("penguteams.claims.mgui.seller_terms", rent
                ? Component.translatable("penguteams.claims.mgui.for_rent", priceOf(l), String.valueOf(l.get("periodDays").getAsInt()))
                : Component.translatable("penguteams.claims.mgui.for_sale", priceOf(l))), x, y + 26, 0xFFDD55);
        g.drawString(font, Component.translatable(rent ? "penguteams.claims.mgui.rent_explain" : "penguteams.claims.mgui.buy_explain"), x, y + 38, 0xAAAAAA);
        if (rent) {
            int days = periods * l.get("periodDays").getAsInt();
            g.drawString(font, Component.translatable("penguteams.claims.mgui.periods"), x, y + 72, 0xFFFFFF);
            g.drawCenteredString(font, Component.translatable("penguteams.claims.mgui.days_n", String.valueOf(days)), x + 158, y + 72, 0xFFFFFF);
            g.drawString(font, Component.translatable("penguteams.claims.mgui.max_ahead", String.valueOf(l.get("periodsLeft").getAsInt() * l.get("periodDays").getAsInt())),
                    x + 204, y + 72, 0x999999);
        }
        int total = l.get("count").getAsInt() * (rent ? periods : 1);
        int have = l.get("have").getAsInt();
        g.drawString(font, Component.translatable("penguteams.claims.mgui.you_have", String.valueOf(have), str(l, "itemName"), String.valueOf(total)),
                x, y + 122, have >= total ? 0x55FF55 : 0xFF5555);
        if (bool(l, "held")) {
            g.drawString(font, Component.translatable("penguteams.claims.mgui.reserved_for", time(l.get("heldLeft").getAsLong())), x, y + 134, 0xFFAA00);
        }
    }

    private void renderSell(GuiGraphics g, int x, int y) {
        JsonObject sel = find(ownRows(), selected);
        if (sel != null) {
            renderForm(g, x, y, sel);
            return;
        }
        List<JsonObject> rows = ownRows();
        if (rows.isEmpty()) {
            g.drawString(font, Component.translatable("penguteams.claims.mgui.no_own"), x, y + 4, 0x999999);
            return;
        }
        for (int i = page * PER_PAGE, n = 0; i < Math.min(rows.size(), (page + 1) * PER_PAGE); i++, n++) {
            JsonObject c = rows.get(i);
            int ry = y + n * ROW_H;
            MutableComponent title = claimTitle(c);
            if (bool(c, "here")) {
                title.append(Component.translatable("penguteams.claims.mgui.here").withStyle(ChatFormatting.GREEN));
            }
            g.drawString(font, title, x, ry + 2, 0xFFFFFF);
            g.drawString(font, statusOf(c), x, ry + 13, 0xFFDD55);
            g.drawString(font, Component.literal(place(c)), x, ry + 22, 0x777777);
        }
    }

    private void renderForm(GuiGraphics g, int x, int y, JsonObject c) {
        g.drawString(font, claimTitle(c), x, y, 0xFFFFFF);
        g.drawString(font, statusOf(c), x, y + 11, 0xFFDD55);
        g.drawString(font, Component.translatable("penguteams.claims.mgui.kind"), x, y + 32, 0xFFFFFF);
        g.drawString(font, Component.translatable("penguteams.claims.mgui.item"), x, y + 55, 0xFFFFFF);
        g.drawString(font, Component.translatable(formRent ? "penguteams.claims.mgui.price_rent" : "penguteams.claims.mgui.price"), x, y + 79, 0xFFFFFF);
        g.drawString(font, Component.translatable("penguteams.claims.mgui.price_max", String.valueOf(data.get("maxPrice").getAsInt())), x + 156, y + 79, 0x777777);
        if (formRent) {
            g.drawString(font, Component.translatable("penguteams.claims.mgui.days"), x, y + 103, 0xFFFFFF);
            g.drawString(font, Component.translatable("penguteams.claims.mgui.max_periods"), x + 160, y + 103, 0xFFFFFF);
        }
        g.drawString(font, Component.translatable(formRent ? "penguteams.claims.mgui.rent_owner_hint" : "penguteams.claims.mgui.sale_owner_hint"), x, y + 152, 0x999999);
    }

    private void renderDeals(GuiGraphics g, int x, int y) {
        JsonArray deals = arr("deals");
        if (deals.isEmpty()) {
            g.drawString(font, Component.translatable("penguteams.claims.mgui.no_deals"), x, y + 4, 0x999999);
            g.drawString(font, Component.translatable("penguteams.claims.mgui.deals_hint"), x, y + 16, 0x777777);
            return;
        }
        for (int i = page * PER_PAGE, n = 0; i < Math.min(deals.size(), (page + 1) * PER_PAGE); i++, n++) {
            JsonObject d = deals.get(i).getAsJsonObject();
            int ry = y + n * ROW_H;
            g.drawString(font, Component.literal(str(d, "claim")).withStyle(ChatFormatting.BOLD), x, ry + 2, 0xFFFFFF);
            if (bool(d, "valid")) {
                g.drawString(font, Component.translatable(bool(d, "rent") ? "penguteams.claims.mgui.deal_rent" : "penguteams.claims.mgui.deal_buy", str(d, "price")), x, ry + 13, 0xFFDD55);
                int need = d.get("need").getAsInt();
                int have = d.get("have").getAsInt();
                g.drawString(font, Component.translatable("penguteams.claims.mgui.deal_left", time(d.get("left").getAsLong()), String.valueOf(have), String.valueOf(need)),
                        x, ry + 22, have >= need ? 0x77AA77 : 0xCC6666);
            } else {
                g.drawString(font, Component.translatable("penguteams.claims.mgui.deal_gone"), x, ry + 13, 0xFF7755);
            }
        }
    }

    private void renderEarnings(GuiGraphics g, int x, int y) {
        JsonArray payouts = arr("payouts");
        g.drawString(font, Component.translatable("penguteams.claims.mgui.earnings"), x, y + 6, 0xFFFFFF);
        int ey = y + 24;
        if (payouts.isEmpty()) {
            g.drawString(font, Component.translatable("penguteams.claims.market.nothing_to_collect"), x, ey, 0x999999);
            ey += 12;
        }
        for (int i = 0; i < Math.min(5, payouts.size()); i++) {
            JsonObject p = payouts.get(i).getAsJsonObject();
            g.drawString(font, Component.literal("• " + p.get("count").getAsLong() + " × " + str(p, "itemName")), x, ey, 0x55FF55);
            ey += 11;
        }
        if (payouts.size() > 5) {
            g.drawString(font, Component.translatable("penguteams.claims.mgui.more", String.valueOf(payouts.size() - 5)), x, ey, 0x999999);
            ey += 11;
        }
        ey += 6;
        g.drawString(font, Component.translatable("penguteams.claims.mgui.activity"), x, ey, 0xFFFFFF);
        ey += 12;
        JsonArray log = arr("log");
        if (log.isEmpty()) {
            g.drawString(font, Component.translatable("penguteams.claims.mgui.no_activity"), x, ey, 0x999999);
        }
        int limit = top() + H - 50;
        for (JsonElement e : log) {
            JsonObject j = e.getAsJsonObject();
            Component line = Component.literal(time(j.get("ago").getAsLong()) + "  ").withStyle(ChatFormatting.DARK_GRAY)
                    .append(Component.literal(str(j, "text")).withStyle(ChatFormatting.GRAY));
            for (FormattedCharSequence l : font.split(line, W)) {
                if (ey > limit) {
                    return;
                }
                g.drawString(font, l, x, ey, 0xAAAAAA);
                ey += 10;
            }
        }
    }

    // ---------------------------------------------------------------- helpers

    private void pager(int x, int total) {
        int pages = Math.max(1, (total + PER_PAGE - 1) / PER_PAGE);
        page = Math.max(0, Math.min(page, pages - 1));
        if (pages > 1) {
            int py = top() + H - 20;
            Button prev = Button.builder(Component.literal("<"), b -> { page--; rebuildWidgets(); }).bounds(x + W / 2 - 46, py, 20, 20).build();
            Button next = Button.builder(Component.literal(">"), b -> { page++; rebuildWidgets(); }).bounds(x + W / 2 + 26, py, 20, 20).build();
            prev.active = page > 0;
            next.active = page < pages - 1;
            addRenderableWidget(prev);
            addRenderableWidget(next);
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        int x = left();
        int y = top();
        if (tab != Tab.EARNINGS && selected == null) {
            int pages = Math.max(1, (rowCount() + PER_PAGE - 1) / PER_PAGE);
            if (pages > 1) {
                g.drawCenteredString(font, (page + 1) + " / " + pages, x + W / 2, y + H - 14, 0xAAAAAA);
            }
        }
    }

    private int rowCount() {
        return switch (tab) {
            case BROWSE -> browseRows().size();
            case SELL -> ownRows().size();
            case DEALS -> arr("deals").size();
            case EARNINGS -> 0;
        };
    }

    private void send(String action, JsonObject args) {
        waiting = true;
        NetworkHelper.sendToServer(new MarketRequestPayload(action, args.toString(), false));
        rebuildWidgets();
    }

    private void update(JsonObject o) {
        saveDrafts();
        data = o;
        waiting = false;
        if (o.has("message")) {
            status = Component.literal(str(o, "message"));
            statusOk = bool(o, "ok");
            if (statusOk && selected != null && tab == Tab.BROWSE) {
                selected = null; // bought / rented: back to the list
            }
            if (statusOk && tab == Tab.SELL) {
                formFor = null; // reload the form from what the server saved
            }
        }
        if (Minecraft.getInstance().screen == this) {
            rebuildWidgets();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Opens the market screen (asks the server for the data). */
    public static void request() {
        NetworkHelper.sendToServer(new MarketRequestPayload("info", "", true));
    }

    private MutableComponent claimTitle(JsonObject c) {
        return Component.literal(str(c, "name")).withStyle(ChatFormatting.BOLD)
                .append(Component.literal("  " + str(c, "owner")).withStyle(s -> s.withBold(false).withColor(ChatFormatting.GRAY)));
    }

    private static String place(JsonObject c) {
        return Component.translatable("penguteams.claims.mgui.place", String.valueOf(c.get("chunks").getAsInt()), str(c, "dim"),
                String.valueOf(c.get("x").getAsInt()), String.valueOf(c.get("z").getAsInt())).getString();
    }

    private static Component statusOf(JsonObject c) {
        if (!c.has("listing")) {
            return Component.translatable("penguteams.claims.mgui.not_listed");
        }
        JsonObject l = c.getAsJsonObject("listing");
        MutableComponent s;
        if (bool(l, "rented")) {
            s = Component.translatable("penguteams.claims.mgui.rented_by", str(l, "renter"), time(l.get("left").getAsLong()));
            if (!bool(l, "open")) {
                return s.append(Component.translatable("penguteams.claims.mgui.not_relisting"));
            }
            return s;
        }
        if (!bool(l, "open")) {
            return Component.translatable("penguteams.claims.mgui.not_listed");
        }
        s = "rent".equals(str(l, "kind"))
                ? Component.translatable("penguteams.claims.mgui.for_rent", priceOf(l), String.valueOf(l.get("periodDays").getAsInt()))
                : Component.translatable("penguteams.claims.mgui.for_sale", priceOf(l));
        if (!str(l, "heldFor").isEmpty()) {
            s.append(" · ").append(Component.translatable("penguteams.claims.mgui.held_by", str(l, "heldFor"), time(l.get("heldLeft").getAsLong())));
        }
        return s;
    }

    private static String priceOf(JsonObject l) {
        return l.get("count").getAsInt() + " × " + str(l, "itemName");
    }

    static String time(long seconds) {
        long m = Math.max(0L, seconds) / 60L;
        if (m < 60L) {
            return Math.max(1L, m) + "m";
        }
        long h = m / 60L;
        if (h < 48L) {
            return h + "h " + (m % 60L) + "m";
        }
        return (h / 24L) + "d " + (h % 24L) + "h";
    }

    private static String key(JsonObject c) {
        return str(c, "team") + "/" + c.get("region").getAsInt();
    }

    private static JsonObject ids(JsonObject c) {
        JsonObject a = new JsonObject();
        a.addProperty("team", str(c, "team"));
        a.addProperty("region", c.get("region").getAsInt());
        return a;
    }

    @Nullable
    private static JsonObject find(List<JsonObject> rows, @Nullable String key) {
        if (key == null) {
            return null;
        }
        for (JsonObject c : rows) {
            if (key(c).equals(key)) {
                return c;
            }
        }
        return null;
    }

    private static int parse(String s) {
        try {
            return s.isBlank() ? 0 : Integer.parseInt(s.trim());
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    private JsonArray arr(String k) {
        return data.has(k) && data.get(k).isJsonArray() ? data.getAsJsonArray(k) : new JsonArray();
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return Math.max(6, (height - H) / 2);
    }

    static String str(JsonObject o, String key) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
    }

    static boolean bool(JsonObject o, String key) {
        return o.has(key) && !o.get(key).isJsonNull() && o.get(key).getAsBoolean();
    }
}
