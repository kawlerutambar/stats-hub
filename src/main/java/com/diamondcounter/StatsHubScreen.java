package com.diamondcounter;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The Stats Hub menu: search any Minecraft stat, set a goal, and put it on screen. */
public class StatsHubScreen extends Screen {
    private static List<String[]> ALL;
    private static String searchText = "";
    private static int page = 0;
    private static String[] selected;

    private final Screen parent;
    private List<String[]> filtered = new ArrayList<>();
    private Button[] rows;
    private Button prev, next;
    private EditBox search, goalBox;
    private int rowCount, leftX, leftW, rightX, rightW, listTop = 90, shownCounters, hiddenCounters;

    public StatsHubScreen(Screen parent) {
        super(Component.literal("Stats Hub"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        if (ALL == null) ALL = DiamondCounterClient.allStats();
        leftX = 10;
        leftW = Math.min(260, this.width / 2);
        rightX = leftX + leftW + 12;
        rightW = Math.max(120, this.width - rightX - 10);
        rowCount = Math.max(3, Math.min(9, (this.height - 110) / 22));

        search = new EditBox(this.font, leftX, 26, leftW, 20, Component.literal("Search"));
        search.setValue(searchText);
        search.setResponder(s -> { searchText = s; page = 0; refreshRows(); });
        this.addRenderableWidget(search);

        rows = new Button[rowCount];
        for (int i = 0; i < rowCount; i++) {
            final int idx = i;
            rows[i] = Button.builder(Component.empty(), b -> pick(idx))
                    .bounds(leftX, 52 + i * 22, leftW, 20).build();
            this.addRenderableWidget(rows[i]);
        }
        int py = 52 + rowCount * 22;
        prev = Button.builder(Component.literal("<"), b -> { page--; refreshRows(); })
                .bounds(leftX, py, 40, 20).build();
        next = Button.builder(Component.literal(">"), b -> { page++; refreshRows(); })
                .bounds(leftX + leftW - 40, py, 40, 20).build();
        this.addRenderableWidget(prev);
        this.addRenderableWidget(next);

        goalBox = new EditBox(this.font, rightX, 26, rightW, 20, Component.literal("Goal"));
        goalBox.setValue("1000000");
        this.addRenderableWidget(goalBox);
        this.addRenderableWidget(Button.builder(Component.literal("Add / Update on screen"), b -> addSelected())
                .bounds(rightX, 50, rightW, 20).build());

        // ----- right column: numbered counter list, then the setting buttons (never overlapping) -----
        int btnH = 18, gap = 2;
        int settingsTop = this.height - 4 * (btnH + gap) - 4;
        listTop = 90;
        int maxRows = Math.max(1, (settingsTop - listTop - 12) / (btnH + gap));
        List<DiamondCounterClient.Tracker> list = DiamondCounterClient.trackers;
        shownCounters = Math.min(list.size(), maxRows);
        hiddenCounters = list.size() - shownCounters;
        for (int i = 0; i < shownCounters; i++) {
            final int idx = i;
            DiamondCounterClient.Tracker t = list.get(i);
            String text = (i + 1) + ". " + DiamondCounterClient.counterName(t.type(), t.value())
                    + "  -  goal " + String.format("%,d", t.goal());
            this.addRenderableWidget(Button.builder(Component.literal(fit(text, rightW - 14)), b -> {
                DiamondCounterClient.removeTracker(idx);
                this.rebuildWidgets();
            }).bounds(rightX, listTop + i * (btnH + gap), rightW, btnH).build());
        }

        int half = (rightW - 4) / 2;
        int y1 = settingsTop, y2 = y1 + btnH + gap, y3 = y2 + btnH + gap, y4 = y3 + btnH + gap;
        addToggle(rightX, y1, half, btnH, "Icons", DiamondCounterClient::iconsOn, DiamondCounterClient::toggleIcons);
        addToggle(rightX + half + 4, y1, half, btnH, "Mode text", DiamondCounterClient::modeLineOn, DiamondCounterClient::toggleModeLine);
        addToggle(rightX, y2, half, btnH, "Bar", DiamondCounterClient::barOn, DiamondCounterClient::toggleBar);
        addToggle(rightX + half + 4, y2, half, btnH, "Percent", DiamondCounterClient::percentOn, DiamondCounterClient::togglePercent);
        this.addRenderableWidget(Button.builder(
                Component.literal("Numbers: " + (DiamondCounterClient.shortOn() ? "Short" : "Full")), b -> {
                    DiamondCounterClient.toggleShort();
                    b.setMessage(Component.literal("Numbers: " + (DiamondCounterClient.shortOn() ? "Short" : "Full")));
                }).bounds(rightX, y3, half, btnH).build());
        this.addRenderableWidget(Button.builder(
                Component.literal("Count: " + DiamondCounterClient.modeName()), b -> {
                    DiamondCounterClient.toggleMode();
                    b.setMessage(Component.literal("Count: " + DiamondCounterClient.modeName()));
                }).bounds(rightX + half + 4, y3, half, btnH).build());
        this.addRenderableWidget(Button.builder(Component.literal("Done"), b -> this.onClose())
                .bounds(rightX, y4, rightW, btnH).build());

        refreshRows();
    }

    private void addToggle(int x, int y, int w, int h, String name,
                           java.util.function.BooleanSupplier state, Runnable toggle) {
        this.addRenderableWidget(Button.builder(
                Component.literal(name + ": " + (state.getAsBoolean() ? "ON" : "OFF")), b -> {
                    toggle.run();
                    b.setMessage(Component.literal(name + ": " + (state.getAsBoolean() ? "ON" : "OFF")));
                }).bounds(x, y, w, h).build());
    }

    /** Shortens text with "..." so it never runs outside its button. */
    private String fit(String text, int maxWidth) {
        if (this.font.width(text) <= maxWidth) return text;
        String s = text;
        while (s.length() > 1 && this.font.width(s + "...") > maxWidth) s = s.substring(0, s.length() - 1);
        return s + "...";
    }

    private void refreshRows() {
        String[] tokens = searchText.toLowerCase(Locale.ROOT).trim().split("\\s+");
        filtered = new ArrayList<>();
        for (String[] s : ALL) {
            String hay = s[2].toLowerCase(Locale.ROOT) + " " + s[1].toLowerCase(Locale.ROOT);
            boolean ok = true;
            for (String t : tokens) {
                if (!t.isEmpty() && !hay.contains(t)) { ok = false; break; }
            }
            if (ok) filtered.add(s);
        }
        int maxPage = Math.max(0, (filtered.size() - 1) / rowCount);
        page = Math.max(0, Math.min(page, maxPage));
        for (int i = 0; i < rowCount; i++) {
            int idx = page * rowCount + i;
            if (idx < filtered.size()) {
                rows[i].setMessage(Component.literal(filtered.get(idx)[2]));
                DiamondCounterClient.setFlag(rows[i], "visible", true);
            } else {
                DiamondCounterClient.setFlag(rows[i], "visible", false);
            }
        }
        DiamondCounterClient.setFlag(prev, "active", page > 0);
        DiamondCounterClient.setFlag(next, "active", page < maxPage);
    }

    private void pick(int rowIndex) {
        int idx = page * rowCount + rowIndex;
        if (idx >= 0 && idx < filtered.size()) selected = filtered.get(idx);
    }

    private void addSelected() {
        if (selected == null) return;
        long goal;
        try {
            goal = Long.parseLong(goalBox.getValue().replace(",", "").replace(" ", "").trim());
        } catch (Exception e) {
            return;
        }
        if (goal <= 0) return;
        DiamondCounterClient.setTracker(selected[0], selected[1], goal);
        this.rebuildWidgets();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        g.text(this.font, "Stats Hub  -  search any stat, click it, set a goal", leftX, 4, 0xFFFFFFFF, true);
        g.text(this.font, "Search:", leftX, 16, 0xFFAAAAAA, true);
        String sel = selected == null ? "Click a stat in the list" : "Selected: " + selected[2];
        g.text(this.font, sel, rightX, 4, 0xFF55FFFF, true);
        g.text(this.font, "Goal (a number):", rightX, 16, 0xFFAAAAAA, true);
        g.text(this.font, "On screen now (click one to remove it):", rightX, 76, 0xFFAAAAAA, true);
        if (shownCounters == 0) {
            g.text(this.font, "No counters yet. Click a stat on the left.", rightX, listTop + 4, 0xFF888888, true);
        } else if (hiddenCounters > 0) {
            g.text(this.font, "+" + hiddenCounters + " more (use a smaller GUI scale to see them)",
                    rightX, listTop + shownCounters * 20 + 2, 0xFF888888, true);
        }
        int py = 52 + rowCount * 22;
        g.text(this.font, "Page " + (page + 1) + "  -  " + filtered.size() + " stats", leftX + 48, py + 6, 0xFFAAAAAA, true);
    }

    @Override
    public void onClose() {
        DiamondCounterClient.openScreen(parent);
    }
}
