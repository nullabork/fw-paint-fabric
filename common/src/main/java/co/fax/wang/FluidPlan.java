package co.fax.wang;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Smart fluid placement's sums: which cells of an area need a bucket, given that water turns
 * into a source by itself where it has two sources beside it and a solid block or a source under
 * it. No Minecraft state in here, so it can be tested.
 */
final class FluidPlan {

    private FluidPlan() {}

    /**
     * Of {@code gaps} (cells wanted as sources but not poured), the ones to pour so that all of
     * them end up sources: as few as a simple greedy pass finds. {@code will} holds the cells
     * that are sources as good as now, and gains every gap that is going to be one;
     * {@code source} and {@code solid} read the world.
     */
    static List<BlockPos> gapsToPour(List<BlockPos> gaps, Set<BlockPos> will,
                                     Predicate<BlockPos> source, Predicate<BlockPos> solid) {
        Predicate<BlockPos> src = p -> will.contains(p) || source.test(p);
        List<BlockPos> out = new ArrayList<>();
        settle(gaps, will, src, solid);
        // First the gaps with no source beside them at all (so a run of them gets every other
        // one, and the ones between turn by themselves), then whatever is still left.
        for (int pass = 0; pass < 2; pass++) {
            for (BlockPos g : gaps) {
                if (src.test(g) || (pass == 0 && beside(g, src) > 0)) continue;
                out.add(g.immutable());
                will.add(g.immutable());
                settle(gaps, will, src, solid);
            }
        }
        return out;
    }

    /** Let every gap that now has what it needs turn into a source, until nothing more turns. */
    private static void settle(List<BlockPos> gaps, Set<BlockPos> will, Predicate<BlockPos> src, Predicate<BlockPos> solid) {
        boolean turned = true;
        while (turned) {
            turned = false;
            for (BlockPos g : gaps) {
                if (src.test(g)) continue;
                BlockPos below = g.below();
                if (beside(g, src) >= 2 && (src.test(below) || solid.test(below))) {
                    will.add(g.immutable());
                    turned = true;
                }
            }
        }
    }

    private static int beside(BlockPos g, Predicate<BlockPos> src) {
        int n = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (src.test(g.relative(d))) n++;
        }
        return n;
    }
}
