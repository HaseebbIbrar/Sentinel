package com.sentinel.backend.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sentinel.backend.config.ApiException;
import com.sentinel.backend.domain.Hotspot;
import com.sentinel.backend.domain.ModelRun;
import com.sentinel.backend.ml.Elbow;
import com.sentinel.backend.ml.GeoUtil;
import com.sentinel.backend.ml.KMeans;
import com.sentinel.backend.ml.RiskForecaster;
import com.sentinel.backend.ml.Silhouette;
import com.sentinel.backend.repo.CrimeRecordRepository;
import com.sentinel.backend.repo.HotspotRepository;
import com.sentinel.backend.repo.ModelRunRepository;
import com.sentinel.backend.repo.TrainingRow;
import com.sentinel.backend.web.Dtos.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;

/**
 * Trains, stores and serves the two models:
 *   1. K-means hotspot zones (k chosen by silhouette score),
 *   2. the per-zone, per-hour-of-week risk forecaster.
 * Both are trained here, from the crime records in our own database. No external AI service is used.
 */
@Service
public class ModelService {
    private static final Logger log = LoggerFactory.getLogger(ModelService.class);

    static final int[] K_CANDIDATES = {4, 6, 8, 10, 12, 14, 16, 18, 20, 24, 28};
    static final double BETA = 2.0;          // smoothing strength, in pseudo-weeks
    static final int MIN_RECORDS = 300;
    static final int TEST_DAYS = 28;         // most recent 4 weeks are held out to evaluate the forecaster
    static final double COVERAGE_KM = 3.0;   // further than this from every zone = outside the data

    private final CrimeRecordRepository records;
    private final ModelRunRepository runs;
    private final HotspotRepository hotspots;
    private final ObjectMapper json;
    private final TransactionTemplate tx;
    private final ZoneId cityZone;

    private volatile Snapshot current;

    /** The active model held in memory: the run, its zones, and the forecaster. */
    public record Snapshot(ModelRun run, List<Hotspot> zones, RiskForecaster forecaster) {}

    /** Risk at one place and time. */
    public record Risk(Hotspot zone, double distanceKm, double percentile, String level, double expectedNext3h) {}

    public ModelService(CrimeRecordRepository records, ModelRunRepository runs, HotspotRepository hotspots,
                        ObjectMapper json, TransactionTemplate tx,
                        @Value("${sentinel.city-timezone:America/Chicago}") String cityZone) {
        this.records = records;
        this.runs = runs;
        this.hotspots = hotspots;
        this.json = json;
        this.tx = tx;
        this.cityZone = ZoneId.of(cityZone);
    }

    public LocalDateTime cityNow() { return LocalDateTime.now(cityZone); }

    public Optional<Snapshot> snapshot() { return Optional.ofNullable(current); }

