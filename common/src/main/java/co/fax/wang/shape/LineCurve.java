package co.fax.wang.shape;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The line marker's curve: a cubic Bézier spline through off-grid main nodes. Each node keeps two
 * curve handles stored RELATIVE to it, so moving a node carries its handles along. Segment i runs
 * node i → node i+1 with control points (p_i, p_i + out_i, p_{i+1} + in_{i+1}, p_{i+1}); zero
 * handles give straight segments.
 *
 * <p>Every node also carries the tube's radius and twist there; between nodes they ease with a
 * smoothstep over the segment parameter ({@link #radiusAt}, {@link #twistAt}), so a line can
 * bulge and pinch, not just taper.
 *
 * <p>Pure geometry (no world access): sampling by arc length, rotation-minimising frames for the
 * tube sweep, closest point to a view ray, and shape-preserving node insertion.
 */
public final class LineCurve {

    /** A new node's tube radius (and what resetting a size cube goes back to). */
    public static final double DEFAULT_RADIUS = 2;

    /**
     * A main node: position plus its in/out curve handles (relative offsets), and the tube's
     * radius and twist (radians) at this node.
     */
    public static final class Node {
        public Vec3 p;
        public Vec3 in = Vec3.ZERO;
        public Vec3 out = Vec3.ZERO;
        public double r = DEFAULT_RADIUS;
        public double tw;

        public Node(Vec3 p) {
            this.p = p;
        }

        public Node(Vec3 p, Vec3 in, Vec3 out) {
            this.p = p;
            this.in = in;
            this.out = out;
        }

        Node copy() {
            Node n = new Node(p, in, out);
            n.r = r;
            n.tw = tw;
            return n;
        }
    }

    /**
     * One sample along the curve: segment + local t, arc length s from the start, position, and
     * the rotation-minimising frame (unit tangent t, normal n, binormal b).
     */
    public record Sample(int seg, double t, double s, Vec3 pos, Vec3 tan, Vec3 n, Vec3 b) {}

    /**
     * How the line bends between its nodes. HANDLES is the cubic Bézier spline described above;
     * the others work the bend out differently and ignore (or reuse part of) the stored handles:
     * <ul>
     *   <li>STRAIGHT — no bending at all;</li>
     *   <li>SMOOTH — bends itself through every node (a Catmull-Rom spline), {@link #tightness}
     *       saying how sharply it turns at each one;</li>
     *   <li>ONE_HANDLE — one handle between each pair of nodes (quadratic pieces): a node's
     *       {@code out} handle is that piece's control point, its {@code in} handle is unused;</li>
     *   <li>PULLED — the middle nodes pull the line towards them without it touching them: one
     *       Bézier through all the nodes (quadratic for 3, cubic for 4, quartic for 5, quintic for
     *       6), and past 6 nodes a B-spline, which behaves the same way but stays controllable.</li>
     * </ul>
     */
    public enum Mode {
        HANDLES("Handles", "two handles per node"),
        STRAIGHT("Straight", "no bending"),
        SMOOTH("Smooth", "bends itself through every node"),
        ONE_HANDLE("One handle", "one handle between each pair of nodes"),
        PULLED("Pulled", "the middle nodes pull the line towards them");

        private final String label, description;

        Mode(String label, String description) {
            this.label = label;
            this.description = description;
        }

        public String label() { return label; }
        public String description() { return description; }

        /** The mode saved as {@code name}; anything unknown (or nothing) is HANDLES. */
        public static Mode byName(String name) {
            if (name != null) {
                for (Mode m : values()) if (m.name().equals(name)) return m;
            }
            return HANDLES;
        }
    }

    public Mode mode = Mode.HANDLES;
    /** SMOOTH: 0 = loose, wide sweeps … 1 = tight, nearly straight between nodes. 0.5 is the usual curve. */
    public double tightness = 0.5;
    /** The most nodes PULLED treats as one Bézier (quintic); more than this and it is a B-spline. */
    static final int MAX_BEZIER_NODES = 6;

    public final List<Node> nodes = new ArrayList<>();

    public LineCurve(Vec3 start, Vec3 end) {
        nodes.add(new Node(start));
        nodes.add(new Node(end));
    }

    public LineCurve() {}

    public LineCurve copy() {
        LineCurve c = new LineCurve();
        for (Node n : nodes) c.nodes.add(n.copy());
        c.mode = mode;
        c.tightness = tightness;
        return c;
    }

    public int segments() {
        return Math.max(0, nodes.size() - 1);
    }

    /** Point on segment {@code seg} at local parameter {@code t} in [0, 1]. */
    public Vec3 point(int seg, double t) {
        if (mode == Mode.PULLED) return pulled((seg + t) / Math.max(1, segments()));
        Vec3[] c = cubic(seg);
        double u = 1 - t;
        double w0 = u * u * u, w1 = 3 * u * u * t, w2 = 3 * u * t * t, w3 = t * t * t;
        return new Vec3(
                w0 * c[0].x + w1 * c[1].x + w2 * c[2].x + w3 * c[3].x,
                w0 * c[0].y + w1 * c[1].y + w2 * c[2].y + w3 * c[3].y,
                w0 * c[0].z + w1 * c[1].z + w2 * c[2].z + w3 * c[3].z);
    }

    /**
     * The four cubic control points of segment {@code seg}. Every mode with pieces between nodes
     * reduces to these exactly (straight, quadratic and Catmull-Rom pieces are all cubics), so
     * the rest of the line code never needs to know which mode drew them. Not for PULLED.
     */
    Vec3[] cubic(int seg) {
        Node a = nodes.get(seg), b = nodes.get(seg + 1);
        switch (mode) {
            case STRAIGHT:
                return new Vec3[] {a.p, a.p, b.p, b.p};
            case SMOOTH: {
                Vec3 ma = tangent(seg), mb = tangent(seg + 1);
                return new Vec3[] {a.p, a.p.add(ma.scale(1 / 3.0)), b.p.subtract(mb.scale(1 / 3.0)), b.p};
            }
            case ONE_HANDLE: {
                Vec3 q = a.p.add(a.out);
                return new Vec3[] {a.p, lerp(a.p, q, 2 / 3.0), lerp(b.p, q, 2 / 3.0), b.p};
            }
            default:
                return new Vec3[] {a.p, a.p.add(a.out), b.p.add(b.in), b.p};
        }
    }

    /** SMOOTH: the velocity through node {@code i}, from its neighbours (one-sided at the ends). */
    private Vec3 tangent(int i) {
        int last = nodes.size() - 1;
        Vec3 prev = nodes.get(Math.max(0, i - 1)).p, next = nodes.get(Math.min(last, i + 1)).p;
        double k = i == 0 || i == last ? 1.0 : 0.5;
        return next.subtract(prev).scale(k * 2 * (1 - Math.max(0, Math.min(1, tightness))));
    }

    /** PULLED: the point at {@code u} in [0, 1] along the whole line. */
    private Vec3 pulled(double u) {
        int n = nodes.size();
        u = clamp01(u);
        if (n <= MAX_BEZIER_NODES) {
            // One Bézier of degree n-1 (de Casteljau).
            Vec3[] p = new Vec3[n];
            for (int i = 0; i < n; i++) p[i] = nodes.get(i).p;
            for (int level = n - 1; level > 0; level--) {
                for (int i = 0; i < level; i++) p[i] = lerp(p[i], p[i + 1], u);
            }
            return p[0];
        }
        // A uniform cubic B-spline, its ends repeated so it starts and stops on the end nodes.
        int spans = n + 1;
        double x = u * spans;
        int k = Math.min(spans - 1, (int) Math.floor(x));
        double t = x - k;
        double it = 1 - t;
        double b0 = it * it * it / 6, b1 = (3 * t * t * t - 6 * t * t + 4) / 6,
                b2 = (-3 * t * t * t + 3 * t * t + 3 * t + 1) / 6, b3 = t * t * t / 6;
        Vec3 c0 = padded(k), c1 = padded(k + 1), c2 = padded(k + 2), c3 = padded(k + 3);
        return new Vec3(b0 * c0.x + b1 * c1.x + b2 * c2.x + b3 * c3.x,
                b0 * c0.y + b1 * c1.y + b2 * c2.y + b3 * c3.y,
                b0 * c0.z + b1 * c1.z + b2 * c2.z + b3 * c3.z);
    }

    /** The node list with two extra copies of each end (index 0 … n+3). */
    private Vec3 padded(int i) {
        return nodes.get(Math.max(0, Math.min(nodes.size() - 1, i - 2))).p;
    }

    /**
     * Switch how the line bends. Going to ONE_HANDLE each piece keeps the handle that best
     * matches the bend it had; the other modes leave the stored handles alone, so switching back
     * to HANDLES returns the curve as it was.
     */
    public void setMode(Mode m) {
        if (m == mode) return;
        if (m == Mode.ONE_HANDLE && mode != Mode.PULLED) {
            for (int i = 0; i < segments(); i++) {
                Vec3[] c = cubic(i);
                // The quadratic control closest to this cubic piece.
                Vec3 q = c[1].scale(3).subtract(c[0]).add(c[2].scale(3)).subtract(c[3]).scale(0.25);
                nodes.get(i).out = q.subtract(nodes.get(i).p);
            }
        } else if (m == Mode.ONE_HANDLE) {
            for (int i = 0; i < segments(); i++) {
                nodes.get(i).out = nodes.get(i + 1).p.subtract(nodes.get(i).p).scale(0.5);
            }
        }
        mode = m;
    }

    /** True when {@link #toHandles} can keep the shape exactly (every mode but PULLED and HANDLES). */
    public boolean canTurnIntoHandles() {
        return mode == Mode.STRAIGHT || mode == Mode.SMOOTH || mode == Mode.ONE_HANDLE;
    }

    /** Keep the line's shape and make it a HANDLES curve: each node gets the handles that draw it. */
    public void toHandles() {
        if (!canTurnIntoHandles()) return;
        Vec3[][] pieces = new Vec3[segments()][];
        for (int i = 0; i < pieces.length; i++) pieces[i] = cubic(i);
        for (Node n : nodes) {
            n.in = Vec3.ZERO;
            n.out = Vec3.ZERO;
        }
        for (int i = 0; i < pieces.length; i++) {
            nodes.get(i).out = pieces[i][1].subtract(pieces[i][0]);
            nodes.get(i + 1).in = pieces[i][2].subtract(pieces[i][3]);
        }
        mode = Mode.HANDLES;
    }

    /** Smoothstep: 0 → 0, 1 → 1, flat at both ends so values ease out of and into each node. */
    static double ease(double t) {
        t = clamp01(t);
        return t * t * (3 - 2 * t);
    }

    /** Tube radius at local parameter {@code t} of segment {@code seg}, eased between its nodes. */
    public double radiusAt(int seg, double t) {
        if (nodes.isEmpty()) return DEFAULT_RADIUS;
        if (seg < 0 || seg >= segments()) return nodes.get(seg < 0 ? 0 : nodes.size() - 1).r;
        double a = nodes.get(seg).r, b = nodes.get(seg + 1).r;
        return a + (b - a) * ease(t);
    }

    /** Profile twist (radians) at local parameter {@code t} of segment {@code seg}, eased. */
    public double twistAt(int seg, double t) {
        if (nodes.isEmpty()) return 0;
        if (seg < 0 || seg >= segments()) return nodes.get(seg < 0 ? 0 : nodes.size() - 1).tw;
        double a = nodes.get(seg).tw, b = nodes.get(seg + 1).tw;
        return a + (b - a) * ease(t);
    }

    /** Rough segment length from its control polygon (upper bound of the arc length). */
    private double hullLength(int seg) {
        if (mode == Mode.PULLED) {
            // The whole control polygon bounds the whole curve; share it out evenly.
            double total = 0;
            for (int i = 0; i + 1 < nodes.size(); i++) total += nodes.get(i).p.distanceTo(nodes.get(i + 1).p);
            return total / Math.max(1, segments());
        }
        Vec3[] c = cubic(seg);
        return c[0].distanceTo(c[1]) + c[1].distanceTo(c[2]) + c[2].distanceTo(c[3]);
    }

    /**
     * Samples every {@code maxStep} blocks or closer, start to end, with arc lengths and
     * rotation-minimising frames (double reflection, Wang et al. 2008). Consecutive duplicate
     * points (zero-length stretches) are dropped so every tangent is well defined.
     */
    public List<Sample> sample(double maxStep) {
        List<Vec3> pts = new ArrayList<>();
        List<int[]> segOf = new ArrayList<>();
        List<Double> tOf = new ArrayList<>();
        for (int i = 0; i < segments(); i++) {
            // Uniform t isn't uniform in space (zero handles ease in/out up to 1.5x), so oversample.
            int n = Math.max(1, (int) Math.ceil(hullLength(i) * 1.5 / maxStep));
            for (int k = (i == 0 ? 0 : 1); k <= n; k++) {
                double t = (double) k / n;
                Vec3 p = point(i, t);
                if (!pts.isEmpty() && pts.get(pts.size() - 1).distanceToSqr(p) < 1e-10) continue;
                pts.add(p);
                segOf.add(new int[]{i});
                tOf.add(t);
            }
        }
        List<Sample> out = new ArrayList<>(pts.size());
        if (pts.size() < 2) {
            if (pts.size() == 1) {
                out.add(new Sample(0, 0, 0, pts.get(0), new Vec3(1, 0, 0), new Vec3(0, 1, 0), new Vec3(0, 0, 1)));
            }
            return out;
        }
        // Tangents by central differences on the samples (robust where handles are zero).
        Vec3[] tan = new Vec3[pts.size()];
        for (int i = 0; i < pts.size(); i++) {
            Vec3 prev = pts.get(Math.max(0, i - 1)), next = pts.get(Math.min(pts.size() - 1, i + 1));
            tan[i] = next.subtract(prev).normalize();
        }
        // Initial normal: world-up projected off the tangent (falls back to +X for vertical lines).
        Vec3 t0 = tan[0];
        Vec3 ref = Math.abs(t0.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 n = ref.subtract(t0.scale(ref.dot(t0))).normalize();
        double s = 0;
        for (int i = 0; i < pts.size(); i++) {
            if (i > 0) {
                Vec3 x0 = pts.get(i - 1), x1 = pts.get(i);
                s += x0.distanceTo(x1);
                // Double reflection carries the normal from frame i-1 to frame i without twist.
                Vec3 v1 = x1.subtract(x0);
                double c1 = v1.dot(v1);
                Vec3 nL = n.subtract(v1.scale(2 / c1 * v1.dot(n)));
                Vec3 tL = tan[i - 1].subtract(v1.scale(2 / c1 * v1.dot(tan[i - 1])));
                Vec3 v2 = tan[i].subtract(tL);
                double c2 = v2.dot(v2);
                n = c2 < 1e-12 ? nL : nL.subtract(v2.scale(2 / c2 * v2.dot(nL)));
                n = n.subtract(tan[i].scale(n.dot(tan[i]))).normalize(); // keep it orthonormal
            }
            Vec3 b = tan[i].cross(n);
            out.add(new Sample(segOf.get(i)[0], tOf.get(i), s, pts.get(i), tan[i], n, b));
        }
        return out;
    }

    /** Closest approach between the view ray and the sampled polyline. */
    public record RayHit(int sampleIndex, double frac, double distance, double rayT) {}

    /**
     * The point of the sampled curve closest to the ray {@code origin + dir * r} (r ≥ 0), as the
     * polyline piece index + fraction along it, the gap between ray and curve, and the ray
     * distance. Null for an empty curve.
     */
    public static RayHit closestToRay(List<Sample> samples, Vec3 origin, Vec3 dir) {
        RayHit best = null;
        for (int i = 0; i + 1 < samples.size(); i++) {
            Vec3 a = samples.get(i).pos(), b = samples.get(i + 1).pos();
            double[] st = segmentRayClosest(a, b, origin, dir);
            Vec3 onSeg = a.add(b.subtract(a).scale(st[0]));
            Vec3 onRay = origin.add(dir.scale(st[1]));
            double d = onSeg.distanceTo(onRay);
            if (best == null || d < best.distance() - 1e-9) best = new RayHit(i, st[0], d, st[1]);
        }
        return best;
    }

    /** Parameters (u on segment ab in [0,1], r on the ray ≥ 0) of the closest pair of points. */
    static double[] segmentRayClosest(Vec3 a, Vec3 b, Vec3 o, Vec3 d) {
        Vec3 u = b.subtract(a), w = a.subtract(o);
        double uu = u.dot(u), ud = u.dot(d), dd = d.dot(d), uw = u.dot(w), dw = d.dot(w);
        double den = uu * dd - ud * ud;
        double s = den < 1e-12 ? 0 : (ud * dw - dd * uw) / den;
        s = clamp01(s);
        double r = (ud * s + dw) / dd;
        if (r < 0) {
            r = 0;
            s = uu < 1e-12 ? 0 : clamp01(-uw / uu);
        }
        return new double[]{s, r};
    }

    private static double clamp01(double v) {
        return v < 0 ? 0 : (v > 1 ? 1 : v);
    }

    /**
     * Insert a node at local parameter {@code t} of segment {@code seg} by de Casteljau
     * subdivision — the curve's shape is unchanged; the new node gets the split's handles and its
     * neighbours' facing handles shrink to match. It takes the radius and twist already there,
     * so the tube keeps its size at that spot. Returns the new node's index.
     */
    public int insertNode(int seg, double t) {
        Node a = nodes.get(seg), b = nodes.get(seg + 1);
        double r = radiusAt(seg, t), tw = twistAt(seg, t);
        if (mode == Mode.ONE_HANDLE) {
            // Split the quadratic piece: both halves keep the curve exactly.
            Vec3 q = a.p.add(a.out);
            Vec3 q0 = lerp(a.p, q, t), q1 = lerp(q, b.p, t);
            Vec3 at = lerp(q0, q1, t);
            a.out = q0.subtract(a.p);
            Node n = new Node(at, Vec3.ZERO, q1.subtract(at));
            n.r = r;
            n.tw = tw;
            nodes.add(seg + 1, n);
            return seg + 1;
        }
        if (mode != Mode.HANDLES) {
            // No handles to split: the new node goes where the line is (a self-bending line re-flows through it).
            Node n = new Node(point(seg, t));
            n.r = r;
            n.tw = tw;
            nodes.add(seg + 1, n);
            return seg + 1;
        }
        Vec3 p0 = a.p, p1 = a.p.add(a.out), p2 = b.p.add(b.in), p3 = b.p;
        Vec3 p01 = lerp(p0, p1, t), p12 = lerp(p1, p2, t), p23 = lerp(p2, p3, t);
        Vec3 p012 = lerp(p01, p12, t), p123 = lerp(p12, p23, t);
        Vec3 mid = lerp(p012, p123, t);
        a.out = p01.subtract(p0);
        b.in = p23.subtract(p3);
        Node n = new Node(mid, p012.subtract(mid), p123.subtract(mid));
        n.r = r;
        n.tw = tw;
        nodes.add(seg + 1, n);
        return seg + 1;
    }

    static Vec3 lerp(Vec3 a, Vec3 b, double t) {
        return new Vec3(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.z + (b.z - a.z) * t);
    }

    /** {@code v} turned by {@code angle} radians about the unit axis {@code k} (right-handed). */
    static Vec3 turn(Vec3 v, Vec3 k, double angle) {
        double c = Math.cos(angle), s = Math.sin(angle);
        return v.scale(c).add(k.cross(v).scale(s)).add(k.scale(k.dot(v) * (1 - c)));
    }

    /**
     * Make this curve {@code from} turned rigidly by {@code angle} about the unit {@code axis}
     * through {@code centre}: node positions and both handles. Always worked out from the
     * untouched {@code from}, so a long drag never accumulates rounding. Sizes and twists are
     * copied as they are (see {@link LineShape#turnFrom} for the twist that keeps the profile).
     */
    public void setTurned(LineCurve from, Vec3 centre, Vec3 axis, double angle) {
        for (int i = 0; i < nodes.size() && i < from.nodes.size(); i++) {
            Node a = from.nodes.get(i), n = nodes.get(i);
            n.p = centre.add(turn(a.p.subtract(centre), axis, angle));
            n.in = turn(a.in, axis, angle);
            n.out = turn(a.out, axis, angle);
            n.r = a.r;
            n.tw = a.tw;
        }
    }

    /** The middle of the nodes (their average) — a line turns about this, so it stays put. */
    public Vec3 centre() {
        double x = 0, y = 0, z = 0;
        for (Node n : nodes) {
            x += n.p.x;
            y += n.p.y;
            z += n.p.z;
        }
        int k = Math.max(1, nodes.size());
        return new Vec3(x / k, y / k, z / k);
    }

    /** Moves every node by {@code delta} (handles are relative, so they follow). */
    public void translate(Vec3 delta) {
        for (Node n : nodes) n.p = n.p.add(delta);
    }
}
