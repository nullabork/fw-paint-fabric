package co.fax.wang;

import co.fax.wang.config.ConfigManager;
import co.fax.wang.config.GradientConfig;
import co.fax.wang.config.QuickSnapshot;
import co.fax.wang.palette.Palette;
import co.fax.wang.palette.PaletteKind;
import co.fax.wang.palette.PaletteStore;
import co.fax.wang.ui.Ui;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Quick select: held open by the quick-select key (default G) to change what you paint without
 * leaving the world. It is the Paint screen's four lines laid side by side and read left to
 * right — paint with · the block, palette or pattern · placed as · options — each column in its
 * area's accent, so there is one thing to learn. Clicking anything applies it at once and the
 * panel stays open; letting go of the key (or Esc) closes it.
 *
 * <p>The options column lists only what the current selection uses. The palette in use opens to
 * name the blocks you are missing. The Recent bar along the bottom holds whole set-ups
 * ({@link QuickRecent}): clicking one puts every column back to it.
 */
public class QuickSelectScreen extends Screen {

    private static final int BAR_H = 22, ROW_H = 15, CAP_H = 14, DESC_H = 16, RECENT_H = 34, TILE = 18;
    private static final double[] FLEX = {0.8, 1.2, 1.1, 1.35};
    private static final PaintType[] PAINTS = {PaintType.SOLID, PaintType.GRADIENT, PaintType.NOISE, PaintType.PATTERN};
    private static final SolidMatch[] MATCHES =
            {SolidMatch.SELECTED, SolidMatch.EXACT, SolidMatch.CLOSEST_COLOR, SolidMatch.CLOSEST_BRIGHTNESS};
    private static final int ITEM_TEXT = 0xFFC5CAD6;

    /** The mod's own font; hides the game's on purpose so every {@code this.font} here uses it. */
    private final Font font = Ui.font();

    private record Hit(int x, int y, int w, int h, Runnable left, Runnable right) {}
    private record SolidBlock(String id, ItemStack stack, int rgb, boolean missing) {}

    private final List<Hit> hits = new ArrayList<>();
    private int px, py, pw, ph;
    private final int[] colX = new int[4], colW = new int[4];
    private String hoverDesc;
    private int usingScroll, usingContentH;
    private int recentScroll, recentContentW;

