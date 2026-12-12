package co.fax.wang;

import co.fax.wang.config.ConfigManager;
import co.fax.wang.config.GradientConfig;
import co.fax.wang.config.QuickSnapshot;
import co.fax.wang.palette.Palette;
import co.fax.wang.palette.PaletteKind;
import co.fax.wang.palette.PaletteStore;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Quick select's Recent bar: the last {@link #MAX} set-ups, newest first, saved in the config.
 * An entry is a snapshot of everything quick select shows (paint type, what it paints with,
 * placement mode, options), so picking one puts the whole panel back to it. A set-up is
 * remembered once it has been painted with (or, for a marker mode, chosen), and a set-up that is
 * already in the bar moves to the front instead of being added twice.
 */
public final class QuickRecent {

    public static final int MAX = 20;
    public static final String PALETTE = "PALETTE", PATTERN = "PATTERN", BLOCK = "BLOCK", MATCH = "MATCH";

    private QuickRecent() {}

    public static List<QuickSnapshot> list() {
        return ConfigManager.get().quickRecent;
    }

    /** The set-up as it stands right now. */
    public static QuickSnapshot capture() {
        GradientConfig cfg = ConfigManager.get();
        QuickSnapshot s = new QuickSnapshot();
        s.mode = cfg.placementMode.name();
        s.paint = cfg.activePaintType.name();
        if (cfg.activePaintType == PaintType.SOLID) {
            if (cfg.solidMatch == SolidMatch.SELECTED) {
                s.kind = BLOCK;
                s.value = cfg.solidBlock;
                s.label = cfg.solidBlock.isEmpty() ? "No block" : Gradient.toolDisplayName(cfg.solidBlock);
            } else {
                s.kind = MATCH;
                s.value = cfg.solidMatch.name();
                s.label = cfg.solidMatch.displayName();
            }
        } else {
            PaletteKind kind = Gradient.kindFor(cfg.activePaintType);
            Palette p = PaletteStore.activeOf(kind);
            s.kind = kind == PaletteKind.PATTERN ? PATTERN : PALETTE;
            s.value = p == null ? "" : p.id;
            s.label = p == null ? "None yet" : p.name;
        }
        s.fillVoids = cfg.faceFillVoids;
        s.placeInAir = cfg.placeInAir;
        s.smartFluid = cfg.smartFluidPlacement;
        s.onlyInside = cfg.onlyInsideMarkers;
        s.perpSnap = cfg.perpSnapDegrees;
        return s;
    }

    /** Remember the current set-up: to the front, replacing the same set-up if it is already there. */
    public static void recordCurrent() {
        QuickSnapshot s = capture();
        List<QuickSnapshot> list = list();
        String key = key(s);
        if (!list.isEmpty() && key(list.get(0)).equals(key)) return;
        list.removeIf(e -> key(e).equals(key));
        list.add(0, s);
        while (list.size() > MAX) list.remove(list.size() - 1);
        ConfigManager.save();
    }

    /** Put everything back to {@code s} and move it to the front. */
    public static void apply(QuickSnapshot s) {
        GradientConfig cfg = ConfigManager.get();
        PlacementMode mode = PlacementMode.byName(s.mode);
        if (mode.places()) {
            PaintType type = paintOf(s);
            cfg.activePaintType = type;
            switch (s.kind) {
                case BLOCK -> {
                    cfg.solidMatch = SolidMatch.SELECTED;
                    cfg.solidExcludedBlocks.remove(s.value);
                    cfg.solidBlock = s.value;
                }
                case MATCH -> {
                    try {
                        cfg.solidMatch = SolidMatch.valueOf(s.value);
                    } catch (IllegalArgumentException ignored) {
                        // an old name: leave the match mode as it is
                    }
                }
                default -> {
                    if (PaletteStore.byId(s.value) != null) PaletteStore.setActive(s.value);
                }
            }
            cfg.faceFillVoids = s.fillVoids;
            cfg.placeInAir = s.placeInAir;
            cfg.smartFluidPlacement = s.smartFluid;
            cfg.onlyInsideMarkers = s.onlyInside;
            cfg.perpSnapDegrees = s.perpSnap == 90 ? 90 : 45;
        }
        cfg.placementMode = mode;
        ConfigManager.save();
        List<QuickSnapshot> list = list();
        list.remove(s);
        list.add(0, s);
    }

    public static void remove(QuickSnapshot s) {
        list().remove(s);
        ConfigManager.save();
    }

    public static void clear() {
        list().clear();
        ConfigManager.save();
    }

    /** True while {@code s} is exactly what is set now. */
    public static boolean isActive(QuickSnapshot s) {
        return key(s).equals(key(capture()));
    }

    public static PaintType paintOf(QuickSnapshot s) {
        try {
            return PaintType.valueOf(s.paint);
        } catch (IllegalArgumentException e) {
            return PaintType.GRADIENT;
        }
    }

    /** The small top line of an entry: "Gradient · Face any", or "Marker" for a marker mode. */
    public static String title(QuickSnapshot s) {
        PlacementMode mode = PlacementMode.byName(s.mode);
        return mode.places() ? paintOf(s).label() : mode == PlacementMode.DISABLED ? "Tool" : "Marker";
    }

    /** The main line: the palette, pattern or block by its current name, or the marker mode. */
    public static String label(QuickSnapshot s) {
        PlacementMode mode = PlacementMode.byName(s.mode);
        if (!mode.places()) return mode.shortName();
        if (PALETTE.equals(s.kind) || PATTERN.equals(s.kind)) {
            Palette p = PaletteStore.byId(s.value);
            if (p != null) return p.name;
        }
        return s.label;
    }

    /** A Solid block's icon, or null. */
    public static ItemStack icon(QuickSnapshot s) {
        if (!BLOCK.equals(s.kind) || !PlacementMode.byName(s.mode).places()) return null;
        ItemStack st = GradientScreen.stackOfId(s.value);
        return st.isEmpty() ? null : st;
    }

    /** Two set-ups are the same when everything quick select shows matches. */
    private static String key(QuickSnapshot s) {
        PlacementMode mode = PlacementMode.byName(s.mode);
        if (!mode.places()) return "M:" + mode.name();
        PaintType type = paintOf(s);
        StringBuilder b = new StringBuilder();
        b.append(type.name()).append('|').append(s.kind).append('|').append(s.value).append('|').append(mode.name());
        // Only the options this set-up uses tell two entries apart.
        if (PlaceOptions.fillVoidsApplies(mode)) b.append("|fv").append(s.fillVoids);
        if (PlaceOptions.placeInAirApplies(mode)) b.append("|pa").append(s.placeInAir);
        if (PlaceOptions.smartFluidApplies(mode, type)) b.append("|sf").append(s.smartFluid);
        if (PlaceOptions.onlyInsideApplies(mode)) b.append("|oi").append(s.onlyInside);
        if (PlaceOptions.perpSnapApplies(mode, type)) b.append("|ps").append(s.perpSnap);
        return b.toString();
    }
}
