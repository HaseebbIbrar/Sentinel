package com.sentinel.backend.ml;

import java.text.Normalizer;
import java.util.*;

/**
 * The support chat's text classifier, written from scratch (no ML library, no outside API).
 *
 * <p>A message is turned into a sparse TF-IDF vector of word unigrams, word bigrams and character
 * trigrams (the trigrams make it tolerant of typos and word endings). A multinomial logistic
 * regression (softmax) maps that vector to one of the intents. It is trained with stochastic gradient
 * descent, a decaying learning rate and L2 regularisation, on example questions written for this app.
 */
public final class IntentClassifier {

    public record Example(String text, String intent) {}

    public record Prediction(String intent, double confidence, String runnerUp, double runnerUpConfidence,
                             int knownFeatures) {}

    public record Evaluation(double accuracy, double macroF1, int trainSize, int testSize,
                             Map<String, Double> f1ByIntent, List<String> mistakes) {}

    private final List<String> labels;
    private final Map<String, Integer> featureIndex;
    private final double[] idf;
    private final double[][] weights; // [label][feature]
    private final double[] bias;

    private IntentClassifier(List<String> labels, Map<String, Integer> featureIndex, double[] idf,
                             double[][] weights, double[] bias) {
        this.labels = labels;
        this.featureIndex = featureIndex;
        this.idf = idf;
        this.weights = weights;
        this.bias = bias;
    }

    public List<String> labels() { return labels; }

    public int featureCount() { return idf.length; }

    // ------------------------------------------------------------------ text -> features

    /** Lower-case, strip accents and punctuation, split into words, and cut common English endings. */
    public static List<String> tokens(String text) {
        String s = Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replace("'", "")
                .replaceAll("[^a-z0-9]+", " ")
                .trim();
        List<String> out = new ArrayList<>();
        if (s.isEmpty()) return out;
        for (String w : s.split(" ")) {
            String t = stem(w);
            out.add(SYNONYMS.getOrDefault(w, SYNONYMS.getOrDefault(t, t)));
        }
        return out;
    }

    /**
     * Words that mean the same thing here are mapped to one word, so an example using one teaches the model
     * about the others too (after stemming). Includes a few common Roman-Urdu words.
     */
    static final Map<String, String> SYNONYMS = Map.ofEntries(
            Map.entry("complaint", "report"), Map.entry("fir", "report"), Map.entry("incident", "report"),
            Map.entry("detective", "officer"), Map.entry("investigator", "officer"), Map.entry("cop", "officer"),
            Map.entry("policeman", "officer"),
            Map.entry("unsafe", "dangerou"), Map.entry("dangerous", "dangerou"), Map.entry("dangerou", "dangerou"),
            Map.entry("risky", "dangerou"), Map.entry("insecure", "dangerou"),
            Map.entry("thana", "station"), Map.entry("precinct", "station"),
            Map.entry("password", "password"), Map.entry("pasword", "password"), Map.entry("pin", "password"),
            Map.entry("signin", "login"), Map.entry("logon", "login"),
            Map.entry("investigation", "case"),
            Map.entry("stole", "steal"), Map.entry("stolen", "steal"), Map.entry("snatch", "steal"),
            Map.entry("snatched", "steal"), Map.entry("theft", "steal"), Map.entry("thief", "steal"),
            Map.entry("thieve", "steal"), Map.entry("robbed", "rob"), Map.entry("robbery", "rob"),
            Map.entry("mugged", "rob"), Map.entry("mugging", "rob"),
            Map.entry("car", "vehicle"), Map.entry("bike", "vehicle"), Map.entry("motorcycle", "vehicle"),
            Map.entry("motorbike", "vehicle"),
            Map.entry("house", "home"), Map.entry("flat", "home"), Map.entry("apartment", "home"),
            Map.entry("ghar", "home"),
            Map.entry("u", "you"), Map.entry("ur", "your"), Map.entry("pls", "please"), Map.entry("plz", "please"),
            Map.entry("kya", "what"), Map.entry("kahan", "where"), Map.entry("mera", "my"), Map.entry("meri", "my"),
            Map.entry("hai", "is"), Map.entry("nahi", "not"), Map.entry("raat", "night"),
            Map.entry("tonight", "night"), Map.entry("dark", "night"), Map.entry("midnight", "night"),
            Map.entry("late", "night"),
            Map.entry("rejected", "reject"), Map.entry("declined", "reject"), Map.entry("decline", "reject"),
            Map.entry("refused", "reject"), Map.entry("accept", "verify"), Map.entry("accepted", "verify"),
            Map.entry("approved", "verify"), Map.entry("approve", "verify"), Map.entry("verified", "verify"),
            Map.entry("scammer", "scam"), Map.entry("fraud", "scam"), Map.entry("cheat", "scam"),
            Map.entry("phishing", "scam"), Map.entry("otp", "code"),
            Map.entry("burglar", "burglary"), Map.entry("burglaries", "burglary"),
            Map.entry("stat", "statistic"), Map.entry("number", "statistic"), Map.entry("total", "statistic"),
            Map.entry("figure", "statistic"));

