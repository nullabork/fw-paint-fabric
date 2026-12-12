package co.fax.wang;

import co.fax.wang.config.ConfigManager;
import co.fax.wang.config.GradientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * The Place options (Don't match palette, Fill voids first, Place in air, Only place inside
 * markers, Perp snap) and the mode
 * descriptions, shared by the Place tab, the wheel's Place ring and the HUD so all three agree on
 * which option applies to which mode and what each mode is called.
 *
 * <p>Which options apply follows {@link PaintPlacer}: Don't match palette filters the Face modes'
 * selection (Face any, Face target, Face perp); Fill voids first levels in-marker Face any/target
 * fills; Place in air and Only place inside markers work in every placing mode; Perp snap sets the Face perp run direction and
 * the plane of any Pattern placement.
 */
public final class PlaceOptions {

    private PlaceOptions() {}

    public static boolean dontMatchApplies(PlacementMode m) {
        return m.isFace() || m == PlacementMode.FACE_PERP;
    }

    public static boolean fillVoidsApplies(PlacementMode m) {
        return m.isFace();
    }

    public static boolean placeInAirApplies(PlacementMode m) {
        return m.places();
    }

    public static boolean onlyInsideApplies(PlacementMode m) {
        return m.places();
    }

    public static boolean perpSnapApplies(PlacementMode m, PaintType type) {
        return m == PlacementMode.FACE_PERP || (m.places() && type == PaintType.PATTERN);
    }

    /** Smart fluid placement only matters while painting buckets, which only Solid does. */
    public static boolean smartFluidApplies(PlacementMode m, PaintType type) {
        return type == PaintType.SOLID && PaintPlacer.smartFluidApplies(m);
    }

    /**
     * One on/off Place option: its name, the one-line note under it, the longer sentence quick
     * select shows, whether it is session-only, and which mode / paint type it applies to.
     */
    public record Opt(String name, String note, String longNote, boolean session, BooleanSupplier get,
                      Consumer<Boolean> set, BiPredicate<PlacementMode, PaintType> applies) {
        /** Does it apply to what is selected right now? */
        public boolean appliesNow() {
            GradientConfig c = ConfigManager.get();
            return applies.test(c.placementMode, c.activePaintType);
        }
    }

    private static final List<Opt> OPTS = List.of(
            new Opt("Don't match palette", "Don't spread over what you just painted.",
                    "Stop the Face modes spreading over blocks of your current palette, pattern or Solid "
                            + "block. Resets on relaunch.", true,
                    () -> Gradient.dontMatchPalette, v -> Gradient.dontMatchPalette = v,
                    (m, t) -> dontMatchApplies(m)),
            new Opt("Fill voids first", "In markers: level the gaps first.",
                    "Face any / Face target in markers: level the gaps before growing outward.", false,
                    () -> ConfigManager.get().faceFillVoids,
                    v -> { ConfigManager.get().faceFillVoids = v; ConfigManager.save(); },
                    (m, t) -> fillVoidsApplies(m)),
            new Opt("Place in air", "Paint at reach when aiming at nothing.",
                    "Place blocks with nothing next to them straight into the air; aim at the sky to "
                            + "paint at reach.", false,
                    () -> ConfigManager.get().placeInAir,
                    v -> { ConfigManager.get().placeInAir = v; ConfigManager.save(); },
                    (m, t) -> placeInAirApplies(m)),
            new Opt("Smart fluid placement", "Water: pour every other cell, the gaps fill themselves.",
                    "Painting water from buckets: pour every other cell and let the gaps turn into "
                            + "sources by themselves.", false,
                    () -> ConfigManager.get().smartFluidPlacement,
                    v -> { ConfigManager.get().smartFluidPlacement = v; ConfigManager.save(); },
                    PlaceOptions::smartFluidApplies),
            new Opt("Only place inside markers", "A click on a marker's outside places nothing.",
                    "A click that would start painting on the outside of a marker places nothing.", false,
                    () -> ConfigManager.get().onlyInsideMarkers,
                    v -> { ConfigManager.get().onlyInsideMarkers = v; ConfigManager.save(); },
                    (m, t) -> onlyInsideApplies(m)));

