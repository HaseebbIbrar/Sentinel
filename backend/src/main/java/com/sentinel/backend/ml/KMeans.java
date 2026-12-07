package com.sentinel.backend.ml;

import java.util.Random;

/**
 * K-means clustering, implemented from scratch (no ML library, no external service).
 *
 * <ul>
 *   <li>Initialisation: k-means++ (each new centre is picked with probability proportional
 *       to its squared distance from the nearest centre already chosen).</li>
 *   <li>Training: Lloyd's algorithm. Assign every point to its nearest centre, move every
 *       centre to the mean of its points, repeat until no assignment changes or maxIter.</li>
 *   <li>Empty clusters are re-seeded with the point currently farthest from its centre.</li>
 * </ul>
 * Points are 2-D (x, y) in kilometres, see {@link GeoUtil#toKm}.
 */
public final class KMeans {

    private KMeans() {}

    public record Result(double[][] centroids, int[] labels, double inertia, int iterations) {
        public int k() { return centroids.length; }
    }

    public static Result fit(double[][] points, int k, int maxIter, long seed) {
        int n = points.length;
        if (n == 0) throw new IllegalArgumentException("No points to cluster");
        if (k < 1 || k > n) throw new IllegalArgumentException("k must be between 1 and the number of points");
        int dim = points[0].length;
        Random rnd = new Random(seed);

        double[][] centroids = initPlusPlus(points, k, rnd);
        int[] labels = new int[n];
        java.util.Arrays.fill(labels, -1);
        int iter = 0;

        for (; iter < maxIter; iter++) {
            // 1) assignment step
            boolean changed = false;
            for (int i = 0; i < n; i++) {
                int best = nearest(points[i], centroids);
                if (best != labels[i]) {
                    labels[i] = best;
                    changed = true;
                }
            }
            if (!changed && iter > 0) break;

            // 2) update step
            double[][] sums = new double[k][dim];
            int[] counts = new int[k];
            for (int i = 0; i < n; i++) {
                counts[labels[i]]++;
                for (int d = 0; d < dim; d++) sums[labels[i]][d] += points[i][d];
            }
            for (int c = 0; c < k; c++) {
                if (counts[c] == 0) {
                    // empty cluster: move it to the point that is currently worst served
                    int far = farthestPoint(points, labels, centroids);
                    centroids[c] = points[far].clone();
                    labels[far] = c;
                } else {
                    for (int d = 0; d < dim; d++) centroids[c][d] = sums[c][d] / counts[c];
                }
            }
        }

        double inertia = 0;
        for (int i = 0; i < n; i++) {
            labels[i] = nearest(points[i], centroids);
            inertia += sq(points[i], centroids[labels[i]]);
        }
        return new Result(centroids, labels, inertia, iter);
    }

    /** Index of the centroid nearest to point p. */
    public static int nearest(double[] p, double[][] centroids) {
        int best = 0;
        double bestD = Double.MAX_VALUE;
        for (int c = 0; c < centroids.length; c++) {
            double d = sq(p, centroids[c]);
            if (d < bestD) {
                bestD = d;
                best = c;
            }
        }
        return best;
    }

    static double sq(double[] a, double[] b) {
        double s = 0;
        for (int d = 0; d < a.length; d++) {
            double diff = a[d] - b[d];
            s += diff * diff;
        }
        return s;
    }

    private static double[][] initPlusPlus(double[][] points, int k, Random rnd) {
        int n = points.length;
        double[][] centroids = new double[k][];
        centroids[0] = points[rnd.nextInt(n)].clone();
        double[] dist = new double[n];
        for (int i = 0; i < n; i++) dist[i] = sq(points[i], centroids[0]);

        for (int c = 1; c < k; c++) {
            double total = 0;
            for (double d : dist) total += d;
            int chosen;
            if (total == 0) {
                chosen = rnd.nextInt(n); // all remaining points coincide with existing centres
            } else {
                double r = rnd.nextDouble() * total;
                chosen = n - 1;
                for (int i = 0; i < n; i++) {
                    r -= dist[i];
                    if (r <= 0) {
                        chosen = i;
                        break;
                    }
                }
            }
            centroids[c] = points[chosen].clone();
            for (int i = 0; i < n; i++) dist[i] = Math.min(dist[i], sq(points[i], centroids[c]));
        }
        return centroids;
    }

    private static int farthestPoint(double[][] points, int[] labels, double[][] centroids) {
        int far = 0;
        double farD = -1;
        for (int i = 0; i < points.length; i++) {
            double d = sq(points[i], centroids[labels[i]]);
            if (d > farD) {
                farD = d;
                far = i;
            }
        }
        return far;
    }
}
