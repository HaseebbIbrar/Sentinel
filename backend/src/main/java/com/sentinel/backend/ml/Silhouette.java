package com.sentinel.backend.ml;

import java.util.Random;

/**
 * Silhouette score, used to choose k. For each point: a = mean distance to the other points
 * in its own cluster, b = mean distance to the points of the nearest other cluster,
 * s = (b - a) / max(a, b). The score is the mean s over a random sample of points
 * (exact silhouette is O(n^2), which is too slow for tens of thousands of crimes).
 * Range -1..1, higher means tighter and better separated clusters.
 */
public final class Silhouette {

    private Silhouette() {}

    public static double sampled(double[][] points, int[] labels, int k, int sampleSize, long seed) {
        int n = points.length;
        int m = Math.min(sampleSize, n);
        int[] idx = sampleIndices(n, m, new Random(seed));

        double total = 0;
        int counted = 0;
        for (int ii = 0; ii < m; ii++) {
            int i = idx[ii];
            double[] sum = new double[k];
            int[] cnt = new int[k];
            for (int jj = 0; jj < m; jj++) {
                if (jj == ii) continue;
                int j = idx[jj];
                sum[labels[j]] += Math.sqrt(KMeans.sq(points[i], points[j]));
                cnt[labels[j]]++;
            }
            int own = labels[i];
            if (cnt[own] == 0) continue; // singleton in the sample: silhouette undefined, skip
            double a = sum[own] / cnt[own];
            double b = Double.MAX_VALUE;
            for (int c = 0; c < k; c++) {
                if (c != own && cnt[c] > 0) b = Math.min(b, sum[c] / cnt[c]);
            }
            if (b == Double.MAX_VALUE) continue;
            double denom = Math.max(a, b);
            total += denom == 0 ? 0 : (b - a) / denom;
            counted++;
        }
        return counted == 0 ? 0 : total / counted;
    }

    private static int[] sampleIndices(int n, int m, Random rnd) {
        int[] all = new int[n];
        for (int i = 0; i < n; i++) all[i] = i;
        for (int i = 0; i < m; i++) { // partial Fisher-Yates shuffle
            int j = i + rnd.nextInt(n - i);
            int t = all[i];
            all[i] = all[j];
            all[j] = t;
        }
        return java.util.Arrays.copyOf(all, m);
    }
}
