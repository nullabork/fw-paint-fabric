package co.fax.wang;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FluidPlanTest {

    /** The grid cells and the gaps of the rectangle x0..x1, z0..z1 at height y. */
    private static List<List<BlockPos>> split(int x0, int x1, int z0, int z1, int y) {
        List<BlockPos> grid = new ArrayList<>(), gaps = new ArrayList<>();
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                BlockPos p = new BlockPos(x, y, z);
                (PaintPlacer.fluidGrid(p) ? grid : gaps).add(p);
            }
        }
        return List.of(grid, gaps);
    }

    @Test
    void aFlooredAreaNeedsFewBucketsWhereverItsEdgesFall() {
        // Every placement of a 5 x 5 and a 6 x 7 area against the grid, on a solid floor.
        for (int[] size : new int[][]{{5, 5}, {6, 7}, {1, 6}, {2, 2}}) {
            for (int ox = 0; ox < 2; ox++) {
                for (int oz = 0; oz < 2; oz++) {
                    var s = split(ox, ox + size[0] - 1, oz, oz + size[1] - 1, 0);
                    List<BlockPos> pour = FluidPlan.gapsToPour(s.get(1), new HashSet<>(s.get(0)), p -> false, p -> p.getY() < 0);
                    int cells = size[0] * size[1], buckets = s.get(0).size() + pour.size();
                    // Everything ends a source: replay the rule from the poured cells.
                    Set<BlockPos> src = new HashSet<>(s.get(0));
                    src.addAll(pour);
                    assertTrue(FluidPlan.gapsToPour(s.get(1), src, p -> false, p -> p.getY() < 0).isEmpty());
                    assertTrue(buckets <= cells / 2 + 2, size[0] + "x" + size[1] + " at " + ox + "," + oz
                            + " took " + buckets + " buckets for " + cells + " cells");
                }
            }
        }
        // A 5 x 5 whose corner is on the grid: the 9 grid cells do it all.
        var s = split(0, 4, 0, 4, 0);
        assertEquals(9, s.get(0).size());
        assertTrue(FluidPlan.gapsToPour(s.get(1), new HashSet<>(s.get(0)), p -> false, p -> p.getY() < 0).isEmpty());
    }

    @Test
    void withNothingUnderItEveryCellIsPoured() {
        var s = split(0, 2, 0, 2, 5);
        assertEquals(s.get(1).size(), FluidPlan.gapsToPour(s.get(1), new HashSet<>(s.get(0)), p -> false, p -> false).size());
        // ... but over existing water sources it fills itself again.
        assertTrue(FluidPlan.gapsToPour(s.get(1), new HashSet<>(s.get(0)), p -> p.getY() == 4, p -> false).isEmpty());
    }
}
