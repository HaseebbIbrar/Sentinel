package com.sentinel.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sentinel.backend.domain.CrimeRecord;
import com.sentinel.backend.domain.RecordSource;
import com.sentinel.backend.repo.CrimeRecordRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Imports historical crime RECORDS (data only) from the City of Chicago open-data portal,
 * dataset "Crimes - 2001 to Present" (ijzp-q8t2). This is the only outside service the backend
 * talks to, and it is used only to fill the crime_records table. All model training happens
 * afterwards, locally, in {@link ModelService}.
 */
@Service
public class OpenDataImporter {
    private static final Logger log = LoggerFactory.getLogger(OpenDataImporter.class);
    private static final String ENDPOINT = "https://data.cityofchicago.org/resource/ijzp-q8t2.json";
    private static final int PAGE = 20000;

    private final CrimeRecordRepository records;
    private final TransactionTemplate tx;
    private final ObjectMapper json;
    private final int maxRecords;
    private final int days;
    private final double minLat, maxLat, minLon, maxLon;

    public OpenDataImporter(CrimeRecordRepository records, TransactionTemplate tx, ObjectMapper json,
                            @Value("${sentinel.import.max-records:60000}") int maxRecords,
                            @Value("${sentinel.import.days:365}") int days,
                            @Value("${sentinel.import.min-lat:41.83}") double minLat,
                            @Value("${sentinel.import.max-lat:41.93}") double maxLat,
                            @Value("${sentinel.import.min-lon:-87.70}") double minLon,
                            @Value("${sentinel.import.max-lon:-87.60}") double maxLon) {
        this.records = records;
        this.tx = tx;
        this.json = json;
        this.maxRecords = maxRecords;
        this.days = days;
        this.minLat = minLat;
        this.maxLat = maxLat;
        this.minLon = minLon;
        this.maxLon = maxLon;
    }

    /** Downloads up to max-records crimes from the last `days` days inside the configured area. */
    public int importRecent() {
        // ids already stored, so a top-up import never duplicates (and paging overlaps are skipped)
        java.util.Set<String> seen = new java.util.HashSet<>(records.findExternalIds());
        String since = LocalDateTime.now().minusDays(days).truncatedTo(ChronoUnit.SECONDS)
                .format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        String where = String.format(Locale.US,
                "date > '%s' AND latitude IS NOT NULL AND latitude between %.4f and %.4f AND longitude between %.4f and %.4f",
                since, minLat, maxLat, minLon, maxLon);
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(30)).build();

        int total = 0;
        log.info("Importing crime records from the Chicago open-data portal (area {}..{}, {}..{}; last {} days)...",
                minLat, maxLat, minLon, maxLon, days);
        for (int offset = 0; offset < maxRecords; offset += PAGE) {
            int limit = Math.min(PAGE, maxRecords - offset);
            String url = ENDPOINT
                    + "?$select=" + enc("id,date,primary_type,description,location_description,arrest,latitude,longitude")
                    + "&$where=" + enc(where)
                    + "&$order=" + enc("date DESC,id ASC") // unique order: stable pages
                    + "&$limit=" + limit
                    + "&$offset=" + offset;
            try {
                HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                        .timeout(Duration.ofMinutes(3))
                        .header("Accept", "application/json")
                        .GET().build();
                HttpResponse<String> res = sendWithRetry(http, req);
                if (res.statusCode() != 200) {
                    log.warn("Open-data portal answered HTTP {}: {}", res.statusCode(), abbreviate(res.body()));
                    break;
                }
                JsonNode arr = json.readTree(res.body());
                List<CrimeRecord> batch = new ArrayList<>(arr.size());
                for (JsonNode n : arr) {
                    CrimeRecord r = toRecord(n);
                    if (r != null && seen.add(r.externalId)) batch.add(r);
                }
                if (!batch.isEmpty()) tx.executeWithoutResult(s -> records.saveAll(batch));
                total += batch.size();
                log.info("  page at offset {}: {} rows, {} new; {} imported so far", offset, arr.size(), batch.size(), total);
                if (arr.size() < limit) break; // last page
            } catch (Exception e) {
                log.warn("Import stopped after {} records: {}", total, e.toString());
                break;
            }
        }
        log.info("Import finished: {} crime records", total);
        return total;
    }

    /** The portal throttles bursts (HTTP 429/503): wait and retry a few times before giving up. */
    private HttpResponse<String> sendWithRetry(HttpClient http, HttpRequest req) throws Exception {
        long waitMs = 5000;
        HttpResponse<String> res = null;
        for (int attempt = 1; attempt <= 5; attempt++) {
            res = http.send(req, HttpResponse.BodyHandlers.ofString());
            int code = res.statusCode();
            if (code != 429 && code != 502 && code != 503 && code != 504) return res;
            log.info("  portal busy (HTTP {}), retrying in {} s (attempt {}/5)", code, waitMs / 1000, attempt);
            Thread.sleep(waitMs);
            waitMs *= 2;
        }
        return res;
    }

    private CrimeRecord toRecord(JsonNode n) {
        try {
            if (!n.hasNonNull("latitude") || !n.hasNonNull("longitude") || !n.hasNonNull("date")) return null;
            CrimeRecord r = new CrimeRecord();
            r.externalId = "CHI-" + n.path("id").asText();
            r.source = RecordSource.OPEN_DATA;
            r.primaryType = cut(n.path("primary_type").asText("OTHER OFFENSE").toUpperCase(Locale.ROOT), 60);
            r.description = cut(n.path("description").asText(null), 255);
            r.locationDescription = cut(n.path("location_description").asText(null), 255);
            r.occurredAt = LocalDateTime.parse(n.path("date").asText()); // e.g. 2025-11-30T23:55:00.000
            r.latitude = n.path("latitude").asDouble();
            r.longitude = n.path("longitude").asDouble();
            r.arrest = n.path("arrest").asBoolean(false);
            if (r.latitude == 0 || r.longitude == 0) return null;
            return r;
        } catch (Exception e) {
            return null; // skip malformed rows
        }
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String cut(String s, int max) {
        return s == null ? null : (s.length() <= max ? s : s.substring(0, max));
    }

    private static String abbreviate(String s) {
        return s == null ? "" : s.substring(0, Math.min(300, s.length()));
    }
}