    /** A deliberately small stemmer: "reports", "reported", "reporting" all become "report". */
    static String stem(String w) {
        if (w.length() > 5 && w.endsWith("ing")) return w.substring(0, w.length() - 3);
        if (w.length() > 4 && w.endsWith("ed")) return w.substring(0, w.length() - 2);
        if (w.length() > 4 && w.endsWith("ies")) return w.substring(0, w.length() - 3) + "y";
        if (w.length() > 3 && w.endsWith("s") && !w.endsWith("ss")) return w.substring(0, w.length() - 1);
        return w;
    }

    /** Raw feature counts of a message. */
    static Map<String, Integer> rawFeatures(String text) {
        List<String> t = tokens(text);
        Map<String, Integer> f = new HashMap<>();
        for (int i = 0; i < t.size(); i++) {
            String w = t.get(i);
            f.merge("w:" + w, 1, Integer::sum);
            if (i + 1 < t.size()) f.merge("b:" + w + "_" + t.get(i + 1), 1, Integer::sum);
            String padded = "#" + w + "#";
            for (int j = 0; j + 3 <= padded.length(); j++) f.merge("c:" + padded.substring(j, j + 3), 1, Integer::sum);
        }
        return f;
    }

    /** Sparse, L2-normalised TF-IDF vector: parallel arrays of feature ids and values. */
    private record Sparse(int[] idx, double[] val) {}

    private Sparse vector(String text) {
        return vectorize(rawFeatures(text), featureIndex, idf);
    }

    private static Sparse vectorize(Map<String, Integer> raw, Map<String, Integer> index, double[] idf) {
        List<int[]> known = new ArrayList<>();
        for (Map.Entry<String, Integer> e : raw.entrySet()) {
            Integer id = index.get(e.getKey());
            if (id != null) known.add(new int[]{id, e.getValue()});
        }
        int[] idx = new int[known.size()];
        double[] val = new double[known.size()];
        double norm = 0;
        for (int i = 0; i < known.size(); i++) {
            idx[i] = known.get(i)[0];
            val[i] = (1 + Math.log(known.get(i)[1])) * idf[idx[i]]; // sub-linear term frequency
            norm += val[i] * val[i];
        }
        norm = Math.sqrt(norm);
        if (norm > 0) for (int i = 0; i < val.length; i++) val[i] /= norm;
        return new Sparse(idx, val);
    }

    // ------------------------------------------------------------------------ training

