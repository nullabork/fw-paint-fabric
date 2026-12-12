package co.fax.wang.shape;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LineCurveModeTest {

    private static LineCurve zigzag(int n) {
        LineCurve c = new LineCurve();
        for (int i = 0; i < n; i++) c.nodes.add(new LineCurve.Node(new Vec3(i * 4, i % 2 == 0 ? 0 : 3, i)));
        return c;
    }

    private static void assertNear(Vec3 a, Vec3 b, double eps, String what) {
        assertTrue(a.distanceTo(b) <= eps, what + ": " + a + " vs " + b);
    }

    @Test
    void everyModeStartsAndEndsOnTheEndNodes() {
        for (int n : new int[] {2, 3, 4, 6, 7, 10}) {
            for (LineCurve.Mode m : LineCurve.Mode.values()) {
                LineCurve c = zigzag(n);
                c.setMode(m);
                assertNear(c.point(0, 0), c.nodes.get(0).p, 1e-9, m + " start, " + n + " nodes");
                assertNear(c.point(c.segments() - 1, 1), c.nodes.get(n - 1).p, 1e-9, m + " end, " + n + " nodes");
            }
        }
    }

    @Test
    void theModesWithPiecesPassThroughEveryNode() {
        for (LineCurve.Mode m : new LineCurve.Mode[] {LineCurve.Mode.HANDLES, LineCurve.Mode.STRAIGHT,
                LineCurve.Mode.SMOOTH, LineCurve.Mode.ONE_HANDLE}) {
            LineCurve c = zigzag(5);
            c.setMode(m);
            for (int i = 0; i < c.segments(); i++) {
                assertNear(c.point(i, 0), c.nodes.get(i).p, 1e-9, m + " node " + i);
                assertNear(c.point(i, 1), c.nodes.get(i + 1).p, 1e-9, m + " node " + (i + 1));
            }
        }
    }

    @Test
    void pulledIsOneBezierThatMissesTheMiddleNodes() {
        LineCurve c = zigzag(3);
        c.setMode(LineCurve.Mode.PULLED);
        // Three nodes: a quadratic. Its middle is the average of the hull's two midpoints.
        Vec3 a = c.nodes.get(0).p, b = c.nodes.get(1).p, d = c.nodes.get(2).p;
        Vec3 expected = a.scale(0.25).add(b.scale(0.5)).add(d.scale(0.25));
        assertNear(c.point(0, 1), expected, 1e-9, "quadratic midpoint");
        assertFalse(c.point(0, 1).distanceTo(b) < 0.5, "the middle node only pulls, it is not touched");
        // More than six nodes: still smooth and inside the hull's bounds.
        LineCurve big = zigzag(9);
        big.setMode(LineCurve.Mode.PULLED);
        for (int i = 0; i < big.segments(); i++) {
            for (double t = 0; t <= 1; t += 0.25) {
                Vec3 p = big.point(i, t);
                assertTrue(p.y >= -1e-9 && p.y <= 3 + 1e-9, "inside the hull: " + p);
            }
        }
    }

    @Test
    void straightReallyIsStraight() {
        LineCurve c = zigzag(4);
        c.setMode(LineCurve.Mode.STRAIGHT);
        Vec3 a = c.nodes.get(1).p, b = c.nodes.get(2).p;
        Vec3 dir = b.subtract(a).normalize();
        for (double t = 0; t <= 1; t += 0.1) {
            Vec3 off = c.point(1, t).subtract(a);
            assertTrue(off.subtract(dir.scale(off.dot(dir))).length() < 1e-9, "on the chord at t=" + t);
        }
    }

    @Test
    void turningIntoHandlesKeepsTheShape() {
        for (LineCurve.Mode m : new LineCurve.Mode[] {LineCurve.Mode.STRAIGHT, LineCurve.Mode.SMOOTH,
                LineCurve.Mode.ONE_HANDLE}) {
            LineCurve c = zigzag(5);
            c.setMode(m);
            if (m == LineCurve.Mode.ONE_HANDLE) c.nodes.get(1).out = new Vec3(1, 4, -2);
            LineCurve before = c.copy();
            assertTrue(c.canTurnIntoHandles());
            c.toHandles();
            assertEquals(LineCurve.Mode.HANDLES, c.mode);
            for (int i = 0; i < c.segments(); i++) {
                for (double t = 0; t <= 1; t += 0.125) {
                    assertNear(c.point(i, t), before.point(i, t), 1e-9, m + " piece " + i + " at " + t);
                }
            }
        }
        LineCurve pulled = zigzag(4);
        pulled.setMode(LineCurve.Mode.PULLED);
        assertFalse(pulled.canTurnIntoHandles());
    }

    @Test
    void aNodeAddedToOneHandleKeepsTheCurve() {
        LineCurve c = zigzag(3);
        c.setMode(LineCurve.Mode.ONE_HANDLE);
        c.nodes.get(0).out = new Vec3(2, 5, 1);
        LineCurve before = c.copy();
        int at = c.insertNode(0, 0.4);
        assertEquals(1, at);
        assertEquals(4, c.nodes.size());
        assertNear(c.nodes.get(1).p, before.point(0, 0.4), 1e-9, "the new node is on the old curve");
        assertNear(c.point(0, 0.5), before.point(0, 0.2), 1e-9, "first half");
        assertNear(c.point(1, 0.5), before.point(0, 0.7), 1e-9, "second half");
    }

    @Test
    void handlesSurviveAVisitToAnotherMode() {
        LineCurve c = zigzag(4);
        c.nodes.get(1).in = new Vec3(-1, 0, 0);
        c.nodes.get(1).out = new Vec3(1, 2, 0);
        LineCurve before = c.copy();
        c.setMode(LineCurve.Mode.SMOOTH);
        c.setMode(LineCurve.Mode.HANDLES);
        for (int i = 0; i < c.segments(); i++) assertNear(c.point(i, 0.5), before.point(i, 0.5), 1e-9, "piece " + i);
    }
}
