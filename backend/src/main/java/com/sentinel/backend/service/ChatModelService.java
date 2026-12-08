package com.sentinel.backend.service;

import com.sentinel.backend.ml.IntentClassifier;
import com.sentinel.backend.web.Dtos.ChatInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Trains the support chat's intent model from scratch when the server starts (it takes well under a
 * second). First it is evaluated on a held-out 20 % of the example questions, then retrained on all of them.
 */
@Service
public class ChatModelService {
    private static final Logger log = LoggerFactory.getLogger(ChatModelService.class);
    static final int EPOCHS = 40;
    static final double LEARNING_RATE = 1.0;
    static final double L2 = 1e-5;
    static final long SEED = 7;

    private final IntentClassifier model;
    private final Map<String, IntentClassifier.Intent> intents = new HashMap<>();
    private final ChatInfo info;

    public ChatModelService() throws Exception {
        List<String> lines;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new ClassPathResource("chat/intents.txt").getInputStream(), StandardCharsets.UTF_8))) {
            lines = r.lines().toList();
        }
        List<IntentClassifier.Intent> parsed = IntentClassifier.parse(lines);
        for (IntentClassifier.Intent i : parsed) intents.put(i.name(), i);
        List<IntentClassifier.Example> examples = IntentClassifier.examples(parsed);

        long t0 = System.currentTimeMillis();
        IntentClassifier.Evaluation ev = IntentClassifier.evaluate(examples, 0.2, EPOCHS, LEARNING_RATE, L2, SEED);
        model = IntentClassifier.train(examples, EPOCHS, LEARNING_RATE, L2, SEED);
        long ms = System.currentTimeMillis() - t0;

        info = new ChatInfo(parsed.size(), examples.size(), model.featureCount(),
                Math.round(ev.accuracy() * 1000) / 10.0, Math.round(ev.macroF1() * 1000) / 10.0,
                ev.testSize(), LocalDateTime.now(), ms);
        log.info("Support chat model trained from scratch: {} intents, {} examples, {} features; "
                        + "held-out accuracy {}% on {} unseen questions (macro F1 {}%), {} ms",
                info.intents(), info.examples(), info.features(), info.heldOutAccuracy(), info.testQuestions(),
                info.macroF1(), ms);
    }

    public IntentClassifier.Prediction predict(String text) { return model.predict(text); }

    public IntentClassifier.Intent intent(String name) { return intents.get(name); }

    public ChatInfo info() { return info; }
}