    public Snapshot require() {
        Snapshot s = current;
        if (s == null) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                "The hotspot model hasn't been trained yet. Ask the department head to train it.");
        return s;
    }

    /** Loads the active run from the database into memory. Returns false if there is none. */
    public boolean loadActive() {
        Optional<ModelRun> run = runs.findFirstByActiveTrueOrderByVersionDesc();
        if (run.isEmpty()) return false;
        try {
            double[][] rates = json.readValue(run.get().ratesJson, double[][].class);
            List<Hotspot> zones = hotspots.findByModelRunIdOrderByZoneIndex(run.get().id);
            current = new Snapshot(run.get(), zones, new RiskForecaster(rates));
            log.info("Loaded hotspot model v{} ({} zones)", run.get().version, zones.size());
            return true;
        } catch (Exception e) {
            log.error("Could not load model v{}", run.get().version, e);
            return false;
        }
    }

    // ================================================================== training

    public synchronized ModelRun train(String trainedBy) {
        long t0 = System.currentTimeMillis();
        List<TrainingRow> rows = records.findTrainingRows();
        int n = rows.size();
        if (n < MIN_RECORDS) {
            throw ApiException.badRequest("Need at least " + MIN_RECORDS + " crime records to train; there are " + n);
        }
        log.info("Training on {} crime records...", n);

        // --- features: every crime as (x, y) in km around the data's centre
        double refLat = 0, refLon = 0;
        for (TrainingRow r : rows) {
            refLat += r.latitude();
            refLon += r.longitude();
        }
        refLat /= n;
        refLon /= n;
        double[][] pts = new double[n][];
        LocalDateTime[] times = new LocalDateTime[n];
        LocalDateTime min = LocalDateTime.MAX, max = LocalDateTime.MIN;
        for (int i = 0; i < n; i++) {
            TrainingRow r = rows.get(i);
            pts[i] = GeoUtil.toKm(r.latitude(), r.longitude(), refLat, refLon);
            times[i] = r.occurredAt();
            if (times[i].isBefore(min)) min = times[i];
            if (times[i].isAfter(max)) max = times[i];
        }

        // --- 1) K-means: fit every candidate k, choose k by the elbow of the inertia curve,
        //        and report each k's silhouette score as a quality check.
        Map<String, Double> kScores = new LinkedHashMap<>();
        Map<String, Double> kInertia = new LinkedHashMap<>();
        List<KMeans.Result> fits = new ArrayList<>();
        List<Integer> tried = new ArrayList<>();
        List<Double> silhouettes = new ArrayList<>();
        for (int k : K_CANDIDATES) {
            if (k * 20 > n) break; // need a reasonable number of crimes per zone
            KMeans.Result res = KMeans.fit(pts, k, 80, 42);
            double s = Silhouette.sampled(pts, res.labels(), k, 2000, 7);
            fits.add(res);
            tried.add(k);
            silhouettes.add(s);
            kScores.put(String.valueOf(k), round(s, 4));
            kInertia.put(String.valueOf(k), round(res.inertia(), 1));
            log.info("  k={} silhouette={} inertia={}", k, round(s, 4), round(res.inertia(), 1));
        }
        KMeans.Result best;
        double bestScore;
        if (fits.isEmpty()) {
            best = KMeans.fit(pts, Math.max(2, n / 50), 80, 42);
            bestScore = Silhouette.sampled(pts, best.labels(), best.k(), 2000, 7);
        } else {
            int[] ks = tried.stream().mapToInt(Integer::intValue).toArray();
            double[] inertias = fits.stream().mapToDouble(KMeans.Result::inertia).toArray();
            int knee = Elbow.knee(ks, inertias);
            best = fits.get(knee);
            bestScore = silhouettes.get(knee);
            log.info("  elbow of the inertia curve at k={} (silhouette {})", ks[knee], round(bestScore, 4));
        }
        int k = best.k();
        int[] labels = best.labels();

        // --- zone statistics
        List<Hotspot> zones = buildZones(rows, pts, labels, best.centroids(), refLat, refLon);

        // --- 2) forecaster: evaluate on held-out recent weeks, then refit on everything
        RiskForecaster.Evaluation ev = null;
        LocalDateTime testStart = max.minusDays(TEST_DAYS);
        if (RiskForecaster.weeksBetween(min, testStart) >= 4) {
            ev = RiskForecaster.evaluate(k, labels, times, testStart, max, BETA);
            log.info("  forecaster MAE {} vs flat baseline {} ({}% better) on {} held-out crimes",
                    round(ev.modelMae(), 4), round(ev.baselineMae(), 4), round(ev.improvementPct(), 1), ev.testCrimes());
        }
        double weeks = RiskForecaster.weeksBetween(min, max);
        RiskForecaster forecaster = RiskForecaster.fit(k, labels, times, weeks, BETA);

        // --- persist
        ModelRun run = new ModelRun();
        run.version = runs.maxVersion() + 1;
        run.k = k;
        run.silhouette = round(bestScore, 4);
        run.inertia = round(best.inertia(), 2);
        run.trainedRecords = n;
        run.weeksOfData = round(weeks, 1);
        run.dataFrom = min;
        run.dataTo = max;
        run.trainedBy = trainedBy;
        run.refLat = refLat;
        run.refLon = refLon;
        if (ev != null) {
            run.forecastMae = round(ev.modelMae(), 5);
            run.baselineMae = round(ev.baselineMae(), 5);
            run.improvementPct = round(ev.improvementPct(), 2);
            run.testCrimes = ev.testCrimes();
        }
        try {
            run.kScoresJson = json.writeValueAsString(kScores);
            run.kInertiaJson = json.writeValueAsString(kInertia);
            run.ratesJson = json.writeValueAsString(forecaster.rates());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        run.active = true;
        run.trainingMillis = System.currentTimeMillis() - t0;

        tx.executeWithoutResult(status -> {
            runs.deactivateAll();
            runs.save(run);
            for (Hotspot h : zones) h.modelRun = run;
            hotspots.saveAll(zones);
        });
        current = new Snapshot(run, zones, forecaster);
        log.info("Model v{} trained: k={}, silhouette={}, {} ms", run.version, k, run.silhouette, run.trainingMillis);
        return run;
    }

    private List<Hotspot> buildZones(List<TrainingRow> rows, double[][] pts, int[] labels, double[][] centroids,
                                     double refLat, double refLon) {
        int k = centroids.length;
        List<List<Double>> dists = new ArrayList<>();
        List<Map<String, Integer>> cats = new ArrayList<>();
        int[][] hours = new int[k][24];
        int[][] days = new int[k][7];
        int[] counts = new int[k];
        int[] arrests = new int[k];
        for (int c = 0; c < k; c++) {
            dists.add(new ArrayList<>());
            cats.add(new HashMap<>());
        }
        for (int i = 0; i < pts.length; i++) {
            int c = labels[i];
            TrainingRow r = rows.get(i);
            counts[c]++;
            if (r.arrest()) arrests[c]++;
            dists.get(c).add(Math.sqrt(sq(pts[i], centroids[c])));
            cats.get(c).merge(r.primaryType(), 1, Integer::sum);
            hours[c][r.occurredAt().getHour()]++;
            days[c][r.occurredAt().getDayOfWeek().getValue() - 1]++;
        }

        List<Hotspot> zones = new ArrayList<>();
        double[] density = new double[k];
        for (int c = 0; c < k; c++) {
            Hotspot h = new Hotspot();
            h.zoneIndex = c;
            double[] ll = GeoUtil.toLatLon(centroids[c][0], centroids[c][1], refLat, refLon);
            h.centroidLat = ll[0];
            h.centroidLon = ll[1];
            List<Double> d = dists.get(c);
            Collections.sort(d);
            double radiusKm = d.isEmpty() ? 0.15 : Math.max(0.15, d.get((int) Math.floor(0.75 * (d.size() - 1))));
            h.radiusMeters = Math.round(radiusKm * 1000);
            h.crimeCount = counts[c];
            density[c] = counts[c] / (Math.PI * radiusKm * radiusKm);
            h.densityPerKm2 = round(density[c], 1);
            h.arrestRate = counts[c] == 0 ? 0 : round((double) arrests[c] / counts[c], 3);
            h.peakHour = argmax(hours[c]);
            h.peakDay = argmax(days[c]) + 1;
            List<Map.Entry<String, Integer>> top = new ArrayList<>(cats.get(c).entrySet());
            top.sort(Map.Entry.<String, Integer>comparingByValue().reversed());
            h.topCategory = top.isEmpty() ? "-" : top.get(0).getKey();
            List<NameCount> topList = top.stream().limit(6).map(e -> new NameCount(e.getKey(), e.getValue())).toList();
            try {
                h.categoriesJson = json.writeValueAsString(topList);
            } catch (Exception e) {
                h.categoriesJson = "[]";
            }
            zones.add(h);
        }
        for (Hotspot h : zones) {
            int atOrBelow = 0;
            for (double v : density) if (v <= density[h.zoneIndex]) atOrBelow++;
            h.densityPercentile = round(100.0 * atOrBelow / k, 1);
            h.riskLevel = RiskForecaster.level(h.densityPercentile);
        }
        return zones;
    }

    // =================================================================== serving

    /** Nearest zone and its forecast risk at the given time. Null zone if outside the covered area. */
    public Risk riskAt(double lat, double lon, LocalDateTime time) {
        Snapshot s = require();
        Hotspot nearest = null;
        double bestKm = Double.MAX_VALUE;
        for (Hotspot h : s.zones()) {
            double d = GeoUtil.haversineKm(lat, lon, h.centroidLat, h.centroidLon);
            if (d < bestKm) {
                bestKm = d;
                nearest = h;
            }
        }
        if (nearest == null || bestKm > COVERAGE_KM) return new Risk(null, bestKm, 0, "UNKNOWN", 0);
        int slot = RiskForecaster.slot(time);
        double rate = s.forecaster().rate(nearest.zoneIndex, slot);
        double pct = round(s.forecaster().percentile(rate), 1);
        double next3 = round(s.forecaster().expected(nearest.zoneIndex, slot, 3), 2);
        return new Risk(nearest, bestKm, pct, RiskForecaster.level(pct), next3);
    }

    public List<NameCount> categories(Hotspot h) {
        try {
            return json.readValue(h.categoriesJson, new TypeReference<List<NameCount>>() {});
        } catch (Exception e) {
            return List.of();
        }
    }

    public HotspotMap hotspotMap() {
        Snapshot s = require();
        LocalDateTime now = cityNow();
        int slot = RiskForecaster.slot(now);
        List<HotspotDto> list = new ArrayList<>();
        for (Hotspot h : s.zones()) {
            double pct = round(s.forecaster().percentile(s.forecaster().rate(h.zoneIndex, slot)), 1);
            list.add(new HotspotDto(h.zoneIndex, h.centroidLat, h.centroidLon, h.radiusMeters, h.crimeCount,
                    h.densityPerKm2, h.densityPercentile, h.riskLevel, h.topCategory, h.peakHour, h.peakDay,
                    h.arrestRate, categories(h), pct, RiskForecaster.level(pct),
                    round(s.forecaster().expected(h.zoneIndex, slot, 3), 2)));
        }
        return new HotspotMap(s.run().version, s.run().trainedAt, now, list);
    }

    /** Expected crimes in each of the 24 hours of today for a zone (for the radar's hourly chart). */
    public int[] hourlyProfileToday(int zone) {
        Snapshot s = require();
        int dayStart = (cityNow().getDayOfWeek().getValue() - 1) * 24;
        double max = 0;
        double[] v = new double[24];
        for (int h = 0; h < 24; h++) {
            v[h] = s.forecaster().rate(zone, dayStart + h);
            max = Math.max(max, v[h]);
        }
        int[] scaled = new int[24]; // 0..100 relative to the busiest hour today
        for (int h = 0; h < 24; h++) scaled[h] = max == 0 ? 0 : (int) Math.round(100 * v[h] / max);
        return scaled;
    }

    public ModelSummary summary(ModelRun r) {
        Map<String, Double> kScores = readMap(r.kScoresJson);
        Map<String, Double> kInertia = readMap(r.kInertiaJson);
        return new ModelSummary(r.version, r.k, r.silhouette, r.trainedRecords, r.weeksOfData, r.dataFrom, r.dataTo,
                r.trainedAt, r.trainedBy, r.trainingMillis, r.forecastMae, r.baselineMae, r.improvementPct,
                r.testCrimes, kScores, kInertia);
    }

    private Map<String, Double> readMap(String text) {
        try {
            if (text != null) return json.readValue(text, new TypeReference<LinkedHashMap<String, Double>>() {});
        } catch (Exception ignored) {
            // fall through
        }
        return Map.of();
    }

    public List<ModelSummary> history() {
        return runs.findAllByOrderByVersionDesc().stream().map(this::summary).toList();
    }

    // ------------------------------------------------------------------ helpers
    private static double sq(double[] a, double[] b) {
        double dx = a[0] - b[0], dy = a[1] - b[1];
        return dx * dx + dy * dy;
    }

    private static int argmax(int[] a) {
        int best = 0;
        for (int i = 1; i < a.length; i++) if (a[i] > a[best]) best = i;
        return best;
    }

    static double round(double v, int places) {
        if (Double.isNaN(v) || Double.isInfinite(v)) return 0;
        double f = Math.pow(10, places);
        return Math.round(v * f) / f;
    }
}
