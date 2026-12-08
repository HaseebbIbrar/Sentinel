package com.sentinel.backend.ml;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/** Checks the from-scratch models on synthetic data where the right answer is known. */
class ModelsTest {

    private static double[][] blobs(int n, Random r, int[] truth) {
        double[][] centers = {{0, 0}, {5, 5}, {-4, 6}};
        double[][] p = new double[n][];
        for (int i = 0; i < n; i++) {
            int c = i % 3;
            truth[i] = c;
            p[i] = new double[]{centers[c][0] + r.nextGaussian() * 0.6, centers[c][1] + r.nextGaussian() * 0.6};
        }
        return p;
    }

    @Test
    void kMeansRecoversThreeSeparatedClusters() {
        int n = 3000;
        int[] truth = new int[n];
        double[][] p = blobs(n, new Random(1), truth);
        KMeans.Result res = KMeans.fit(p, 3, 100, 42);
        int[][] m = new int[3][3];
        for (int i = 0; i < n; i++) m[res.labels()[i]][truth[i]]++;
        int pure = 0;
        for (int[] row : m) pure += Math.max(row[0], Math.max(row[1], row[2]));
        assertTrue(pure / (double) n > 0.99, "cluster purity");
    }

    @Test
    void silhouettePicksTheTrueK() {
        int n = 3000;
        double[][] p = blobs(n, new Random(2), new int[n]);
        int bestK = -1;
        double best = -2;
        for (int k = 2; k <= 6; k++) {
            double s = Silhouette.sampled(p, KMeans.fit(p, k, 100, 42).labels(), k, 1000, 7);
            if (s > best) {
                best = s;
                bestK = k;
            }
        }
        assertEquals(3, bestK);
    }

    @Test
    void forecasterLearnsTimeOfWeekPatternAndBeatsBaseline() {
        Random r = new Random(3);
        LocalDateTime start = LocalDateTime.of(2025, 1, 6, 0, 0);
        int n = 20000;
        int[] labels = new int[n];
        LocalDateTime[] t = new LocalDateTime[n];
        for (int i = 0; i < n; i++) {
            int c = r.nextInt(2);
            labels[i] = c;
            int hour = c == 0 ? (22 + r.nextInt(5)) % 24 : 9 + r.nextInt(9); // zone 0 at night, zone 1 by day
            t[i] = start.plusDays(r.nextInt(364)).withHour(hour);
        }
        LocalDateTime end = start.plusDays(364);
        RiskForecaster.Evaluation ev = RiskForecaster.evaluate(2, labels, t, end.minusDays(28), end, 2.0);
        assertTrue(ev.improvementPct() > 30, "should clearly beat the flat baseline");

        RiskForecaster f = RiskForecaster.fit(2, labels, t, RiskForecaster.weeksBetween(start, end), 2.0);
        int night = RiskForecaster.slot(LocalDateTime.of(2025, 6, 4, 23, 0));
        int noon = RiskForecaster.slot(LocalDateTime.of(2025, 6, 4, 12, 0));
        assertTrue(f.rate(0, night) > 10 * f.rate(0, noon));
        assertEquals("HIGH", RiskForecaster.level(f.percentile(f.rate(0, night))));
    }

    @Test
    void patrolPlanCoversTheBusiestZonesAndVisitsEachOnce() {
        List<PatrolPlanner.Candidate> cs = new ArrayList<>();
        Random r = new Random(4);
        for (int i = 0; i < 10; i++) {
            cs.add(new PatrolPlanner.Candidate(i, 41.85 + r.nextDouble() * 0.08, -87.69 + r.nextDouble() * 0.08, i));
        }
        PatrolPlanner.Plan plan = PatrolPlanner.plan(41.88, -87.63, cs, 4);
        assertEquals(4, plan.route().size());
        assertTrue(plan.route().stream().allMatch(c -> c.zone() >= 6), "top-4 expected zones are 6..9");
        double nn = PatrolPlanner.loopKm(41.88, -87.63, PatrolPlanner.nearestNeighbour(41.88, -87.63, plan.route()));
        assertTrue(plan.totalKm() <= nn + 1e-9, "2-opt never makes the route longer");
    }

    @Test
    void elbowFindsTheKnee() {
        int[] ks = {2, 3, 4, 5, 6, 7, 8};
        double[] inertia = {1000, 400, 120, 100, 85, 75, 68}; // sharp bend at k=4
        assertEquals(4, ks[Elbow.knee(ks, inertia)]);
    }

    @Test
    void supportChatModelUnderstandsUnseenQuestions() throws Exception {
        java.util.List<String> lines;
        try (var in = getClass().getResourceAsStream("/chat/intents.txt")) {
            lines = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).lines().toList();
        }
        var examples = IntentClassifier.examples(IntentClassifier.parse(lines));
        IntentClassifier.Evaluation ev = IntentClassifier.evaluate(examples, 0.2, 40, 1.0, 1e-5, 7);
        assertTrue(ev.accuracy() > 0.7, "held-out accuracy " + ev.accuracy());

        IntentClassifier m = IntentClassifier.train(examples, 40, 1.0, 1e-5, 7);
        assertEquals("report_status", m.predict("wat happend to my complaint").intent());
        assertEquals("risk_here", m.predict("is it dangerus here rite now").intent());
        assertEquals("forgot_password", m.predict("i forgot my pasword").intent());
        assertEquals("review_queue", m.predict("how many reports need verifying").intent());
    }

    @Test
    void projectionRoundTrips() {
        double[] km = GeoUtil.toKm(41.9, -87.6, 41.88, -87.65);
        double[] back = GeoUtil.toLatLon(km[0], km[1], 41.88, -87.65);
        assertEquals(41.9, back[0], 1e-9);
        assertEquals(-87.6, back[1], 1e-9);
        assertEquals(111.2, GeoUtil.haversineKm(41, -87, 42, -87), 0.1);
    }
}
