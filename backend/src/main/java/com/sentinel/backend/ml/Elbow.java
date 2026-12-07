package com.sentinel.backend.ml;

/**
 * Elbow method for choosing k, made objective with the "Kneedle" rule: normalise the inertia
 * curve (total squared distance of crimes to their zone centre) to the unit square and pick the
 * k whose point lies furthest below the straight line joining the first and last candidates.
 * That is where adding more zones stops buying much tighter zones.
 */
public final class Elbow {
    private Elbow() {}

    /** @return index into ks of the elbow (0 if fewer than three candidates). */
    public static int knee(int[] ks, double[] inertia) {
        int n = ks.length;
        if (n < 3) return 0;
        double x0 = ks[0], x1 = ks[n - 1];
        double yMax = inertia[0], yMin = inertia[n - 1];
        if (x1 == x0 || yMax == yMin) return 0;
        int best = 0;
        double bestGap = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < n; i++) {
            double x = (ks[i] - x0) / (x1 - x0);          // 0..1
            double y = (inertia[i] - yMin) / (yMax - yMin); // 1..0 for a decreasing curve
            double gap = (1 - x) - y;                       // distance below the chord
            if (gap > bestGap) {
                bestGap = gap;
                best = i;
            }
        }
        return best;
    }
}
