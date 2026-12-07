package com.sentinel.backend.ml;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Builds a patrol route for one shift from the forecast.
 *
 * 1. Score every zone by the crimes the forecaster expects there during the shift.
 * 2. Keep the top N zones.
 * 3. Order them into a round trip from the station: nearest-neighbour tour, then improve it
 *    with 2-opt (reverse any segment whose reversal makes the loop shorter, until none does).
 * The output says what share of the shift's forecast crime the chosen stops cover.
 */
public final class PatrolPlanner {

    private PatrolPlanner() {}

    public record Candidate(int zone, double lat, double lon, double expected) {}

    public record Plan(List<Candidate> route, double totalKm, double coveredExpected, double allExpected) {
        public double coveragePct() { return allExpected == 0 ? 0 : 100.0 * coveredExpected / allExpected; }
    }

    public static Plan plan(double startLat, double startLon, List<Candidate> candidates, int stops) {
        double all = 0;
        for (Candidate c : candidates) all += c.expected();

        List<Candidate> top = new ArrayList<>(candidates);
        top.sort(Comparator.comparingDouble(Candidate::expected).reversed());
        if (top.size() > stops) top = new ArrayList<>(top.subList(0, stops));
        double covered = 0;
        for (Candidate c : top) covered += c.expected();

        List<Candidate> route = nearestNeighbour(startLat, startLon, top);
        route = twoOpt(startLat, startLon, route);
        return new Plan(route, loopKm(startLat, startLon, route), covered, all);
    }

    static List<Candidate> nearestNeighbour(double lat, double lon, List<Candidate> pts) {
        List<Candidate> left = new ArrayList<>(pts);
        List<Candidate> route = new ArrayList<>();
        double curLat = lat, curLon = lon;
        while (!left.isEmpty()) {
            Candidate best = null;
            double bestD = Double.MAX_VALUE;
            for (Candidate c : left) {
                double d = GeoUtil.haversineKm(curLat, curLon, c.lat(), c.lon());
                if (d < bestD) {
                    bestD = d;
                    best = c;
                }
            }
            route.add(best);
            left.remove(best);
            curLat = best.lat();
            curLon = best.lon();
        }
        return route;
    }

    static List<Candidate> twoOpt(double lat, double lon, List<Candidate> route) {
        List<Candidate> best = new ArrayList<>(route);
        double bestLen = loopKm(lat, lon, best);
        boolean improved = true;
        while (improved) {
            improved = false;
            for (int i = 0; i < best.size() - 1; i++) {
                for (int j = i + 1; j < best.size(); j++) {
                    List<Candidate> cand = new ArrayList<>(best);
                    java.util.Collections.reverse(cand.subList(i, j + 1));
                    double len = loopKm(lat, lon, cand);
                    if (len + 1e-9 < bestLen) {
                        best = cand;
                        bestLen = len;
                        improved = true;
                    }
                }
            }
        }
        return best;
    }

    /** Station → stops in order → back to the station. */
    public static double loopKm(double lat, double lon, List<Candidate> route) {
        double km = 0;
        double curLat = lat, curLon = lon;
        for (Candidate c : route) {
            km += GeoUtil.haversineKm(curLat, curLon, c.lat(), c.lon());
            curLat = c.lat();
            curLon = c.lon();
        }
        return km + GeoUtil.haversineKm(curLat, curLon, lat, lon);
    }
}