    /** The on/off options, in the order every screen lists them. Perp snap (45° / 90°) is separate. */
    public static List<Opt> toggles() {
        return OPTS;
    }

    // ---- toggles (wheel + Place tab) ----------------------------------------------------------------

    public static void toggleFillVoids() {
        GradientConfig c = ConfigManager.get();
        c.faceFillVoids = !c.faceFillVoids;
        ConfigManager.save();
        flash("Fill voids first " + (c.faceFillVoids ? "on" : "off"));
    }

    public static void togglePlaceInAir() {
        GradientConfig c = ConfigManager.get();
        c.placeInAir = !c.placeInAir;
        ConfigManager.save();
        flash("Place in air " + (c.placeInAir ? "on" : "off"));
    }

    public static void togglePerpSnap() {
        GradientConfig c = ConfigManager.get();
        c.perpSnapDegrees = c.perpSnapDegrees == 45 ? 90 : 45;
        ConfigManager.save();
        flash("Perp snap " + c.perpSnapDegrees + "°");
    }

    private static void flash(String what) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.sendOverlayMessage(Component.literal(Gradient.message("Place", what, null)));
    }

    /**
     * The HUD's yellow lines: options that apply to {@code mode} and are switched away from their
     * default, or session-only and on. Empty when everything is as it ships.
     */
    public static List<String> attentionLines(GradientConfig cfg, PlacementMode mode) {
        List<String> out = new ArrayList<>();
        if (Gradient.dontMatchPalette && dontMatchApplies(mode)) out.add("● Don't match palette");
        if (!cfg.faceFillVoids && fillVoidsApplies(mode)) out.add("Fill voids first: off");
        if (!cfg.placeInAir && placeInAirApplies(mode)) out.add("Place in air: off");
        if (!cfg.smartFluidPlacement && smartFluidApplies(mode, cfg.activePaintType)) {
            out.add("Smart fluid placement: off");
        }
        if (cfg.onlyInsideMarkers && onlyInsideApplies(mode)) out.add("Only inside markers: on");
        if (cfg.perpSnapDegrees != 45 && perpSnapApplies(mode, cfg.activePaintType)) {
            out.add("Perp snap " + cfg.perpSnapDegrees + "°");
        }
        return out;
    }

    // ---- mode descriptions --------------------------------------------------------------------------
    // Keyed by enum name (not constant) so shape modes renamed or merged elsewhere still compile;
    // an unknown name just has no description.

    /** A few words for a Place tab tile. */
    public static String shortDescription(PlacementMode m) {
        return switch (m.name()) {
            case "SINGLE" -> "One column";
            case "FACE" -> "Whole surface";
            case "FACE_TARGET" -> "Same block only";
            case "FACE_PERP" -> "Run across face";
            case "FILL3D" -> "Blob round click";
            case "DISABLED" -> "Tool does nothing";
            case "MARKER_SHAPE" -> "Box, tube, ball";
            case "MARKER_LINE" -> "Nodes, tubes";
            default -> "";
        };
    }

    /** One sentence: the wheel's hover text and the Place tab's hover hint. */
    public static String description(PlacementMode m) {
        return switch (m.name()) {
            case "SINGLE" -> "One column out of the face you click.";
            case "FACE" -> "The whole connected surface grows at once.";
            case "FACE_TARGET" -> "Like Face any, but only the block type you click.";
            case "FACE_PERP" -> "A one-block-wide run across the face, along your view.";
            case "FILL3D" -> "A blob growing out around the clicked block.";
            case "DISABLED" -> "The paint tool does nothing; clicks work as normal.";
            case "MARKER_SHAPE" -> "Two corners make a box; its options turn it into a cylinder, sphere and more.";
            case "MARKER_LINE" -> "A curve you bend; give it a shape to make a tube.";
            default -> "";
        };
    }
}