    /**
     * Fits the model. Features seen only once in the training text are dropped (they can't generalise).
     *
     * @param epochs passes over the data
     * @param learningRate starting step size (decays as 1 / (1 + epoch * decay))
     * @param l2 L2 regularisation strength
     */
    public static IntentClassifier train(List<Example> data, int epochs, double learningRate, double l2, long seed) {
        List<String> labels = data.stream().map(Example::intent).distinct().sorted().toList();
        Map<String, Integer> labelId = new HashMap<>();
        for (int i = 0; i < labels.size(); i++) labelId.put(labels.get(i), i);

        // vocabulary and document frequencies
        List<Map<String, Integer>> raws = new ArrayList<>();
        Map<String, Integer> df = new HashMap<>();
        for (Example e : data) {
            Map<String, Integer> r = rawFeatures(e.text());
            raws.add(r);
            for (String k : r.keySet()) df.merge(k, 1, Integer::sum);
        }
        List<String> kept = df.entrySet().stream().filter(e -> e.getValue() >= 2 || e.getKey().startsWith("w:"))
                .map(Map.Entry::getKey).sorted().toList();
        Map<String, Integer> index = new HashMap<>();
        double[] idf = new double[kept.size()];
        int n = data.size();
        for (int i = 0; i < kept.size(); i++) {
            index.put(kept.get(i), i);
            idf[i] = Math.log((1.0 + n) / (1.0 + df.get(kept.get(i)))) + 1.0;
        }
        Sparse[] x = new Sparse[n];
        int[] y = new int[n];
        for (int i = 0; i < n; i++) {
            x[i] = vectorize(raws.get(i), index, idf);
            y[i] = labelId.get(data.get(i).intent());
        }

        int k = labels.size();
        int d = kept.size();
        double[][] w = new double[k][d];
        double[] b = new double[k];
        Random rnd = new Random(seed);
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) order[i] = i;
        double[] p = new double[k];

