package com.sentinel.backend.ml;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Arrays;

/**
 * Time-aware risk model, trained from scratch on the crime records.
 *
 * For every hotspot zone c and every hour of the week s (168 slots: Monday 00:00 ... Sunday 23:00)
 * it learns the expected number of crimes in that zone during that hour in a typical week:
 *
 *     rate[c][s] = (n[c][s] + beta * n[c] / 168) / (W + beta)
 *
 * n[c][s] = crimes seen in zone c during slot s, n[c] = all crimes in zone c, W = weeks of data.
 * The beta term is Bayesian smoothing: slots with little data are pulled towards the zone's
 * average hour, so one unusual night does not make a slot look dangerous forever.
 *
 * {@link #evaluate} holds out the most recent weeks, trains on everything before them and
 * compares the model's predictions with a baseline that spreads each zone's crimes evenly
 * over the week. Beating that baseline shows the time-of-week pattern is real and learned.
 */
public final class RiskForecaster {
    public static final int SLOTS = 168;

    private final double[][] rates;
    private final double[] sortedRates; // all k*168 rates, ascending, for percentile ranks

    public RiskForecaster(double[][] rates) {
        this.rates = rates;
        int k = rates.length;
        double[] all = new double[k * SLOTS];
        for (int c = 0; c < k; c++) System.arraycopy(rates[c], 0, all, c * SLOTS, SLOTS);
        Arrays.sort(all);
        this.sortedRates = all;
    }

    public record Evaluation(double modelMae, double baselineMae, double improvementPct,
                             int testCrimes, double testWeeks) {}

    /** Hour-of-week slot: Monday 00:00 = 0 ... Sunday 23:00 = 167. */
    public static int slot(LocalDateTime t) {
        return (t.getDayOfWeek().getValue() - 1) * 24 + t.getHour();
    }

    public static double weeksBetween(LocalDateTime from, LocalDateTime to) {
        double days = Duration.between(from, to).toMinutes() / (60.0 * 24.0);
        return Math.max(days / 7.0, 1.0 / 7.0);
    }

    public static RiskForecaster fit(int k, int[] labels, LocalDateTime[] times, double weeks, double beta) {
        double[][] counts = new double[k][SLOTS];
        double[] zoneTotals = new double[k];
        for (int i = 0; i < labels.length; i++) {
            counts[labels[i]][slot(times[i])]++;
            zoneTotals[labels[i]]++;
        }
        double[][] rates = new double[k][SLOTS];
        for (int c = 0; c < k; c++) {
            // the zone's average crimes per hour-slot per week; beta "pseudo-weeks" of it are mixed in
            double priorPerWeek = zoneTotals[c] / weeks / SLOTS;
            for (int s = 0; s < SLOTS; s++) {
                rates[c][s] = (counts[c][s] + beta * priorPerWeek) / (weeks + beta);
            }
        }
        return new RiskForecaster(rates);
    }

    public static Evaluation evaluate(int k, int[] labels, LocalDateTime[] times,
                                      LocalDateTime testStart, LocalDateTime end, double beta) {
        LocalDateTime min = LocalDateTime.MAX;
        int trainN = 0;
        for (LocalDateTime t : times) {
            if (t.isBefore(min)) min = t;
            if (t.isBefore(testStart)) trainN++;
        }
        int[] trLabels = new int[trainN];
        LocalDateTime[] trTimes = new LocalDateTime[trainN];
        double[][] actual = new double[k][SLOTS];
        int testCrimes = 0;
        int j = 0;
        for (int i = 0; i < labels.length; i++) {
            if (times[i].isBefore(testStart)) {
                trLabels[j] = labels[i];
                trTimes[j] = times[i];
                j++;
            } else if (!times[i].isAfter(end)) {
                actual[labels[i]][slot(times[i])]++;
                testCrimes++;
            }
        }
        double trainWeeks = weeksBetween(min, testStart);
        double testWeeks = weeksBetween(testStart, end);
        RiskForecaster model = fit(k, trLabels, trTimes, trainWeeks, beta);

        double[] zoneTotals = new double[k];
        for (int l : trLabels) zoneTotals[l]++;

        double modelErr = 0, baseErr = 0;
        for (int c = 0; c < k; c++) {
            double baselinePerSlot = zoneTotals[c] / trainWeeks / SLOTS * testWeeks;
            for (int s = 0; s < SLOTS; s++) {
                modelErr += Math.abs(model.rates[c][s] * testWeeks - actual[c][s]);
                baseErr += Math.abs(baselinePerSlot - actual[c][s]);
            }
        }
        int cells = k * SLOTS;
        double modelMae = modelErr / cells;
        double baseMae = baseErr / cells;
        double improvement = baseMae == 0 ? 0 : 100.0 * (baseMae - modelMae) / baseMae;
        return new Evaluation(modelMae, baseMae, improvement, testCrimes, testWeeks);
    }

    /** Expected crimes in zone c during slot s of a typical week. */
    public double rate(int c, int s) { return rates[c][s]; }

    /** Expected crimes in zone c over a run of consecutive hours starting at slot s (wraps past Sunday). */
    public double expected(int c, int startSlot, int hours) {
        double sum = 0;
        for (int h = 0; h < hours; h++) sum += rates[c][(startSlot + h) % SLOTS];
        return sum;
    }

    /** 0..100: share of all (zone, hour) rates that are at or below this rate. */
    public double percentile(double rate) {
        int pos = Arrays.binarySearch(sortedRates, rate);
        if (pos < 0) pos = -pos - 1;
        else while (pos + 1 < sortedRates.length && sortedRates[pos + 1] == rate) pos++;
        return 100.0 * Math.min(pos + 1, sortedRates.length) / sortedRates.length;
    }

    public double[][] rates() { return rates; }

    public int zones() { return rates.length; }

    /** Turns a 0..100 percentile into the level shown in the app. */
    public static String level(double percentile) {
        if (percentile >= 85) return "HIGH";
        if (percentile >= 60) return "ELEVATED";
        if (percentile >= 30) return "MODERATE";
        return "LOW";
    }
}
