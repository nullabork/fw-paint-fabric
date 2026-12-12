package co.fax.wang.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.font.glyphs.EffectGlyph;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;

/**
 * The design system every FW Paint screen draws with: the colours, the font, and the few shapes
 * the parts share. The interactive parts are {@link Segmented} (a switch of 2–5 visible choices),
 * {@link Toggle} (an on/off row), {@link FlatButton} and {@link ValueSlider} — plain classes the
 * host screen lays out, renders and routes clicks to.
 *
 * <p>The look: a dark slate panel on a near-black page, flat filled cards with no outlines,
 * rounded buttons and switches, one blue for controls, and one accent per area of "your paint".
 * A selected item is square-cornered with an accent bar down its left and a lighter background.
 */
public final class Ui {
    private Ui() {}

    // ---- colours ------------------------------------------------------------------------------------

    /** The page behind the panel. */
    public static final int BACKDROP = 0xF50C0F0C;
    /** The panel every screen sits in. */
    public static final int PANEL_BG = 0xFF15171C;
    /** A card, a list row, a button, a text box: one step lighter than the panel. */
    public static final int CARD = 0xFF1C2029;
    public static final int CARD_HOVER = 0xFF252A35;
    /** Wells: previews, slots. */
    public static final int WELL = 0xFF0D1016;

    /** Primary text. */
    public static final int TEXT = 0xFFE8EAF0;
    /** Secondary text: hints, captions, descriptions. */
    public static final int HINT = 0xFFA3A9B8;
    /** Section captions, disabled / not applicable. */
    public static final int DIM = 0xFF8F96A6;
    /** Controls: the selected segment, an on switch, the primary button, a slider's fill. */
    public static final int SELECTED = 0xFF6EA8FF;
    public static final int SELECTED_HOVER = 0xFF8ABAFF;
    public static final int SELECTED_FILL = 0x336EA8FF;
    /** Text on a {@link #SELECTED} fill. */
    public static final int ON_SELECTED = 0xFF0D1016;
    /** In use — what will paint now. */
    public static final int IN_USE = 0xFF8FD6A0;
    /** Missing blocks, destructive actions. */
    public static final int MISSING = 0xFFFFB38A;
    /** Attention: a non-default option, or a session-only toggle. */
    public static final int ATTENTION = 0xFFFFD27A;
    /** Hairlines between rows and areas. */
    public static final int LINE = 0xFF2A2F3A;
    /** Control tracks and input borders. */
    public static final int BORDER = 0xFF3A3F4C;
    public static final int KNOB = 0xFFC5CAD6;
    public static final int HOVER = 0x14FFFFFF;
    public static final int PANEL = WELL;

    /**
     * Area accents: one colour per line of the Paint screen's rail, and the same colour on that
     * area's column in quick select. Options is a neutral grey so the other three keep their meaning.
     */
    public static final int ACCENT_PAINT = 0xFF6EA8FF;
    public static final int ACCENT_USING = 0xFF7ED68A;
    public static final int ACCENT_PLACED = 0xFFE59AD9;
    public static final int ACCENT_OPTIONS = 0xFFC5CAD6;

    // In-world marker colours, by what a control does when dragged.
    public static final int START = 0xFF2BB5B0;
    public static final int END = 0xFFE89A2C;
    public static final int MOVE = 0xFFFFFFFF;
    public static final int SIZE = 0xFF4CC46A;
    public static final int TURN = 0xFF4A7BE0;
    public static final int BEND = 0xFFE46FB0;
    public static final int OPTIONS = 0xFF9A9A9A;

    /** Height of a {@link #section} caption, including the gap under it. */
    public static final int SECTION_H = 13;
    /** Height of one control row ({@link Segmented}, {@link Toggle}, {@link FlatButton}). */
    public static final int ROW_H = 16;

    // ---- font ---------------------------------------------------------------------------------------

    private static final FontDescription UI_FONT =
            new FontDescription.Resource(Identifier.fromNamespaceAndPath("gradient", "ui"));
    private static Font font;

    /**
     * The mod's own font (Pixelify Sans, with the game's font behind it for anything it lacks).
     * It is the game's text renderer with our font standing in for the default one, so plain
     * strings draw and measure in it without every call site saying so. Falls back to the game's
     * font if that renderer cannot be wrapped.
     */
    public static Font font() {
        if (font != null) return font;
        Font base = Minecraft.getInstance().font;
        try {
            java.lang.reflect.Field f = Font.class.getDeclaredField("provider");
            f.setAccessible(true);
            Font.Provider p = (Font.Provider) f.get(base);
            font = new Font(new Font.Provider() {
                @Override
                public GlyphSource glyphs(FontDescription d) {
                    return p.glyphs(FontDescription.DEFAULT.equals(d) ? UI_FONT : d);
                }

                @Override
                public EffectGlyph effect() {
                    return p.effect();
                }
            });
        } catch (ReflectiveOperationException | RuntimeException e) {
            font = base;
        }
        return font;
    }