        for (int epoch = 0; epoch < epochs; epoch++) {
            Collections.shuffle(Arrays.asList(order), rnd);
            double lr = learningRate / (1 + epoch * 0.05);
            for (int oi : order) {
                Sparse v = x[oi];
                softmax(w, b, v, p);
                for (int c = 0; c < k; c++) {
                    double g = p[c] - (c == y[oi] ? 1 : 0); // gradient of cross-entropy w.r.t. the logit
                    double[] wc = w[c];
                    for (int j = 0; j < v.idx.length; j++) {
                        int f = v.idx[j];
                        wc[f] -= lr * (g * v.val[j] + l2 * wc[f]);
                    }
                    b[c] -= lr * g;
                }
            }
        }
        return new IntentClassifier(labels, index, idf, w, b);
    }

    private static void softmax(double[][] w, double[] b, Sparse v, double[] out) {
        double max = Double.NEGATIVE_INFINITY;
        for (int c = 0; c < w.length; c++) {
            double z = b[c];
            for (int j = 0; j < v.idx.length; j++) z += w[c][v.idx[j]] * v.val[j];
            out[c] = z;
            max = Math.max(max, z);
        }
        double sum = 0;
        for (int c = 0; c < out.length; c++) {
            out[c] = Math.exp(out[c] - max);
            sum += out[c];
        }
        for (int c = 0; c < out.length; c++) out[c] /= sum;
    }

    // ------------------------------------------------------------------------ serving

    public Prediction predict(String text) {
        Sparse v = vector(text);
        double[] p = new double[labels.size()];
        softmax(weights, bias, v, p);
        int best = 0, second = -1;
        for (int c = 1; c < p.length; c++) if (p[c] > p[best]) best = c;
        for (int c = 0; c < p.length; c++) if (c != best && (second < 0 || p[c] > p[second])) second = c;
        return new Prediction(labels.get(best), p[best],
                second < 0 ? null : labels.get(second), second < 0 ? 0 : p[second], v.idx.length);
    }

    // ---------------------------------------------------------------------- evaluation

    /**
     * Stratified hold-out test: a share of every intent's examples is kept out of training, the model is
     * trained on the rest and scored on the held-out questions it has never seen.
     */
    public static Evaluation evaluate(List<Example> data, double testShare, int epochs, double learningRate,
                                      double l2, long seed) {
        Map<String, List<Example>> byIntent = new TreeMap<>();
        for (Example e : data) byIntent.computeIfAbsent(e.intent(), z -> new ArrayList<>()).add(e);
        List<Example> train = new ArrayList<>();
        List<Example> test = new ArrayList<>();
        Random rnd = new Random(seed);
        for (List<Example> group : byIntent.values()) {
            List<Example> g = new ArrayList<>(group);
            Collections.shuffle(g, rnd);
            int t = Math.max(1, (int) Math.round(g.size() * testShare));
            test.addAll(g.subList(0, t));
            train.addAll(g.subList(t, g.size()));
        }
        IntentClassifier m = train(train, epochs, learningRate, l2, seed);

        Map<String, int[]> counts = new TreeMap<>(); // tp, fp, fn
        for (String l : byIntent.keySet()) counts.put(l, new int[3]);
        int correct = 0;
        List<String> mistakes = new ArrayList<>();
        for (Example e : test) {
            String got = m.predict(e.text()).intent();
            if (got.equals(e.intent())) {
                correct++;
                counts.get(got)[0]++;
            } else {
                counts.get(got)[1]++;
                counts.get(e.intent())[2]++;
                mistakes.add("\"" + e.text() + "\" → " + got + " (expected " + e.intent() + ")");
            }
        }
        Map<String, Double> f1 = new TreeMap<>();
        double sum = 0;
        for (Map.Entry<String, int[]> c : counts.entrySet()) {
            int tp = c.getValue()[0], fp = c.getValue()[1], fn = c.getValue()[2];
            double prec = tp + fp == 0 ? 0 : tp / (double) (tp + fp);
            double rec = tp + fn == 0 ? 0 : tp / (double) (tp + fn);
            double score = prec + rec == 0 ? 0 : 2 * prec * rec / (prec + rec);
            f1.put(c.getKey(), score);
            sum += score;
        }
        return new Evaluation(correct / (double) test.size(), sum / counts.size(), train.size(), test.size(), f1, mistakes);
    }

    // ------------------------------------------------------------------------ dataset

    /** One intent of the training file: its name, example questions and fixed answers by role. */
    public record Intent(String name, List<String> examples, Map<String, String> answers) {}

    /**
     * Reads the training file. Format: a line "== name" starts an intent; "&gt; text" is its answer for
     * everyone and "&gt;ROLE text" an answer for one role (CITIZEN, OFFICER, SUPERVISOR, HEAD, ADMIN, STAFF);
     * every other non-blank line is an example question; "#" starts a comment.
     */
    public static List<Intent> parse(List<String> lines) {
        List<Intent> out = new ArrayList<>();
        String name = null;
        List<String> examples = null;
        Map<String, String> answers = null;
        for (String raw : lines) {
            String line = raw.strip();
            if (line.isEmpty() || line.startsWith("#")) continue;
            if (line.startsWith("==")) {
                if (name != null) out.add(new Intent(name, examples, answers));
                name = line.substring(2).strip();
                examples = new ArrayList<>();
                answers = new LinkedHashMap<>();
            } else if (name == null) {
                throw new IllegalArgumentException("Example before the first intent: " + line);
            } else if (line.startsWith(">")) {
                String rest = line.substring(1);
                String role = "ALL";
                int sp = rest.indexOf(' ');
                if (!rest.startsWith(" ") && sp > 0) {
                    role = rest.substring(0, sp);
                    rest = rest.substring(sp);
                }
                answers.merge(role, rest.strip(), (a, b) -> a + "\n" + b);
            } else {
                examples.add(line);
            }
        }
        if (name != null) out.add(new Intent(name, examples, answers));
        return out;
    }

    public static List<Example> examples(List<Intent> intents) {
        List<Example> out = new ArrayList<>();
        for (Intent i : intents) for (String e : i.examples()) out.add(new Example(e, i.name()));
        return out;
    }
}