    public QuickSelectScreen() {
        super(Component.literal("FW Paint — quick select"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void layout() {
        pw = Math.max(280, Math.min(660, this.width - 16));
        ph = Math.max(180, Math.min(290, this.height - 16));
        px = (this.width - pw) / 2;
        py = Math.max(8, (this.height - ph) / 2 - 6);
        double total = 0;
        for (double f : FLEX) total += f;
        int x = px;
        for (int i = 0; i < 4; i++) {
            colX[i] = x;
            colW[i] = i == 3 ? px + pw - x : (int) Math.round(pw * FLEX[i] / total);
            x += colW[i];
        }
    }

    private int bodyTop() { return py + BAR_H + 1; }
    private int bodyBottom() { return py + ph - DESC_H - RECENT_H; }

    // ---- rendering ----------------------------------------------------------------------------------

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX(), mouseY = g.mouseY();
        // No super call: there are no widgets, and the world should stay visible behind the dim.
        this.width = g.guiWidth();
        this.height = g.guiHeight();
        layout();
        hits.clear();
        hoverDesc = null;
        g.fill(0, 0, this.width, this.height, 0x80000000);
        Ui.roundRect(g, px, py, pw, ph, 5, Ui.PANEL_BG);
        renderHeader(g, mouseX, mouseY);
        GradientConfig cfg = ConfigManager.get();
        for (int i = 1; i < 4; i++) g.fill(colX[i], bodyTop(), colX[i] + 1, bodyBottom(), Ui.LINE);
        renderPaintColumn(g, cfg, mouseX, mouseY);
        renderUsingColumn(g, cfg, mouseX, mouseY);
        renderPlacedColumn(g, cfg, mouseX, mouseY);
        renderOptionsColumn(g, cfg, mouseX, mouseY);
        renderDescription(g, cfg);
        renderRecent(g, mouseX, mouseY);
    }

    private void renderHeader(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        g.fill(px, py + BAR_H, px + pw, py + BAR_H + 1, Ui.LINE);
        int ty = py + (BAR_H - this.font.lineHeight) / 2 + 1;
        Ui.text(g, this.font, "§lFW Paint", px + 10, ty, Ui.TEXT);
        int tx = px + 10 + this.font.width("§lFW Paint") + 6;
        Ui.text(g, this.font, "· quick select", tx, ty, Ui.HINT);
        String[] tabs = GradientScreen.barTabNames();
        int x = px + pw - 10;
        for (int i = tabs.length - 1; i >= 0; i--) {
            int w = this.font.width(tabs[i]);
            x -= w;
            boolean hover = Ui.inside(mouseX, mouseY, x - 3, py, w + 6, BAR_H);
            Ui.text(g, this.font, tabs[i], x, ty, hover ? Ui.TEXT : Ui.HINT);
            int index = i;
            hits.add(new Hit(x - 3, py, w + 6, BAR_H, () -> {
                if (this.minecraft != null) this.minecraft.setScreenAndShow(GradientScreen.atBarTab(index));
            }, null));
            x -= 12;
        }
    }

    private int caption(GuiGraphicsExtractor g, int c, int y, String text, int accent) {
        Ui.text(g, this.font, this.font.plainSubstrByWidth(text.toUpperCase(Locale.ROOT), colW[c] - 14),
                colX[c] + 9, y + 4, accent);
        return y + CAP_H;
    }

    /** One selectable row; returns the y under it. */
    private int row(GuiGraphicsExtractor g, int c, int y, String label, boolean on, int accent, int dot,
                    String note, boolean missing, String desc, Runnable action, int mouseX, int mouseY) {
        int x = colX[c] + 4, w = colW[c] - 7;
        boolean hover = Ui.inside(mouseX, mouseY, x, y, w, ROW_H) && mouseY >= bodyTop() && mouseY < bodyBottom();
        if (on) Ui.selected(g, x, y, w, ROW_H, accent);
        else if (hover) g.fill(x, y, x + w, y + ROW_H, Ui.HOVER);
        int tx = x + 7;
        if (dot != 0) {
            g.fill(tx, y + 5, tx + 5, y + 10, dot);
            tx += 9;
        }
        int noteW = note == null ? 0 : this.font.width(note) + 6;
        if (note != null) Ui.text(g, this.font, note, x + w - noteW + 2, y + 4, Ui.MISSING);
        String text = this.font.plainSubstrByWidth(label, x + w - noteW - tx - (on ? 8 : 2));
        Ui.text(g, this.font, (on ? "§l" : "") + text, tx, y + 4, missing ? Ui.MISSING : on ? Ui.TEXT : ITEM_TEXT);
        if (hover) hoverDesc = desc;
        hits.add(new Hit(x, y, w, ROW_H, action, null));
        return y + ROW_H + 1;
    }

    private void renderPaintColumn(GuiGraphicsExtractor g, GradientConfig cfg, int mouseX, int mouseY) {
        int y = caption(g, 0, bodyTop(), "Paint with", Ui.ACCENT_PAINT);
        for (PaintType t : PAINTS) {
            y = row(g, 0, y, t.label(), cfg.activePaintType == t, Ui.ACCENT_PAINT, 0, null, false,
                    t.label() + ": " + paintDescription(t), () -> Gradient.setPaintType(t), mouseX, mouseY);
        }
    }

    private static String paintDescription(PaintType t) {
        return switch (t) {
            case SOLID -> "one block type everywhere.";
            case GRADIENT -> "blends the palette's blocks from start to end.";
            case NOISE -> "the palette's blocks in natural patches, like marble.";
            case PATTERN -> "repeats a hand-drawn grid of blocks.";
        };
    }

    /** The second column follows the paint type: blocks for Solid, palettes, or patterns. */
    private void renderUsingColumn(GuiGraphicsExtractor g, GradientConfig cfg, int mouseX, int mouseY) {
        PaintType type = cfg.activePaintType;
        String title = type == PaintType.SOLID ? "Block" : type == PaintType.PATTERN ? "Pattern" : "Palette";
        int top = caption(g, 1, bodyTop(), title, Ui.ACCENT_USING);
        usingScroll = Math.max(0, Math.min(usingScroll, Math.max(0, usingContentH - (bodyBottom() - top))));
        g.enableScissor(colX[1] + 1, top, colX[1] + colW[1], bodyBottom());
        int y = top - usingScroll;
        if (type == PaintType.SOLID) y = renderSolid(g, cfg, y, mouseX, mouseY);
        else y = renderLibrary(g, type, y, mouseX, mouseY);
        g.disableScissor();
        usingContentH = y + usingScroll - top;
    }

    private int renderLibrary(GuiGraphicsExtractor g, PaintType type, int y, int mouseX, int mouseY) {
        PaletteKind kind = Gradient.kindFor(type);
        List<Palette> list = PaletteStore.allOf(kind);
        boolean pattern = kind == PaletteKind.PATTERN;
        int x = colX[1] + 4, w = colW[1] - 7;
        if (list.isEmpty()) {
            Ui.text(g, this.font, pattern ? "No patterns yet" : "No palettes yet", x + 7, y + 4, Ui.HINT);
            for (String line : wrap("Make one on the Paint screen (" + Gradient.boundKey("open") + ").", w - 10)) {
                y += this.font.lineHeight + 2;
                Ui.text(g, this.font, line, x + 7, y + 4, Ui.DIM);
            }
            return y + ROW_H;
        }
        Palette active = PaletteStore.activeOf(kind);
        Map<GradientSource, Set<String>> avail = new EnumMap<>(GradientSource.class);
        for (Palette p : list) {
            boolean on = active != null && active.id.equals(p.id);
            List<String> missing = p.missingBlocks(avail.computeIfAbsent(p.source, this::availableIds));
            boolean hover = Ui.inside(mouseX, mouseY, x, y, w, ROW_H) && mouseY >= bodyTop() && mouseY < bodyBottom();
            if (on) Ui.selected(g, x, y, w, ROW_H, Ui.ACCENT_USING);
            else if (hover) g.fill(x, y, x + w, y + ROW_H, Ui.HOVER);
            int tx = x + 7;
            if (pattern) {
                PatternThumb.draw(g, p, tx, y + 2, 11);
                tx += 15;
            } else if (!p.segments.isEmpty()) {
                PalettePreview.drawStrip(g, p, tx, y + 4, 22, 7);
                tx += 26;
            }
            String note = missing.isEmpty() ? null : missing.size() + " missing";
            int noteW = note == null ? 0 : this.font.width(note) + 6;
            if (note != null) Ui.text(g, this.font, note, x + w - noteW + 2, y + 4, Ui.MISSING);
            String text = this.font.plainSubstrByWidth(p.name, x + w - noteW - tx - (on ? 8 : 2));
            Ui.text(g, this.font, (on ? "§l" : "") + text, tx, y + 4, on ? Ui.TEXT : ITEM_TEXT);
            if (hover) {
                hoverDesc = p.name + (missing.isEmpty() ? ": every block is on you."
                        : ": " + missing.size() + " of its blocks are not on you.");
            }
            hits.add(new Hit(x, y, w, ROW_H, () -> Gradient.setActivePalette(p), null));
            y += ROW_H + 1;
            // The one in use opens to a simple little list of what is missing.
            if (on && !missing.isEmpty()) {
                int ly = y;
                for (String id : missing) {
                    ItemStack st = GradientScreen.stackOfId(id);
                    String name = st.isEmpty() ? id : st.getHoverName().getString();
                    Ui.text(g, this.font, this.font.plainSubstrByWidth(name, w - 22), x + 16, y + 1, Ui.MISSING);
                    y += this.font.lineHeight + 1;
                }
                g.fill(x + 9, ly, x + 10, y - 1, Ui.MISSING);
                y += 3;
            }
        }
        return y;
    }

    private int renderSolid(GuiGraphicsExtractor g, GradientConfig cfg, int y, int mouseX, int mouseY) {
        for (SolidMatch m : MATCHES) {
            String label = m == SolidMatch.SELECTED ? "This block" : m.displayName();
            String desc = switch (m) {
                case SELECTED -> "This block: always the block picked below.";
                case EXACT -> "Exact block: copies exactly the block you click.";
                case CLOSEST_COLOR -> "Closest colour: your block closest in colour to the one you click.";
                case CLOSEST_BRIGHTNESS -> "Closest brightness: your block closest in brightness to the one you click.";
            };
            y = row(g, 1, y, label, cfg.solidMatch == m, Ui.ACCENT_USING, 0, null, false, desc,
                    () -> Gradient.setSolidMatch(m), mouseX, mouseY);
        }
        y += 4;
        List<SolidBlock> blocks = solidBlocks(cfg);
        int x0 = colX[1] + 6, w = colW[1] - 10;
        if (blocks.isEmpty()) {
            Ui.text(g, this.font, this.font.plainSubstrByWidth("No blocks in " + cfg.source.displayName(), w),
                    x0 + 5, y + 4, Ui.HINT);
            return y + ROW_H;
        }
        int pitch = TILE + 2, cols = Math.max(1, (w + 2) / pitch);
        for (int i = 0; i < blocks.size(); i++) {
            SolidBlock b = blocks.get(i);
            int x = x0 + (i % cols) * pitch, ty = y + (i / cols) * pitch;
            boolean on = cfg.solidMatch == SolidMatch.SELECTED && b.id().equals(cfg.solidBlock);
            boolean hover = Ui.inside(mouseX, mouseY, x, ty, TILE, TILE) && mouseY >= bodyTop() && mouseY < bodyBottom();
            if (on) Ui.selected(g, x, ty, TILE, TILE, Ui.ACCENT_USING);
            else Ui.card(g, x, ty, TILE, TILE, hover);
            g.item(b.stack(), x + 1, ty + 1);
            if (b.missing()) Ui.outline(g, x, ty, TILE, TILE, Ui.MISSING);
            String name = b.stack().getHoverName().getString();
            if (hover) hoverDesc = name + (b.missing() ? " · no longer on you" : ": paint with this block.");
            hits.add(new Hit(x, ty, TILE, TILE, () -> Gradient.setSolidBlock(b.id()), null));
        }
        return y + ((blocks.size() + cols - 1) / cols) * pitch + 2;
    }

    private void renderPlacedColumn(GuiGraphicsExtractor g, GradientConfig cfg, int mouseX, int mouseY) {
        int y = bodyTop();
        List<PlacementMode.Group> groups = PlacementMode.groups();
        for (int gi = 0; gi < groups.size(); gi++) {
            y = caption(g, 2, y, gi == 0 ? "Placed as" : groups.get(gi).title(), Ui.ACCENT_PLACED);
            for (PlacementMode m : groups.get(gi).modes()) {
                y = row(g, 2, y, m.shortName(), cfg.placementMode == m, Ui.ACCENT_PLACED, m.color(), null, false,
                        m.shortName() + ": " + PlaceOptions.description(m), () -> {
                            Gradient.setPlacementMode(m);
                            if (!m.places()) QuickRecent.recordCurrent(); // a marker mode is a set-up of its own
                        }, mouseX, mouseY);
            }
            y += 3;
        }
    }

    /** Only the options the current selection uses; nothing greyed out, nothing that does nothing. */
    private void renderOptionsColumn(GuiGraphicsExtractor g, GradientConfig cfg, int mouseX, int mouseY) {
        PlacementMode mode = cfg.placementMode;
        int y = caption(g, 3, bodyTop(), "Options for " + mode.shortName(), Ui.ACCENT_OPTIONS);
        int x = colX[3] + 4, w = colW[3] - 8;
        int shown = 0;
        for (PlaceOptions.Opt o : PlaceOptions.toggles()) {
            if (!o.appliesNow()) continue;
            shown++;
            boolean on = o.get().getAsBoolean();
            boolean hover = Ui.inside(mouseX, mouseY, x, y, w, ROW_H);
            if (hover) {
                g.fill(x, y, x + w, y + ROW_H, Ui.HOVER);
                hoverDesc = o.name() + ": " + o.longNote();
            }
            String label = this.font.plainSubstrByWidth(o.name(), w - 34);
            Ui.text(g, this.font, label, x + 7, y + 4, on ? Ui.TEXT : ITEM_TEXT);
            if (o.session()) Ui.sessionDot(g, x + 10 + this.font.width(label), y + 6);
            int sx = x + w - 20, sy = y + 3;
            Ui.roundRect(g, sx, sy, 18, 9, 5, on ? Ui.SELECTED : Ui.BORDER);
            Ui.roundRect(g, on ? sx + 11 : sx + 2, sy + 2, 5, 5, 3, on ? Ui.ON_SELECTED : Ui.KNOB);
            hits.add(new Hit(x, y, w, ROW_H, () -> o.set().accept(!o.get().getAsBoolean()), null));
            y += ROW_H + 1;
        }
        if (PlaceOptions.perpSnapApplies(mode, cfg.activePaintType)) {
            shown++;
            boolean hover = Ui.inside(mouseX, mouseY, x, y, w, ROW_H);
            if (hover) {
                g.fill(x, y, x + w, y + ROW_H, Ui.HOVER);
                hoverDesc = "Perp snap: the angle Face perp runs and pattern planes snap to. Click to switch 45° / 90°.";
            }
            Ui.text(g, this.font, "Perp snap", x + 7, y + 4, ITEM_TEXT);
            String v = cfg.perpSnapDegrees + "°";
            Ui.roundRect(g, x + w - this.font.width(v) - 10, y + 2, this.font.width(v) + 8, ROW_H - 4, 3, Ui.CARD);
            Ui.text(g, this.font, v, x + w - this.font.width(v) - 6, y + 4, Ui.TEXT);
            hits.add(new Hit(x, y, w, ROW_H, PlaceOptions::togglePerpSnap, null));
            y += ROW_H + 1;
        }
        if (shown == 0) {
            for (String line : wrap("Nothing to set for " + mode.shortName() + ".", w - 10)) {
                Ui.text(g, this.font, line, x + 7, y + 4, Ui.HINT);
                y += this.font.lineHeight + 1;
            }
        }
    }

    private void renderDescription(GuiGraphicsExtractor g, GradientConfig cfg) {
        int y = bodyBottom();
        g.fill(px, y, px + pw, y + 1, Ui.LINE);
        String text = hoverDesc != null ? hoverDesc
                : cfg.placementMode.shortName() + ": " + PlaceOptions.description(cfg.placementMode);
        Ui.text(g, this.font, this.font.plainSubstrByWidth(text, pw - 20), px + 10, y + 5, Ui.HINT);
    }

    /** The Recent bar: whole set-ups, newest first. Left-click puts one back; right-click drops it. */
    private void renderRecent(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int y = py + ph - RECENT_H;
        g.fill(px, y, px + pw, y + 1, Ui.LINE);
        Ui.text(g, this.font, "RECENT", px + 10, y + (RECENT_H - this.font.lineHeight) / 2 + 1, Ui.DIM);
        List<QuickSnapshot> list = QuickRecent.list();
        int left = px + 10 + this.font.width("RECENT") + 8;
        int clearW = list.isEmpty() ? 0 : this.font.width("Clear") + 12;
        int right = px + pw - 8 - clearW;
        if (list.isEmpty()) {
            Ui.text(g, this.font, this.font.plainSubstrByWidth("What you paint with shows up here.", right - left),
                    left, y + (RECENT_H - this.font.lineHeight) / 2 + 1, Ui.HINT);
            return;
        }
        recentScroll = Math.max(0, Math.min(recentScroll, Math.max(0, recentContentW - (right - left))));
        g.enableScissor(left, y + 1, right, y + RECENT_H);
        int x = left - recentScroll;
        int cy = y + 5, ch = RECENT_H - 10;
        for (QuickSnapshot s : List.copyOf(list)) {
            PlacementMode mode = PlacementMode.byName(s.mode);
            String title = QuickRecent.title(s);
            String label = QuickRecent.label(s);
            ItemStack icon = QuickRecent.icon(s);
            boolean places = mode.places();
            int titleW = this.font.width(title) + (places ? this.font.width(" · " + mode.shortName()) : 0);
            int labelW = this.font.width(label) + (icon != null ? 14 : 0);
            int w = Math.min(130, Math.max(titleW, labelW) + 14);
            boolean hover = Ui.inside(mouseX, mouseY, x, cy, w, ch) && mouseX >= left && mouseX < right;
            if (QuickRecent.isActive(s)) Ui.selected(g, x, cy, w, ch, Ui.TEXT);
            else Ui.card(g, x, cy, w, ch, hover);
            Ui.text(g, this.font, title, x + 7, cy + 2, Ui.HINT);
            if (places) {
                int mx = x + 7 + this.font.width(title);
                Ui.text(g, this.font, " · ", mx, cy + 2, Ui.DIM);
                Ui.text(g, this.font, this.font.plainSubstrByWidth(mode.shortName(), x + w - 4 - mx - this.font.width(" · ")),
                        mx + this.font.width(" · "), cy + 2, mode.color());
            }
            int lx = x + 7;
            if (icon != null) {
                g.pose().pushMatrix();
                g.pose().translate(lx, cy + 11);
                g.pose().scale(0.7f, 0.7f);
                g.item(icon, 0, 0);
                g.pose().popMatrix();
                lx += 13;
            }
            boolean missing = missing(s);
            Ui.text(g, this.font, "§l" + this.font.plainSubstrByWidth(label, x + w - 10 - lx), lx, cy + 13,
                    missing ? Ui.MISSING : places ? Ui.TEXT : mode.color());
            if (hover) {
                hoverDesc = title + (places ? " · " + mode.shortName() : "") + " · " + label
                        + (missing ? " (blocks missing)" : "") + " · click to use again, right-click to forget";
            }
            hits.add(new Hit(Math.max(x, left), cy, Math.min(w, right - Math.max(x, left)), ch,
                    () -> QuickRecent.apply(s), () -> QuickRecent.remove(s)));
            x += w + 4;
        }
        g.disableScissor();
        recentContentW = x + recentScroll - left - 4;
        int cx = px + pw - 8 - clearW + 4;
        boolean hover = Ui.inside(mouseX, mouseY, cx, y + 8, clearW - 4, RECENT_H - 16);
        Ui.text(g, this.font, "Clear", cx + 4, y + (RECENT_H - this.font.lineHeight) / 2 + 1, hover ? Ui.TEXT : Ui.SELECTED);
        hits.add(new Hit(cx, y + 8, clearW - 4, RECENT_H - 16, QuickRecent::clear, null));
    }

    /** A set-up whose palette is gone or short of blocks, or whose block is no longer on you. */
    private boolean missing(QuickSnapshot s) {
        if (!PlacementMode.byName(s.mode).places()) return false;
        switch (s.kind) {
            case QuickRecent.PALETTE, QuickRecent.PATTERN -> {
                Palette p = PaletteStore.byId(s.value);
                return p == null || !p.missingBlocks(availableIds(p.source)).isEmpty();
            }
            case QuickRecent.BLOCK -> {
                return !solidAvailable().contains(s.value);
            }
            default -> {
                return false;
            }
        }
    }

    // ---- what you carry -----------------------------------------------------------------------------

    private int[] sourceRange(GradientSource source, int size) {
        int from = source == GradientSource.INVENTORY ? 9 : 0;
        int to = Math.min(source == GradientSource.HOTBAR ? 9 : 36, size);
        return new int[] {from, to};
    }

    /** Item ids of the placeable blocks in a source range. */
    private Set<String> availableIds(GradientSource source) {
        Set<String> out = new HashSet<>();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return out;
        var items = mc.player.getInventory().getNonEquipmentItems();
        int[] range = sourceRange(source, items.size());
        for (int slot = range[0]; slot < range[1]; slot++) {
            ItemStack st = items.get(slot);
            if (!(st.getItem() instanceof BlockItem bi) || bi.getBlock().defaultBlockState().isAir()) continue;
            Identifier id = BuiltInRegistries.ITEM.getKey(st.getItem());
            if (id != null) out.add(id.toString());
        }
        return out;
    }

    private Set<String> solidAvailable() {
        Set<String> out = new HashSet<>();
        for (SolidBlock b : solidBlocks(ConfigManager.get())) if (!b.missing()) out.add(b.id());
        return out;
    }

    /**
     * The blocks Solid can paint with: what the configured source holds (buckets count), minus
     * the excluded ones, sorted by colour. The chosen block stays in the list, marked missing,
     * when it is no longer on you.
     */
    private List<SolidBlock> solidBlocks(GradientConfig cfg) {
        List<SolidBlock> out = new ArrayList<>();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return out;
        var items = mc.player.getInventory().getNonEquipmentItems();
        int[] range = sourceRange(cfg.source, items.size());
        Set<String> seen = new HashSet<>();
        for (int slot = range[0]; slot < range[1]; slot++) {
            ItemStack st = items.get(slot);
            Block b = Gradient.solidBlockOf(st.getItem());
            if (b == null) continue;
            Identifier regId = BuiltInRegistries.ITEM.getKey(st.getItem());
            if (regId == null) continue;
            String id = regId.toString();
            if (!seen.add(id) || cfg.solidExcludedBlocks.contains(id)) continue;
            out.add(new SolidBlock(id, st.copy(), BlockTextures.gradientValue(b, null, GradientMode.COLOR, 0.5), false));
        }
        String sel = cfg.solidBlock;
        if (!sel.isEmpty() && !seen.contains(sel)) {
            Block b = Gradient.blockOfItemId(sel);
            if (b != null) {
                out.add(new SolidBlock(sel, new ItemStack(Gradient.itemOfBlock(b)),
                        BlockTextures.gradientValue(b, null, GradientMode.COLOR, 0.5), true));
            }
        }
        out.sort(Comparator.comparingLong(e -> ColorOrder.colorSortKey(e.rgb())));
        return out;
    }

    private List<String> wrap(String text, int width) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            String candidate = line.isEmpty() ? word : line + " " + word;
            if (this.font.width(candidate) > width && !line.isEmpty()) {
                out.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(candidate);
            }
        }
        if (!line.isEmpty()) out.add(line.toString());
        return out;
    }

    // ---- input --------------------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        double mx = event.x(), my = event.y();
        boolean left = event.button() == InputConstants.MOUSE_BUTTON_LEFT;
        boolean right = event.button() == InputConstants.MOUSE_BUTTON_RIGHT;
        if (!left && !right) return false;
        List<Hit> now = List.copyOf(hits);
        for (int i = now.size() - 1; i >= 0; i--) {
            Hit h = now.get(i);
            if (!Ui.inside(mx, my, h.x(), h.y(), h.w(), h.h())) continue;
            Runnable r = left ? h.left() : h.right();
            if (r != null) r.run();
            return true;
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseY >= py + ph - RECENT_H) {
            recentScroll -= (int) (Math.signum(scrollY) * 30);
            return true;
        }
        if (mouseX >= colX[1] && mouseX < colX[2]) {
            usingScroll -= (int) (Math.signum(scrollY) * (ROW_H + 1));
            return true;
        }
        return true;
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        // Hold-to-open: letting go of the key closes, keeping the current selection.
        if (Gradient.wheelKey.matches(event)) {
            onClose();
            return true;
        }
        return super.keyReleased(event);
    }
}
