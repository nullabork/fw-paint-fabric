package co.fax.wang.shape;

import co.fax.wang.BlockPickScreen;
import co.fax.wang.Gradient;
import co.fax.wang.GradientScreen;
import co.fax.wang.PlacementMode;
import co.fax.wang.ui.Ui;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.DoubleConsumer;
import java.util.function.IntConsumer;

/**
 * A marker's settings, as a window over the world: what its cog opens. It reads left to right
 * like quick select — how the line bends, its profile, how a gradient runs through it, how it is
 * drawn — with digging, gravity, help and delete along the bottom. Every choice is named and
 * pictured, each change shows on the marker at once, and the line under the pointer is described
 * in the strip above the bottom bar.
 *
 * <p>A shape has no curve, so its first column is its kind and the Profile column is gone. While
 * painting with Gradient (not editing markers) the window is the short one: only Gradient runs
 * and Look, since the marker can't be reshaped from there.
 */
public class MarkerWindow extends Screen {

    private static final int BAR_H = 22, ROW_H = 17, CAP_H = 14, DESC_H = 27, FOOT_H = 26, BTN_H = 16, SLIDER_H = 20;
    private static final int ITEM_TEXT = 0xFFC5CAD6;
    /** The picture colours of the gradient rows (a warm four-block palette, first block first). */
    private static final int[] BANDS = {0xFFF07A12, 0xFFA2603F, 0xFF8C3F22, 0xFF6B1D1D};

    private enum Col { CURVE, PROFILE, SHAPE, GRADIENT, LOOK }

    @FunctionalInterface
    private interface Icon {
        void draw(GuiGraphicsExtractor g, int cx, int cy, int color);
    }

    private record Hit(int x, int y, int w, int h, Runnable action) {}
    private record Slide(int x, int w, DoubleConsumer set, Runnable done) {}
    private record Tile(String name, boolean on, Icon icon, String desc, Runnable action) {}

    /** The mod's own font; hides the game's on purpose so every {@code this.font} here uses it. */
    private final Font font = Ui.font();
    private final LineShape line;
    private final boolean full;
    /** False for a line that was never among the world's markers (a picture for the dev tour). */
    private final boolean registered;
    private final Col[] cols;
    private final double[] flex;

    private final List<Hit> hits = new ArrayList<>();
    private final Map<String, Slide> slides = new HashMap<>();
    private String sliding;
    private String hoverDesc;
    private boolean confirmDelete;
    private int px, py, pw, ph;
    private int[] colX, colW;

    /**
     * @param line the marker whose cog was clicked
     * @param full true in the marker modes (everything can be changed); false while painting
     *             with Gradient (only how the gradient runs, and the look)
     */
    public MarkerWindow(LineShape line, boolean full) {
        super(Component.literal("FW Paint — marker"));
        this.line = line;
        this.full = full;
        this.registered = LineMarkers.exists(line);
        if (!full) {
            cols = new Col[] {Col.GRADIENT, Col.LOOK};
            flex = new double[] {1, 1.1};
        } else if (line.shape) {
            cols = new Col[] {Col.SHAPE, Col.GRADIENT, Col.LOOK};
            flex = new double[] {1.25, 1.1, 1.2};
        } else {
            cols = new Col[] {Col.CURVE, Col.PROFILE, Col.GRADIENT, Col.LOOK};
            flex = new double[] {1.45, 1.05, 1.05, 1.2};
        }
        colX = new int[cols.length];
        colW = new int[cols.length];
    }

    /**
     * Dev only (the screenshot tour): the window on a stand-in marker that is not in the world,
     * so nothing of yours changes. {@code kind}: line, shape, or paint (the short window).
     */
    public static MarkerWindow forTour(String kind) {
        if ("shape".equals(kind)) {
            LineShape box = LineShape.box(new net.minecraft.core.BlockPos(0, 0, 0), new net.minecraft.core.BlockPos(7, 4, 6));
            box.solid = false;
            box.dig = LineShape.Dig.INSIDE;
            return new MarkerWindow(box, true);
        }
        LineCurve c = new LineCurve();
        double[][] p = {{0, 64, 0}, {12, 76, 4}, {26, 62, 2}, {40, 74, 8}};
        for (double[] v : p) c.nodes.add(new LineCurve.Node(new Vec3(v[0], v[1], v[2])));
        c.setMode(LineCurve.Mode.SMOOTH);
        LineShape l = new LineShape(c);
        l.profile = LineProfile.CIRCLE;
        l.solid = false;
        l.gradient = LineGradient.ACROSS;
        l.gradPreview = true;
        return new MarkerWindow(l, !"paint".equals(kind));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        // Deleted from under the window (middle-click before it opened, a world change): nothing to show.
        if (registered && !LineMarkers.exists(line)) onClose();
    }

    private void layout() {
        int maxW = cols.length == 4 ? 640 : cols.length == 3 ? 520 : 360;
        pw = Math.max(240, Math.min(maxW, this.width - 16));
        ph = Math.max(180, Math.min(full ? 400 : 330, this.height - 16));
        px = (this.width - pw) / 2;
        py = Math.max(8, (this.height - ph) / 2 - 4);
        double total = 0;
        for (double f : flex) total += f;
        int x = px;
        for (int i = 0; i < cols.length; i++) {
            colX[i] = x;
            colW[i] = i == cols.length - 1 ? px + pw - x : (int) Math.round(pw * flex[i] / total);
            x += colW[i];
        }
    }

    private int bodyTop() { return py + BAR_H + 1; }
    private int bodyBottom() { return py + ph - DESC_H - FOOT_H; }
    private String what() { return line.shape ? "shape" : "line"; }

