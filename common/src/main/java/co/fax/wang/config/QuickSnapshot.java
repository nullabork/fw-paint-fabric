package co.fax.wang.config;

/**
 * One entry of quick select's Recent bar, saved in {@link GradientConfig#quickRecent}: a whole
 * set-up, not a single pick. {@code paint} is the paint type; {@code kind} + {@code value} say
 * what it paints with (PALETTE / PATTERN: an id, BLOCK: a Solid block item id, MATCH: a Solid
 * match mode); {@code mode} is the placement mode; the rest are the Place options as they stood.
 * A marker mode (Shape, Line / Spline, Off) is a set-up of its own: only {@code mode} matters.
 */
public final class QuickSnapshot {
    public String paint = "";
    public String kind = "";
    public String value = "";
    /** The name at the time (a deleted palette still reads as something). */
    public String label = "";
    public String mode = "";
    public boolean fillVoids = true;
    public boolean placeInAir = true;
    public boolean smartFluid = true;
    public boolean onlyInside;
    public int perpSnap = 45;

    public QuickSnapshot() {}
}