    /** Text without the game's drop shadow (the panel is dark enough not to need one). */
    public static void text(GuiGraphicsExtractor g, Font f, String s, int x, int y, int color) {
        g.text(f, s, x, y, color, false);
    }

    /** A heading: the same font half as big again. Its height is {@link #TITLE_H}. */
    public static void title(GuiGraphicsExtractor g, Font f, String s, int x, int y, int color) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(1.5f, 1.5f);
        g.text(f, s, 0, 0, color, false);
        g.pose().popMatrix();
    }

    public static final int TITLE_H = 14;

    public static int titleWidth(Font f, String s) {
        return (int) Math.ceil(f.width(s) * 1.5);
    }

    // ---- shapes -------------------------------------------------------------------------------------

    /**
     * A filled rectangle with rounded corners of radius {@code r} (in GUI pixels). Drawn in real
     * screen pixels so the curve stays smooth at any GUI scale.
     */
    public static void roundRect(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
        if (w <= 0 || h <= 0) return;
        int s = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
        int rr = Math.min(r * s, Math.min(w, h) * s / 2);
        if (rr <= 1) {
            g.fill(x, y, x + w, y + h, color);
            return;
        }
        g.pose().pushMatrix();
        g.pose().scale(1f / s, 1f / s);
        int px = x * s, py = y * s, pw = w * s, ph = h * s;
        for (int i = 0; i < rr; i++) {
            double dy = rr - i - 0.5;
            int in = (int) Math.round(rr - Math.sqrt(rr * (double) rr - dy * dy));
            g.fill(px + in, py + i, px + pw - in, py + i + 1, color);
            g.fill(px + in, py + ph - i - 1, px + pw - in, py + ph - i, color);
        }
        g.fill(px, py + rr, px + pw, py + ph - rr, color);
        g.pose().popMatrix();
    }

    /** A rounded outline, one GUI pixel thick: the fill colour of what is inside goes in {@code inner}. */
    public static void roundOutline(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color, int inner) {
        roundRect(g, x, y, w, h, r, color);
        roundRect(g, x + 1, y + 1, w - 2, h - 2, Math.max(0, r - 1), inner);
    }

    /** A selectable item at rest: a flat square card. */
    public static void card(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean hover) {
        g.fill(x, y, x + w, y + h, hover ? CARD_HOVER : CARD);
    }

    /**
     * The selected state everywhere: square corners, an accent bar down the left edge, and a
     * background a little lighter than (and tinted towards) what it sits on.
     */
    public static void selected(GuiGraphicsExtractor g, int x, int y, int w, int h, int accent) {
        g.fill(x, y, x + w, y + h, mix(0xFF20242E, accent, 0.10));
        g.fill(x, y, x + 2, y + h, accent);
    }

    /** {@code a} moved {@code t} of the way to {@code b} (opaque). */
    public static int mix(int a, int b, double t) {
        int r = (int) Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int gr = (int) Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = (int) Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return 0xFF000000 | (r << 16) | (gr << 8) | bl;
    }

    public static void outline(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y + 1, x + 1, y + h - 1, color);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    /**
     * A section caption: small upper-case grey letters, with an optional note right-aligned on
     * the same line. Returns the y just under it.
     */
    public static int section(GuiGraphicsExtractor g, Font font, int x, int y, int w, String title, String note) {
        String caps = title.toUpperCase(java.util.Locale.ROOT);
        text(g, font, caps, x, y, DIM);
        if (note != null && !note.isEmpty()) {
            String n = font.plainSubstrByWidth(note, Math.max(0, w - font.width(caps) - 12));
            text(g, font, n, x + w - font.width(n), y, HINT);
        }
        return y + SECTION_H;
    }

    /** One grey hint line (how to use the list above it), clipped to {@code w}. */
    public static void hint(GuiGraphicsExtractor g, Font font, int x, int y, int w, String text) {
        text(g, font, font.plainSubstrByWidth(text, w), x, y, HINT);
    }

    /** The small yellow dot that marks a session-only toggle (it resets on relaunch). */
    public static void sessionDot(GuiGraphicsExtractor g, int x, int y) {
        roundRect(g, x, y, 4, 4, 2, ATTENTION);
    }

    public static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