    // ---- rendering ----------------------------------------------------------------------------------

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX(), mouseY = g.mouseY();
        // No super call: there are no widgets, and the world should stay visible behind the dim.
        this.width = g.guiWidth();
        this.height = g.guiHeight();
        layout();
        hits.clear();
        slides.clear();
        hoverDesc = null;
        g.fill(0, 0, this.width, this.height, 0x80000000);
        Ui.roundRect(g, px, py, pw, ph, 5, Ui.PANEL_BG);
        renderHeader(g);
        for (int i = 1; i < cols.length; i++) g.fill(colX[i], bodyTop(), colX[i] + 1, bodyBottom(), Ui.LINE);
        g.enableScissor(px, bodyTop(), px + pw, bodyBottom());
        for (int i = 0; i < cols.length; i++) {
            switch (cols[i]) {
                case CURVE -> renderCurve(g, i, mouseX, mouseY);
                case PROFILE -> renderProfile(g, i, mouseX, mouseY);
                case SHAPE -> renderShape(g, i, mouseX, mouseY);
                case GRADIENT -> renderGradient(g, i, mouseX, mouseY);
                case LOOK -> renderLook(g, i, mouseX, mouseY);
            }
        }
        g.disableScissor();
        renderFooter(g, mouseX, mouseY);
        renderDescription(g);
    }

    private void renderHeader(GuiGraphicsExtractor g) {
        g.fill(px, py + BAR_H, px + pw, py + BAR_H + 1, Ui.LINE);
        int ty = py + (BAR_H - this.font.lineHeight) / 2 + 1;
        String title = "§l" + (line.shape ? "Shape" : "Line / Spline");
        Ui.text(g, this.font, title, px + 10, ty, Ui.TEXT);
        String close = "Esc closes";
        int cw = this.font.width(close);
        Ui.text(g, this.font, close, px + pw - 10 - cw, ty, Ui.DIM);
        int ix = px + 10 + this.font.width(title) + 8;
        int color = (line.shape ? PlacementMode.MARKER_SHAPE : PlacementMode.MARKER_LINE).color();
        Ui.text(g, this.font, this.font.plainSubstrByWidth(info(), px + pw - 18 - cw - ix), ix, ty, color);
    }

    private String info() {
        if (line.shape) return LineMarkers.sizeOf(line) + " · " + (line.solid ? "filled " : "hollow ") + kindName().toLowerCase(Locale.ROOT);
        int n = line.curve.nodes.size();
        return LineMarkers.fmt(line.length()) + " blocks long · " + n + (n == 1 ? " node" : " nodes");
    }

    private String kindName() {
        if (line.ball) return "Sphere";
        return switch (line.profile) {
            case CIRCLE -> "Cylinder";
            case TRIANGLE -> "Triangle";
            case STAR -> "Star";
            default -> "Box";
        };
    }

    private int caption(GuiGraphicsExtractor g, int c, int y, String text, int accent) {
        Ui.text(g, this.font, this.font.plainSubstrByWidth(text.toUpperCase(Locale.ROOT), colW[c] - 14),
                colX[c] + 9, y + 4, accent);
        return y + CAP_H;
    }

    private int sub(GuiGraphicsExtractor g, int c, int y, String text) {
        Ui.text(g, this.font, this.font.plainSubstrByWidth(text, colW[c] - 14), colX[c] + 9, y + 3, Ui.DIM);
        return y + this.font.lineHeight + 4;
    }

    private boolean over(int mouseX, int mouseY, int x, int y, int w, int h) {
        return sliding == null && Ui.inside(mouseX, mouseY, x, y, w, h) && mouseY >= bodyTop() && mouseY < bodyBottom();
    }

    /** One selectable row with a picture; returns the y under it. */
    private int row(GuiGraphicsExtractor g, int c, int y, String label, boolean on, int accent, int iconW, Icon icon,
                    String desc, Runnable action, int mouseX, int mouseY) {
        int x = colX[c] + 4, w = colW[c] - 7;
        boolean hover = over(mouseX, mouseY, x, y, w, ROW_H);
        if (on) Ui.selected(g, x, y, w, ROW_H, accent);
        else if (hover) g.fill(x, y, x + w, y + ROW_H, Ui.HOVER);
        int tx = x + 7;
        if (icon != null) {
            icon.draw(g, tx + iconW / 2, y + ROW_H / 2, on ? Ui.TEXT : ITEM_TEXT);
            tx += iconW + 5;
        }
        String text = this.font.plainSubstrByWidth(label, x + w - tx - (on ? 8 : 2));
        Ui.text(g, this.font, (on ? "§l" : "") + text, tx, y + (ROW_H - this.font.lineHeight) / 2 + 1, on ? Ui.TEXT : ITEM_TEXT);
        if (hover) hoverDesc = desc;
        hits.add(new Hit(x, y, w, ROW_H, action));
        return y + ROW_H + 1;
    }

    /** A filled button: 0 plain, 1 primary, 2 danger. */
    private void button(GuiGraphicsExtractor g, int x, int y, int w, String label, int style, boolean enabled,
                        String desc, Runnable action, int mouseX, int mouseY) {
        boolean hover = enabled && sliding == null && Ui.inside(mouseX, mouseY, x, y, w, BTN_H);
        int fill = style == 1 && enabled ? (hover ? Ui.SELECTED_HOVER : Ui.SELECTED) : hover ? Ui.CARD_HOVER : Ui.CARD;
        Ui.roundRect(g, x, y, w, BTN_H, 3, fill);
        String text = this.font.plainSubstrByWidth(label, w - 4);
        int color = !enabled ? Ui.DIM : style == 1 ? Ui.ON_SELECTED : style == 2 ? Ui.MISSING : Ui.TEXT;
        Ui.text(g, this.font, text, x + (w - this.font.width(text)) / 2, y + (BTN_H - this.font.lineHeight) / 2 + 1, color);
        if (Ui.inside(mouseX, mouseY, x, y, w, BTN_H) && sliding == null && desc != null) hoverDesc = desc;
        if (enabled) hits.add(new Hit(x, y, w, BTN_H, action));
    }

    private int buttonWidth(String label) {
        return this.font.width(label) + 12;
    }

    /** A switch of 2 or 3 choices side by side. */
    private void segmented(GuiGraphicsExtractor g, int x, int y, int w, String[] labels, int selected, String[] descs,
                           IntConsumer pick, int mouseX, int mouseY) {
        int n = labels.length;
        Ui.roundRect(g, x, y, w, BTN_H, 3, Ui.CARD);
        for (int i = 0; i < n; i++) {
            int cx = x + (int) Math.round((double) w * i / n), cw = x + (int) Math.round((double) w * (i + 1) / n) - cx;
            boolean on = i == selected;
            boolean hover = sliding == null && Ui.inside(mouseX, mouseY, cx, y, cw, BTN_H);
            if (on) Ui.roundRect(g, cx + 1, y + 1, cw - 2, BTN_H - 2, 2, Ui.SELECTED);
            else if (hover) Ui.roundRect(g, cx + 1, y + 1, cw - 2, BTN_H - 2, 2, Ui.CARD_HOVER);
            String label = this.font.plainSubstrByWidth(labels[i], cw - 4);
            Ui.text(g, this.font, label, cx + (cw - this.font.width(label)) / 2, y + (BTN_H - this.font.lineHeight) / 2 + 1,
                    on ? Ui.ON_SELECTED : Ui.HINT);
            if (hover && descs != null) hoverDesc = descs[i];
            int index = i;
            hits.add(new Hit(cx, y, cw, BTN_H, () -> pick.accept(index)));
        }
    }

    /** An on/off line whose name may wrap onto a second line; returns the y under it. */
    private int toggle(GuiGraphicsExtractor g, int c, int y, String label, boolean on, String desc, Runnable action,
                       int mouseX, int mouseY) {
        int x = colX[c] + 4, w = colW[c] - 7;
        List<String> lines = wrap(label, w - 7 - 28);
        int h = Math.max(ROW_H - 2, lines.size() * (this.font.lineHeight + 1) + 5);
        boolean hover = over(mouseX, mouseY, x, y, w, h);
        if (hover) {
            g.fill(x, y, x + w, y + h, Ui.HOVER);
            hoverDesc = desc;
        }
        int ty = y + (h - lines.size() * (this.font.lineHeight + 1)) / 2 + 1;
        for (String s : lines) {
            Ui.text(g, this.font, s, x + 7, ty, on ? Ui.TEXT : ITEM_TEXT);
            ty += this.font.lineHeight + 1;
        }
        int sx = x + w - 22, sy = y + (h - 9) / 2;
        Ui.roundRect(g, sx, sy, 18, 9, 5, on ? Ui.SELECTED : Ui.BORDER);
        Ui.roundRect(g, on ? sx + 11 : sx + 2, sy + 2, 5, 5, 3, on ? Ui.ON_SELECTED : Ui.KNOB);
        hits.add(new Hit(x, y, w, h, action));
        return y + h + 1;
    }

    /** A number on a track: name left, value right, the track under them; returns the y under it. */
    private int slider(GuiGraphicsExtractor g, String id, int c, int y, String label, double value, String text, String desc,
                       DoubleConsumer set, Runnable done, int mouseX, int mouseY) {
        int x = colX[c] + 11, w = colW[c] - 21;
        boolean hover = id.equals(sliding) || over(mouseX, mouseY, x - 7, y, w + 14, SLIDER_H);
        if (hover) {
            g.fill(x - 7, y, x + w + 7, y + SLIDER_H, Ui.HOVER);
            hoverDesc = desc;
        }
        int vw = this.font.width(text);
        Ui.text(g, this.font, this.font.plainSubstrByWidth(label, w - vw - 6), x, y + 2, ITEM_TEXT);
        Ui.text(g, this.font, text, x + w - vw, y + 2, Ui.TEXT);
        int ty = y + 14;
        int knob = x + (int) Math.round(Math.max(0, Math.min(1, value)) * (w - 4));
        g.fill(x, ty, x + w, ty + 2, Ui.BORDER);
        g.fill(x, ty, knob + 2, ty + 2, Ui.SELECTED);
        Ui.roundRect(g, knob, ty - 4, 4, 10, 2, Ui.TEXT);
        slides.put(id, new Slide(x, w, set, done));
        hits.add(new Hit(x - 7, y, w + 14, SLIDER_H, () -> sliding = id));
        return y + SLIDER_H + 1;
    }

    /**
     * Picture tiles in as many columns as their names fit (names never cut short); returns the y
     * under them.
     */
    private int tiles(GuiGraphicsExtractor g, int c, int y, List<Tile> tiles, int accent, int[] prefer, int mouseX, int mouseY) {
        int x0 = colX[c] + 6, inner = colW[c] - 11;
        int widest = 0;
        for (Tile t : tiles) widest = Math.max(widest, this.font.width(t.name()));
        int per = 0;
        for (int n : prefer) {
            if ((inner - (n - 1) * 2) / n >= widest + 6) {
                per = n;
                break;
            }
        }
        if (per == 0) {
            // Too narrow for tiles: the same choices as rows.
            for (Tile t : tiles) {
                y = row(g, c, y, t.name(), t.on(), accent, 16, t.icon(), t.desc(), t.action(), mouseX, mouseY);
            }
            return y + 2;
        }
        int tw = (inner - (per - 1) * 2) / per, th = 30;
        for (int i = 0; i < tiles.size(); i++) {
            Tile t = tiles.get(i);
            int x = x0 + (i % per) * (tw + 2), ty = y + (i / per) * (th + 2);
            boolean hover = over(mouseX, mouseY, x, ty, tw, th);
            if (t.on()) Ui.selected(g, x, ty, tw, th, accent);
            else Ui.card(g, x, ty, tw, th, hover);
            t.icon().draw(g, x + tw / 2, ty + 10, t.on() ? Ui.TEXT : ITEM_TEXT);
            String name = this.font.plainSubstrByWidth(t.name(), tw - 4);
            Ui.text(g, this.font, (t.on() ? "§l" : "") + name, x + (tw - this.font.width((t.on() ? "§l" : "") + name)) / 2,
                    ty + 19, t.on() ? Ui.TEXT : ITEM_TEXT);
            if (hover) hoverDesc = t.desc();
            hits.add(new Hit(x, ty, tw, th, t.action()));
        }
        return y + ((tiles.size() + per - 1) / per) * (th + 2) + 2;
    }

    // ---- columns ------------------------------------------------------------------------------------

    private static String curveNote(LineCurve.Mode m) {
        return switch (m) {
            case HANDLES -> "Handles: two handles on every node. You set the bend by hand.";
            case STRAIGHT -> "Straight: no bending, node to node.";
            case SMOOTH -> "Smooth: bends itself through every node, so there are no handles. Tightness sets how sharply it turns.";
            case ONE_HANDLE -> "One handle: a single handle between each pair of nodes.";
            case PULLED -> "Pulled: the middle nodes pull the line towards them without it touching them.";
        };
    }

    private void renderCurve(GuiGraphicsExtractor g, int c, int mouseX, int mouseY) {
        LineCurve curve = line.curve;
        int y = caption(g, c, bodyTop(), "Curve", Ui.ACCENT_PAINT);
        int x = colX[c] + 6, w = colW[c] - 11;
        // The line itself, from its flattest side, bent as it is now.
        int rest = 5 * (ROW_H + 1) + (curve.mode == LineCurve.Mode.SMOOTH ? SLIDER_H + 1 : 0) + 2 * (BTN_H + 3) + 6;
        int wellH = Math.max(34, Math.min(96, bodyBottom() - y - rest));
        Ui.roundRect(g, x, y, w, wellH, 3, Ui.WELL);
        drawCurve(g, flat(curve), x + 2, y + 2, w - 4, wellH - 4, 1.2, 3, 5, 1.6);
        y += wellH + 3;
        for (LineCurve.Mode m : LineCurve.Mode.values()) {
            LineCurve demo = demo(m);
            y = row(g, c, y, m.label(), curve.mode == m, Ui.ACCENT_PAINT, 32, (gg, cx, cy, color) -> {
                Ui.roundRect(gg, cx - 16, cy - 7, 32, 14, 2, Ui.WELL);
                drawCurve(gg, demo, cx - 15, cy - 6, 30, 12, 0.6, 0, 2, 1);
            }, curveNote(m), () -> LineMarkers.winCurve(line, m), mouseX, mouseY);
        }
        if (curve.mode == LineCurve.Mode.SMOOTH) {
            y = slider(g, "tight", c, y + 1, "Tightness", curve.tightness, Math.round(curve.tightness * 100) + "%",
                    "Tightness: 0% sweeps wide round each node, 100% runs straight between them.",
                    v -> LineMarkers.winTightness(line, Math.round(v * 20) / 20.0, false),
                    () -> LineMarkers.winTightness(line, curve.tightness, true), mouseX, mouseY);
        }
        y += 3;
        if (curve.canTurnIntoHandles()) {
            button(g, x, y, w, "Turn into handles", 0, true,
                    "Turn into handles: keep this exact shape and get handles to adjust it.",
                    () -> LineMarkers.winToHandles(line), mouseX, mouseY);
            y += BTN_H + 3;
        }
        button(g, x, y, w, "Flip start and end", 0, true, "Flip: swap the start and end nodes.",
                () -> LineMarkers.winFlip(line), mouseX, mouseY);
    }

    private void renderProfile(GuiGraphicsExtractor g, int c, int mouseX, int mouseY) {
        int y = caption(g, c, bodyTop(), "Profile", Ui.ACCENT_USING);
        int marker = PlacementMode.MARKER_LINE.color();
        List<Tile> list = new ArrayList<>();
        for (LineProfile p : LineMarkers.profiles()) {
            String name = switch (p) {
                case NONE -> "Bare line";
                case CUSTOM -> "Drawn";
                default -> LineMarkers.cap(p.name());
            };
            String desc = switch (p) {
                case NONE -> "Bare line: just the curve, no tube round it.";
                case CUSTOM -> "Drawn: sweep an outline you draw yourself along the line.";
                default -> name + ": sweep a " + name.toLowerCase(Locale.ROOT) + " along the line to make a tube.";
            };
            list.add(new Tile(name, line.profile == p, (gg, cx, cy, color) -> profileIcon(gg, p, cx, cy, marker), desc, () -> {
                // Drawn with nothing drawn yet goes straight into drawing it, out in the world.
                if (LineMarkers.winProfile(line, p)) onClose();
            }));
        }
        y = tiles(g, c, y, list, Ui.ACCENT_USING, new int[] {3, 2}, mouseX, mouseY);
        int x = colX[c] + 6, w = colW[c] - 11;
        if (line.profile == LineProfile.CUSTOM) {
            button(g, x, y, w, "Edit drawing", 0, true,
                    "Edit drawing: closes this so you can change the outline on the line. Left-click draws, right-click rubs out.",
                    () -> {
                        LineMarkers.winEditDrawing(line);
                        onClose();
                    }, mouseX, mouseY);
            y += BTN_H + 3;
        }
        if (line.profile == LineProfile.NONE) {
            for (String s : wrap("A bare line is just the curve. Pick an outline to sweep a tube along it.", w - 6)) {
                Ui.text(g, this.font, s, x + 3, y + 3, Ui.DIM);
                y += this.font.lineHeight + 1;
            }
            return;
        }
        y = sub(g, c, y, "Inside");
        segmented(g, x, y, w, new String[] {"Shell", "Solid"}, line.solid ? 1 : 0,
                new String[] {"Shell: only the tube's skin.", "Solid: the whole tube."},
                i -> LineMarkers.winSolid(line, i == 1), mouseX, mouseY);
        y += BTN_H + 4;
        if (!line.solid) {
            toggle(g, c, y, "Capped ends", line.capped, "Capped ends: close the two open ends of the shell.",
                    () -> LineMarkers.winCapped(line, !line.capped), mouseX, mouseY);
        }
    }

    private void renderShape(GuiGraphicsExtractor g, int c, int mouseX, int mouseY) {
        int y = caption(g, c, bodyTop(), "Shape", Ui.ACCENT_PAINT);
        int marker = PlacementMode.MARKER_SHAPE.color();
        int x = colX[c] + 6, w = colW[c] - 11;
        // The shape as a picture, with its size beside it (set by the handles, read here).
        int wellH = 52;
        Ui.roundRect(g, x, y, w, wellH, 3, Ui.WELL);
        solidIcon(g, line.profile, line.ball, x + 34, y + wellH / 2 + 2, 13, marker);
        double e = line.curve.nodes.get(0).r + 0.5;
        String[] size = line.ball ? new String[] {LineMarkers.fmt(2 * e) + " across"}
                : new String[] {LineMarkers.fmt(2 * e) + " wide", LineMarkers.fmt(2 * e * line.stretch) + " deep",
                        LineMarkers.fmt(line.height()) + " high"};
        int lines = size.length + (line.solid ? 0 : 1);
        int ty = y + (wellH - lines * (this.font.lineHeight + 1)) / 2 + 1;
        for (String s : size) {
            Ui.text(g, this.font, s, x + 70, ty, ITEM_TEXT);
            ty += this.font.lineHeight + 1;
        }
        if (!line.solid) Ui.text(g, this.font, "wall " + LineMarkers.fmt(line.wall), x + 70, ty, ITEM_TEXT);
        y += wellH + 4;

        Object[][] kinds = {
                {"Box", LineProfile.SQUARE, false}, {"Cylinder", LineProfile.CIRCLE, false},
                {"Triangle", LineProfile.TRIANGLE, false}, {"Star", LineProfile.STAR, false},
                {"Sphere", LineProfile.CIRCLE, true}};
        List<Tile> list = new ArrayList<>();
        for (Object[] k : kinds) {
            String name = (String) k[0];
            LineProfile p = (LineProfile) k[1];
            boolean ball = (Boolean) k[2];
            list.add(new Tile(name, line.profile == p && line.ball == ball,
                    (gg, cx, cy, color) -> solidIcon(gg, p, ball, cx, cy + 1, 5, marker),
                    name + ": it keeps the size it has.", () -> LineMarkers.winKind(line, p, ball)));
        }
        y = tiles(g, c, y, list, Ui.ACCENT_PAINT, new int[] {5, 3, 2}, mouseX, mouseY);
        y = sub(g, c, y, "Inside");
        segmented(g, x, y, w, new String[] {"Filled", "Hollow"}, line.solid ? 0 : 1,
                new String[] {"Filled: the whole shape.",
                        "Hollow: only the shape's walls. Drag the wall handle on the marker to thicken them."},
                i -> LineMarkers.winSolid(line, i == 0), mouseX, mouseY);
        y += BTN_H + 4;
        if (!line.solid && !line.ball) {
            y = toggle(g, c, y, "Capped ends", line.capped, "Capped ends: close the top and bottom of the hollow shape.",
                    () -> LineMarkers.winCapped(line, !line.capped), mouseX, mouseY);
        }
        button(g, x, Math.max(y + 3, bodyBottom() - BTN_H - 6), w, "Flip top and bottom", 0, true,
                "Flip: swap the bottom and top faces.", () -> LineMarkers.winFlip(line), mouseX, mouseY);
    }

    private String gradientNote(LineGradient gr) {
        String how = switch (gr) {
            case ACROSS -> line.shape ? "from side to side. \"Set the angle\" chooses which side is the top."
                    : "bottom to top of every slice. \"Set the angle\" chooses which way is top.";
            case ALONG -> line.shape ? "from the bottom face to the top face." : "from the start node to the end node.";
            case INSIDE_OUT -> line.shape ? "from the middle out to the skin." : "from the line out to the skin.";
            case OUTSIDE_IN -> line.shape ? "from the skin in to the middle." : "from the skin in to the line.";
        };
        return gr.label + ": a Gradient paint blends " + how;
    }

    private void renderGradient(GuiGraphicsExtractor g, int c, int mouseX, int mouseY) {
        int y = caption(g, c, bodyTop(), "Gradient runs", Ui.ACCENT_PLACED);
        for (LineGradient gr : LineGradient.values()) {
            y = row(g, c, y, gr.label, line.gradient == gr, Ui.ACCENT_PLACED, 22,
                    (gg, cx, cy, color) -> gradientIcon(gg, gr, cx, cy), gradientNote(gr),
                    () -> LineMarkers.winGradient(line, gr), mouseX, mouseY);
        }
        int x = colX[c] + 6, w = colW[c] - 11;
        y += 4;
        boolean across = line.gradient == LineGradient.ACROSS;
        button(g, x, y, w, "Set the angle…", 0, across, across
                        ? "Set the angle: closes this and brings out the T and B grips on the marker; drag one to say which way is top."
                        : "Set the angle: only when the gradient runs Across.", () -> {
                    LineMarkers.winAngle(line);
                    onClose();
                }, mouseX, mouseY);
        y += BTN_H + 5;
        toggle(g, c, y, "Show as gradient", line.gradPreview,
                "Show as gradient: see the active palette's gradient on the marker, live. Places nothing.",
                () -> LineMarkers.winShowGradient(line, !line.gradPreview), mouseX, mouseY);
    }

    private void renderLook(GuiGraphicsExtractor g, int c, int mouseX, int mouseY) {
        MarkerStyle st = line.style;
        int y = caption(g, c, bodyTop(), "Look", Ui.ACCENT_OPTIONS);
        y = sub(g, c, y - 2, st.hasBlock() ? "Faces (covered by block)" : "Faces");
        y = swatches(g, c, y, st.faceColor, "Face colour", rgb -> {
            st.faceColor = st.faceColor == rgb ? MarkerStyle.UNSET : rgb;
            LineMarkers.winStyleSaved(line);
        }, mouseX, mouseY);
        int face = st.facePercent(LineMarkers.defaultFace());
        y = slider(g, "face", c, y, "Opacity", face / 100.0, face + "%",
                "Face opacity: 0% hides the faces, 100% is solid.",
                v -> st.faceOpacity = (int) Math.round(v * 10) * 10, () -> LineMarkers.winStyleSaved(line), mouseX, mouseY);
        y = sub(g, c, y + 1, "Edge lines");
        y = swatches(g, c, y, st.edgeColor, "Edge colour", rgb -> {
            st.edgeColor = st.edgeColor == rgb ? MarkerStyle.UNSET : rgb;
            LineMarkers.winStyleSaved(line);
        }, mouseX, mouseY);
        int edge = st.edgePercent(LineMarkers.defaultEdge());
        y = slider(g, "edge", c, y, "Opacity", edge / 100.0, edge + "%",
                "Edge opacity: 0% hides the edge lines, 100% is solid.",
                v -> st.edgeOpacity = (int) Math.round(v * 10) * 10, () -> LineMarkers.winStyleSaved(line), mouseX, mouseY);

        y = sub(g, c, y + 1, "Show as a block");
        int x = colX[c] + 6, w = colW[c] - 11;
        int bw = buttonWidth("Pick…");
        Ui.roundRect(g, x + 3, y, 16, 16, 2, Ui.WELL);
        if (st.hasBlock()) {
            ItemStack stack = GradientScreen.stackOfId(st.block);
            if (!stack.isEmpty()) g.item(stack, x + 3, y);
        }
        String name = st.hasBlock() ? Gradient.toolDisplayName(st.block) : "None";
        Ui.text(g, this.font, this.font.plainSubstrByWidth(name, w - bw - 30), x + 24, y + 4, st.hasBlock() ? Ui.TEXT : ITEM_TEXT);
        button(g, x + w - bw, y, bw, "Pick…", 0, true,
                "Show as a block: pick one to see its texture on the marker. Places nothing.", this::pickBlock, mouseX, mouseY);
        y += BTN_H + 5;
        y = toggle(g, c, y, "Show faces when obscured", st.facesThrough,
                "Show faces when obscured: see its faces through blocks in front.", () -> {
                    st.facesThrough = !st.facesThrough;
                    LineMarkers.winStyleSaved(line);
                }, mouseX, mouseY);
        y = toggle(g, c, y, "Show edge lines when obscured", st.edgesThrough,
                "Show edge lines when obscured: see its outline through blocks in front.", () -> {
                    st.edgesThrough = !st.edgesThrough;
                    LineMarkers.winStyleSaved(line);
                }, mouseX, mouseY);
        // A link, not a button: it undoes the whole column.
        String reset = "Reset look";
        int ry = Math.max(y + 3, bodyBottom() - this.font.lineHeight - 7);
        boolean hover = over(mouseX, mouseY, x + 3, ry - 2, this.font.width(reset), this.font.lineHeight + 4);
        Ui.text(g, this.font, reset, x + 3, ry, hover ? Ui.TEXT : Ui.SELECTED);
        if (hover) hoverDesc = "Reset look: this marker's colours, opacity and block back to the default.";
        hits.add(new Hit(x + 3, ry - 2, this.font.width(reset), this.font.lineHeight + 4, () -> {
            line.gradPreview = false;
            st.reset();
            LineMarkers.winStyleSaved(line);
        }));
    }

    private void pickBlock() {
        Minecraft mc = Minecraft.getInstance();
        MarkerStyle st = line.style;
        mc.setScreenAndShow(new BlockPickScreen(st.block, id -> {
            // A newly shown block starts solid, whatever the tint's opacity was.
            if (!id.isEmpty() && !st.hasBlock()) st.faceOpacity = MarkerStyle.UNSET;
            st.block = id;
            LineMarkers.winStyleSaved(line);
        }, () -> mc.setScreenAndShow(new MarkerWindow(line, full))));
    }

    /** Eight colour squares; the chosen one is ringed, and clicking it again goes back to the default. */
    private int swatches(GuiGraphicsExtractor g, int c, int y, int chosen, String what, IntConsumer pick, int mouseX, int mouseY) {
        int[] rgbs = StylePage.colors();
        String[] names = StylePage.colorNames();
        int x0 = colX[c] + 11, inner = colW[c] - 21;
        int size = Math.max(6, Math.min(11, (inner + 3) / rgbs.length - 3));
        for (int i = 0; i < rgbs.length; i++) {
            int x = x0 + i * (size + 3);
            boolean on = chosen == rgbs[i];
            if (on) {
                g.fill(x - 2, y - 2, x + size + 2, y + size + 2, Ui.TEXT);
                g.fill(x - 1, y - 1, x + size + 1, y + size + 1, Ui.PANEL_BG);
            }
            g.fill(x, y, x + size, y + size, 0xFF000000 | rgbs[i]);
            if (over(mouseX, mouseY, x - 1, y - 2, size + 3, size + 4)) {
                hoverDesc = what + ": " + names[i] + (on ? " (on). Click it again for the default colour." : ".");
            }
            int rgb = rgbs[i];
            hits.add(new Hit(x - 1, y - 2, size + 3, size + 4, () -> pick.accept(rgb)));
        }
        return y + size + 4;
    }

    private void renderFooter(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int top = py + ph - FOOT_H;
        g.fill(px, top, px + pw, top + 1, Ui.LINE);
        int y = top + (FOOT_H - BTN_H) / 2 + 1, ty = y + (BTN_H - this.font.lineHeight) / 2 + 1;
        int right = px + pw - 10;
        int doneW = buttonWidth("Done") + 8;
        button(g, right - doneW, y, doneW, "Done", 1, true, null, this::onClose, mouseX, mouseY);
        right -= doneW + 5;
        int helpW = buttonWidth("Help");
        if (!full) {
            button(g, right - helpW, y, helpW, "Help", 0, true, null, this::help, mouseX, mouseY);
            right -= helpW + 8;
            String note = "To reshape it, switch to " + (line.shape ? "Shape" : "Line / Spline") + ".";
            Ui.text(g, this.font, this.font.plainSubstrByWidth(note, right - px - 10), px + 10, ty, Ui.DIM);
            return;
        }
        boolean falling = LineMarkers.falling(line);
        String drop = falling ? "Stop it" : "Drop it", undo = "Undo drop";
        String[] digLong = {"Off", "Dig inside", "Dig outside"}, digShort = {"Off", "Inside", "Outside"};
        String delLong = confirmDelete ? "Click again to delete" : "Delete this " + what();
        String delShort = confirmDelete ? "Really?" : "Delete";
        int dropW = buttonWidth(drop), undoW = buttonWidth(undo);
        // Everything spelled out when it fits; captions and long names give way when it does not.
        int segLong = 0, segShort = 0;
        for (int i = 0; i < 3; i++) {
            segLong = Math.max(segLong, this.font.width(digLong[i]) + 12);
            segShort = Math.max(segShort, this.font.width(digShort[i]) + 10);
        }
        segLong *= 3;
        segShort *= 3;
        int capDig = this.font.width("DIG") + 6, capGrav = this.font.width("GRAVITY") + 6;
        int roomy = 10 + capDig + segLong + 10 + capGrav + dropW + 4 + undoW + 12 + helpW + 5 + buttonWidth(delLong) + 5 + doneW + 10;
        int medium = 10 + segLong + 8 + dropW + 4 + undoW + 12 + helpW + 5 + buttonWidth(delShort) + 5 + doneW + 10;
        boolean captions = roomy <= pw, longNames = medium <= pw;
        String del = captions ? delLong : delShort;
        int delW = buttonWidth(del);
        button(g, right - delW, y, delW, del, 2, true,
                "Delete this " + what() + " (the same as middle-click on it). Asks once more first.", () -> {
                    if (!confirmDelete) {
                        confirmDelete = true;
                        return;
                    }
                    LineMarkers.remove(line);
                    ShapeMarkers.saveLines();
                    onClose();
                }, mouseX, mouseY);
        right -= delW + 5;
        button(g, right - helpW, y, helpW, "Help", 0, true, "Help: how " + what() + "s work.", this::help, mouseX, mouseY);

        int x = px + 10;
        if (captions) {
            Ui.text(g, this.font, "DIG", x, ty, Ui.DIM);
            x += capDig;
        }
        String it = what();
        int segW = longNames ? segLong : segShort;
        segmented(g, x, y, segW, longNames ? digLong : digShort, line.dig.ordinal(), new String[] {
                "Dig off: you dig as normal.",
                "Dig inside: within reach of it, only blocks inside this " + it + " break.",
                "Dig outside: blocks inside this " + it + " can't be broken."},
                i -> LineMarkers.winDig(line, LineShape.Dig.values()[i]), mouseX, mouseY);
        x += segW + (captions ? 10 : 8);
        if (captions) {
            Ui.text(g, this.font, "GRAVITY", x, ty, Ui.DIM);
            x += capGrav;
        }
        button(g, x, y, dropW, drop, 0, true, falling ? "Gravity is on: it is falling. Stop it where it is."
                : "Drop it: closes this and lets it fall, tumble and settle where it would come to rest (buried, it pops up first).",
                () -> {
                    LineMarkers.winGravity(line);
                    if (!falling) onClose();
                }, mouseX, mouseY);
        x += dropW + 4;
        boolean can = LineMarkers.canUndoDrop(line);
        button(g, x, y, undoW, undo, 0, can, can ? "Undo drop: put it back where it was before gravity."
                : "Undo drop: nothing to undo yet.", () -> LineMarkers.winUndoDrop(line), mouseX, mouseY);
    }

    private void help() {
        Minecraft.getInstance().setScreenAndShow(GradientScreen.atHelpTopic(line.shape ? "Marker shape" : "Marker line"));
    }

    private void renderDescription(GuiGraphicsExtractor g) {
        int y = bodyBottom();
        g.fill(px, y, px + pw, y + 1, Ui.LINE);
        String text = hoverDesc != null ? hoverDesc
                : !full ? gradientNote(line.gradient)
                : line.shape ? (line.solid ? "Filled: the whole shape." : "Hollow: only the shape's walls. Drag the wall handle on the marker to thicken them.")
                : curveNote(line.curve.mode);
        // A bold name, then what it does, over up to two lines.
        int colon = text.indexOf(':');
        String head = colon > 0 && colon < 34 ? "§l" + text.substring(0, colon) : "";
        String rest = head.isEmpty() ? text : "·" + text.substring(colon + 1);
        int x = px + 10, ty = y + 5, room = pw - 20;
        if (!head.isEmpty()) {
            Ui.text(g, this.font, head, x, ty, Ui.TEXT);
            x += this.font.width(head) + this.font.width(" ");
        }
        StringBuilder cur = new StringBuilder();
        int row = 0;
        for (String word : rest.split(" ")) {
            String candidate = cur.isEmpty() ? word : cur + " " + word;
            if (this.font.width(candidate) > px + 10 + room - x && !cur.isEmpty() && row == 0) {
                Ui.text(g, this.font, cur.toString(), x, ty, Ui.HINT);
                cur = new StringBuilder(word);
                x = px + 10;
                ty += this.font.lineHeight + 1;
                row = 1;
            } else {
                cur = new StringBuilder(candidate);
            }
        }
        Ui.text(g, this.font, this.font.plainSubstrByWidth(cur.toString(), px + 10 + room - x), x, ty, Ui.HINT);
    }

    // ---- pictures -----------------------------------------------------------------------------------

    /** Squares of real screen pixels along a path, so lines stay fine at any GUI scale. */
    private static void stroke(GuiGraphicsExtractor g, double[] xs, double[] ys, boolean closed, double thick, int dash, int color) {
        int s = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
        int t = Math.max(1, (int) Math.round(thick * s));
        g.pose().pushMatrix();
        g.pose().scale(1f / s, 1f / s);
        int n = xs.length, run = 0;
        for (int i = 0; i + 1 < n || (closed && i < n); i++) {
            int j = (i + 1) % n;
            double x0 = xs[i] * s, y0 = ys[i] * s, x1 = xs[j] * s, y1 = ys[j] * s;
            int steps = Math.max(1, (int) Math.ceil(Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)) / Math.max(1.0, t * 0.5)));
            for (int k = 0; k <= steps; k++) {
                if (dash > 0 && (run++ / (dash * s)) % 2 == 1) continue;
                int x = (int) Math.round(x0 + (x1 - x0) * k / steps - t / 2.0), y = (int) Math.round(y0 + (y1 - y0) * k / steps - t / 2.0);
                g.fill(x, y, x + t, y + t, color);
            }
        }
        g.pose().popMatrix();
    }

    private static void polygon(GuiGraphicsExtractor g, double[][] pts, double cx, double cy, double scale, double thick, int dash, int color) {
        double[] xs = new double[pts.length], ys = new double[pts.length];
        for (int i = 0; i < pts.length; i++) {
            xs[i] = cx + pts[i][0] * scale;
            ys[i] = cy - pts[i][1] * scale;
        }
        stroke(g, xs, ys, true, thick, dash, color);
    }

    private static double[][] ellipse(double rx, double ry) {
        double[][] pts = new double[28][];
        for (int i = 0; i < pts.length; i++) {
            double a = 2 * Math.PI * i / pts.length;
            pts[i] = new double[] {Math.cos(a) * rx, Math.sin(a) * ry};
        }
        return pts;
    }

    private static final double[][] BARE = {{-1, -0.5}, {-0.6, 0.55}, {-0.2, 0.6}, {0.1, 0}, {0.35, -0.55}, {0.7, -0.5}, {1, 0.5}};
    private static final double[][] DRAWN = {{-0.9, -0.8}, {-0.9, 0.2}, {-0.2, 0.2}, {-0.2, 0.8}, {0.9, 0.8}, {0.9, -0.2}, {0.2, -0.2}, {0.2, -0.8}};

    /** A line's profile as its outline (the bare line as a little curve, the drawn one dashed). */
    private static void profileIcon(GuiGraphicsExtractor g, LineProfile p, int cx, int cy, int color) {
        switch (p) {
            case NONE -> {
                double[] xs = new double[BARE.length], ys = new double[BARE.length];
                for (int i = 0; i < BARE.length; i++) {
                    xs[i] = cx + BARE[i][0] * 8;
                    ys[i] = cy - BARE[i][1] * 6;
                }
                stroke(g, xs, ys, false, 1, 0, color);
            }
            case CUSTOM -> polygon(g, DRAWN, cx, cy, 6.5, 1, 2, color);
            default -> polygon(g, p.outline(1), cx, cy, p == LineProfile.SQUARE ? 5.5 : 6.5, 1, 0, color);
        }
    }

    /** A shape's kind as a little solid: its outline pushed back a step, a sphere as a ball. */
    private static void solidIcon(GuiGraphicsExtractor g, LineProfile p, boolean ball, int cx, int cy, double r, int color) {
        double thick = r > 8 ? 1.4 : 1;
        if (ball) {
            polygon(g, ellipse(1, 1), cx, cy, r * 1.15, thick, 0, color);
            polygon(g, ellipse(1, 0.36), cx, cy, r * 1.15, thick * 0.7, 0, color);
            return;
        }
        if (p == LineProfile.CIRCLE) {
            // A cylinder: its far rim faint, its sides, its near rim.
            double ry = r * 0.4, hh = r * 0.7;
            polygon(g, ellipse(1, 0.4), cx, cy + hh, r, thick * 0.7, 0, Ui.mix(color, Ui.WELL, 0.45));
            stroke(g, new double[] {cx - r, cx - r}, new double[] {cy - hh, cy + hh}, false, thick, 0, color);
            stroke(g, new double[] {cx + r, cx + r}, new double[] {cy - hh, cy + hh}, false, thick, 0, color);
            polygon(g, ellipse(1, 0.4), cx, cy - hh, r, thick, 0, color);
            return;
        }
        double[][] o = p.outline(1);
        if (r <= 8) {
            polygon(g, o, cx, cy, p == LineProfile.SQUARE ? r : r * 1.2, thick, 0, color);
            return;
        }
        double dx = r * 0.55, dy = r * 0.45;
        int back = Ui.mix(color, Ui.WELL, 0.45);
        polygon(g, o, cx + dx / 2, cy - dy / 2, r, thick * 0.7, 0, back);
        if (o.length <= 10) {
            for (double[] v : o) {
                stroke(g, new double[] {cx - dx / 2 + v[0] * r, cx + dx / 2 + v[0] * r},
                        new double[] {cy + dy / 2 - v[1] * r, cy - dy / 2 - v[1] * r}, false, thick * 0.7, 0, back);
            }
        }
        polygon(g, o, cx - dx / 2, cy + dy / 2, r, thick, 0, color);
    }

    /** How the gradient runs, in a four-block palette: stripes, a bar, or rings. */
    private static void gradientIcon(GuiGraphicsExtractor g, LineGradient gr, int cx, int cy) {
        int n = BANDS.length;
        switch (gr) {
            case ACROSS -> {
                // First block at the bottom.
                for (int i = 0; i < n; i++) {
                    g.enableScissor(cx - 6, cy + 6 - (i + 1) * 3, cx + 6, cy + 6 - i * 3);
                    Ui.roundRect(g, cx - 6, cy - 6, 12, 12, 6, BANDS[i]);
                    g.disableScissor();
                }
            }
            case ALONG -> {
                for (int i = 0; i < n; i++) {
                    g.enableScissor(cx - 10 + i * 5, cy - 4, cx - 10 + (i + 1) * 5, cy + 4);
                    Ui.roundRect(g, cx - 10, cy - 4, 20, 8, 4, BANDS[i]);
                    g.disableScissor();
                }
            }
            default -> {
                boolean out = gr == LineGradient.INSIDE_OUT;
                int[] size = {12, 9, 6, 3};
                for (int i = 0; i < n; i++) {
                    // The biggest disc is the skin: the last block when it runs inside out.
                    int color = BANDS[out ? n - 1 - i : i];
                    Ui.roundRect(g, cx - size[i] / 2, cy - size[i] / 2, size[i], size[i], (size[i] + 1) / 2, color);
                }
            }
        }
    }

    private static final Map<LineCurve.Mode, LineCurve> DEMOS = new HashMap<>();

    /**
     * Three nodes bent as {@code m}: the little picture beside each curve's name. Each is set up
     * to show what is its own: the handle bar across the top node, the tent, the arch, the two
     * swept pieces with their one handle each, and the arch that never reaches its middle node.
     */
    private static LineCurve demo(LineCurve.Mode m) {
        return DEMOS.computeIfAbsent(m, mode -> {
            LineCurve c = new LineCurve();
            Vec3 a = new Vec3(0, 60, 0), b = new Vec3(50, 0, 0), d = new Vec3(100, 60, 0);
            switch (mode) {
                case HANDLES -> {
                    c.nodes.add(new LineCurve.Node(a, Vec3.ZERO, new Vec3(0, -40, 0)));
                    c.nodes.add(new LineCurve.Node(b, new Vec3(-34, 0, 0), new Vec3(34, 0, 0)));
                    c.nodes.add(new LineCurve.Node(d, new Vec3(0, -40, 0), Vec3.ZERO));
                }
                case ONE_HANDLE -> {
                    c.nodes.add(new LineCurve.Node(a, Vec3.ZERO, new Vec3(42, -6, 0)));
                    c.nodes.add(new LineCurve.Node(b, Vec3.ZERO, new Vec3(8, 54, 0)));
                    c.nodes.add(new LineCurve.Node(d));
                }
                default -> {
                    c.nodes.add(new LineCurve.Node(a));
                    c.nodes.add(new LineCurve.Node(b));
                    c.nodes.add(new LineCurve.Node(d));
                }
            }
            c.mode = mode;
            return c;
        });
    }

    /** {@code c} seen from its flattest side: the two directions it spreads most in, as x and y. */
    private static LineCurve flat(LineCurve c) {
        double[] lo = {1e18, 1e18, 1e18}, hi = {-1e18, -1e18, -1e18};
        for (LineCurve.Node n : c.nodes) {
            double[] v = {n.p.x, n.p.y, n.p.z};
            for (int k = 0; k < 3; k++) {
                lo[k] = Math.min(lo[k], v[k]);
                hi[k] = Math.max(hi[k], v[k]);
            }
        }
        int drop = 0;
        for (int k = 1; k < 3; k++) if (hi[k] - lo[k] < hi[drop] - lo[drop]) drop = k;
        int d = drop;
        LineCurve out = c.copy();
        for (LineCurve.Node n : out.nodes) {
            n.p = flatten(n.p, d);
            n.in = flatten(n.in, d);
            n.out = flatten(n.out, d);
        }
        return out;
    }

    /** Looking along axis {@code drop}: up stays up on screen; from above, north is up. */
    private static Vec3 flatten(Vec3 v, int drop) {
        return switch (drop) {
            case 0 -> new Vec3(v.z, -v.y, 0);
            case 1 -> new Vec3(v.x, v.z, 0);
            default -> new Vec3(v.x, -v.y, 0);
        };
    }

    /**
     * A flat curve fitted into a box: the line, the handles its mode gives you, and for Pulled
     * the path of the nodes it is pulled towards. {@code node} is the size of the node squares
     * (0 for none), {@code pad} the room kept round the picture, {@code dot} the handle ends' size.
     */
    private static void drawCurve(GuiGraphicsExtractor g, LineCurve c, int x, int y, int w, int h, double thick,
                                  int node, double pad, double dot) {
        int segs = c.segments();
        if (segs < 1) return;
        int per = 16;
        double[] xs = new double[segs * per + 1], ys = new double[segs * per + 1];
        for (int s = 0; s < segs; s++) {
            for (int k = 0; k < per; k++) {
                Vec3 p = c.point(s, k / (double) per);
                xs[s * per + k] = p.x;
                ys[s * per + k] = p.y;
            }
        }
        Vec3 end = c.point(segs - 1, 1);
        xs[segs * per] = end.x;
        ys[segs * per] = end.y;
        boolean two = c.mode == LineCurve.Mode.HANDLES, one = c.mode == LineCurve.Mode.ONE_HANDLE;
        boolean handles = two || one;
        // Fit everything that will be drawn, keeping the line's proportions.
        double minX = 1e18, minY = 1e18, maxX = -1e18, maxY = -1e18;
        List<double[]> ends = new ArrayList<>();
        int last = c.nodes.size() - 1;
        for (int i = 0; i <= last; i++) {
            LineCurve.Node n = c.nodes.get(i);
            ends.add(new double[] {n.p.x, n.p.y});
            if (handles && i < last) ends.add(new double[] {n.p.x + n.out.x, n.p.y + n.out.y});
            if (handles && two && i > 0) ends.add(new double[] {n.p.x + n.in.x, n.p.y + n.in.y});
        }
        for (int i = 0; i < xs.length; i++) ends.add(new double[] {xs[i], ys[i]});
        for (double[] e : ends) {
            minX = Math.min(minX, e[0]);
            maxX = Math.max(maxX, e[0]);
            minY = Math.min(minY, e[1]);
            maxY = Math.max(maxY, e[1]);
        }
        double scale = Math.min((w - 2 * pad) / Math.max(1e-6, maxX - minX), (h - 2 * pad) / Math.max(1e-6, maxY - minY));
        double ox = x + (w - (maxX - minX) * scale) / 2 - minX * scale, oy = y + (h - (maxY - minY) * scale) / 2 - minY * scale;
        for (int i = 0; i < xs.length; i++) {
            xs[i] = ox + xs[i] * scale;
            ys[i] = oy + ys[i] * scale;
        }
        int bend = 0xFF000000 | (Ui.BEND & 0xFFFFFF);
        if (c.mode == LineCurve.Mode.PULLED) {
            double[] hx = new double[last + 1], hy = new double[last + 1];
            for (int i = 0; i <= last; i++) {
                hx[i] = ox + c.nodes.get(i).p.x * scale;
                hy[i] = oy + c.nodes.get(i).p.y * scale;
            }
            stroke(g, hx, hy, false, 0.5, 2, Ui.DIM);
        }
        if (handles) {
            for (int i = 0; i <= last; i++) {
                LineCurve.Node n = c.nodes.get(i);
                double nx = ox + n.p.x * scale, ny = oy + n.p.y * scale;
                if (i < last) {
                    double ex = nx + n.out.x * scale, ey = ny + n.out.y * scale;
                    stroke(g, new double[] {nx, ex}, new double[] {ny, ey}, false, 0.5, 0, bend);
                    if (one) {
                        // The one handle belongs to the whole piece: tie it to the far node too.
                        LineCurve.Node b = c.nodes.get(i + 1);
                        stroke(g, new double[] {ex, ox + b.p.x * scale}, new double[] {ey, oy + b.p.y * scale}, false, 0.5, 2, bend);
                    }
                    stroke(g, new double[] {ex, ex}, new double[] {ey, ey}, false, dot, 0, bend);
                }
                if (two && i > 0) {
                    double ex = nx + n.in.x * scale, ey = ny + n.in.y * scale;
                    stroke(g, new double[] {nx, ex}, new double[] {ny, ey}, false, 0.5, 0, bend);
                    stroke(g, new double[] {ex, ex}, new double[] {ey, ey}, false, dot, 0, bend);
                }
            }
        }
        stroke(g, xs, ys, false, thick, 0, PlacementMode.MARKER_LINE.color());
        if (node > 0) {
            for (int i = 0; i <= last; i++) {
                int nx = (int) Math.round(ox + c.nodes.get(i).p.x * scale), ny = (int) Math.round(oy + c.nodes.get(i).p.y * scale);
                int color = i == 0 ? Ui.START : i == last ? Ui.END : Ui.TEXT;
                g.fill(nx - node / 2, ny - node / 2, nx - node / 2 + node, ny - node / 2 + node, 0xFF000000 | (color & 0xFFFFFF));
            }
        }
    }

    private List<String> wrap(String text, int width) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : text.split(" ")) {
            String candidate = cur.isEmpty() ? word : cur + " " + word;
            if (this.font.width(candidate) > width && !cur.isEmpty()) {
                out.add(cur.toString());
                cur = new StringBuilder(word);
            } else {
                cur = new StringBuilder(candidate);
            }
        }
        if (!cur.isEmpty()) out.add(cur.toString());
        return out;
    }

    // ---- input --------------------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return true;
        double mx = event.x(), my = event.y();
        if (!Ui.inside(mx, my, px, py, pw, ph)) {
            onClose(); // a click outside the window puts it away
            return true;
        }
        boolean wasConfirming = confirmDelete;
        List<Hit> now = List.copyOf(hits);
        for (int i = now.size() - 1; i >= 0; i--) {
            Hit h = now.get(i);
            if (!Ui.inside(mx, my, h.x(), h.y(), h.w(), h.h())) continue;
            h.action().run();
            if (sliding != null) slideTo(mx);
            break;
        }
        // Anything but a second click on Delete calls the delete off.
        if (wasConfirming && this.minecraft != null && this.minecraft.gui.screen() == this) confirmDelete = false;
        return true;
    }

    private void slideTo(double mx) {
        Slide s = slides.get(sliding);
        if (s != null) s.set().accept(Math.max(0, Math.min(1, (mx - s.x() - 2) / Math.max(1.0, s.w() - 4))));
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (sliding != null) {
            slideTo(event.x());
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (sliding != null) {
            Slide s = slides.get(sliding);
            sliding = null;
            if (s != null) s.done().run();
            return true;
        }
        return super.mouseReleased(event);
    }
}
