package com.sentinel.backend.service;

import com.sentinel.backend.config.AuthUser;
import com.sentinel.backend.domain.*;
import com.sentinel.backend.ml.GeoUtil;
import com.sentinel.backend.ml.IntentClassifier;
import com.sentinel.backend.repo.*;
import com.sentinel.backend.web.Dtos.ChatReply;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * The support chat. The from-scratch intent model ({@link ChatModelService}) decides what the user is
 * asking; this class answers, either with the fixed answer written for that intent (per role) or from live
 * data: the user's own reports and cases, the station's queue, and the hotspot model's forecast.
 */
@Service
public class ChatService {
    /** Below this confidence the assistant asks which topic was meant instead of guessing. */
    static final double MIN_CONFIDENCE = 0.40;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);

    /** How each intent is offered as a suggestion button. */
    private static final Map<String, String> LABELS = Map.ofEntries(
            Map.entry("capabilities", "What can you do?"), Map.entry("bot_identity", "Who are you?"),
            Map.entry("about_app", "What is Sentinel?"), Map.entry("how_to_report", "How do I report a crime?"),
            Map.entry("anonymous_report", "Can I report anonymously?"), Map.entry("report_status", "Status of my report"),
            Map.entry("report_rejected", "Why was my report rejected?"), Map.entry("edit_report", "Can I edit my report?"),
            Map.entry("risk_here", "Is it safe here now?"), Map.entry("best_time", "Safest time today"),
            Map.entry("hotspots_explained", "What is a hotspot?"), Map.entry("how_model_works", "How accurate is the model?"),
            Map.entry("safety_general", "Safety tips"), Map.entry("safety_night", "Safety tips at night"),
            Map.entry("vehicle_safety", "Protect my vehicle"), Map.entry("scam_safety", "Avoid scams"),
            Map.entry("home_safety", "Protect my home"), Map.entry("emergency", "Emergency"),
            Map.entry("forgot_password", "I forgot my password"), Map.entry("staff_account", "How do officers get accounts?"),
            Map.entry("my_cases", "My cases"), Map.entry("update_case", "How do I update a case?"),
            Map.entry("crime_series", "What is the crime-series check?"), Map.entry("patrol_plan", "Where should we patrol now?"),
            Map.entry("review_queue", "Pending reports"), Map.entry("assign_officer", "How do I assign an officer?"),
            Map.entry("retrain_model", "How do I retrain the model?"), Map.entry("stats_overview", "Give me the stats"),
            Map.entry("privacy", "Who can see my data?"), Map.entry("nearest_station", "Nearest station"),
            Map.entry("whoami", "Who am I signed in as?"), Map.entry("change_password", "Change my password"),
            Map.entry("sos_help", "How does SOS work?"), Map.entry("photos_help", "How do I add photos?"),
            Map.entry("notifications_help", "What are notifications?"), Map.entry("pdf_export", "Export a case as PDF"),
            Map.entry("language", "Switch to Urdu"));

    private final ChatModelService chatModel;
    private final ModelService models;
    private final CrimeReportRepository reports;
    private final CaseRepository cases;
    private final UserRepository users;
    private final StationRepository stations;
    private final CrimeRecordRepository records;

    public ChatService(ChatModelService chatModel, ModelService models, CrimeReportRepository reports,
                       CaseRepository cases, UserRepository users, StationRepository stations,
                       CrimeRecordRepository records) {
        this.chatModel = chatModel;
        this.models = models;
        this.reports = reports;
        this.cases = cases;
        this.users = users;
        this.stations = stations;
        this.records = records;
    }

    @Transactional(readOnly = true)
    public ChatReply reply(AuthUser me, String message, Double lat, Double lon) {
        IntentClassifier.Prediction p = chatModel.predict(message);
        double conf = Math.round(p.confidence() * 100) / 100.0;
        if (p.knownFeatures() == 0 || p.confidence() < MIN_CONFIDENCE) {
            List<String> guesses = new ArrayList<>();
            if (p.knownFeatures() > 0) {
                addLabel(guesses, p.intent());
                addLabel(guesses, p.runnerUp());
            }
            for (String s : defaults(me.role())) if (guesses.size() < 4 && !guesses.contains(s)) guesses.add(s);
            return new ChatReply("I'm not sure I understood that. Did you mean one of these? You can also rephrase it.",
                    "unknown", conf, guesses);
        }
        String text = answer(me, p.intent(), lat, lon);
        return new ChatReply(text, p.intent(), conf, followUps(me.role(), p.intent()));
    }

    // ------------------------------------------------------------------ answers

    private String answer(AuthUser me, String intent, Double lat, Double lon) {
        String live = switch (intent) {
            case "report_status" -> reportStatus(me);
            case "report_rejected" -> reportRejected(me);
            case "risk_here" -> riskHere(lat, lon);
            case "best_time" -> bestTime(lat, lon);
            case "hotspots_explained" -> fixed(me, intent) + hotspotNow();
            case "how_model_works" -> modelQuality();
            case "my_cases" -> myCases(me);
            case "patrol_plan" -> patrol(me);
            case "review_queue" -> reviewQueue(me);
            case "stats_overview" -> stats(me);
            case "nearest_station" -> nearestStation(lat, lon);
            case "whoami" -> whoAmI(me);
            default -> null;
        };
        if (live != null) return live;
        String fixed = fixed(me, intent);
        return fixed.isBlank() ? "I can help with that in the app's menus. Try asking it another way." : fixed;
    }

    /** The intent's fixed answer for this role: the role's own, else the staff one, else everyone's. */
    private String fixed(AuthUser me, String intent) {
        IntentClassifier.Intent i = chatModel.intent(intent);
        if (i == null) return "";
        Map<String, String> a = i.answers();
        String text = a.get(me.role().name());
        if (text == null && me.role() != Role.CITIZEN) text = a.get("STAFF");
        if (text == null) text = a.getOrDefault("ALL", "");
        return text.replace("{name}", firstName(me.fullName()));
    }

    private String reportStatus(AuthUser me) {
        if (!me.is(Role.CITIZEN)) return reviewQueue(me);
        List<CrimeReport> mine = reports.findByReporterIdOrderByCreatedAtDesc(me.id());
        if (mine.isEmpty()) {
            return "You haven't sent any reports yet. To report a crime, tap \"Report a crime\" on the home screen.";
        }
        StringBuilder sb = new StringBuilder("Your latest report" + (mine.size() > 1 ? "s" : "") + ":");
        for (CrimeReport r : mine.subList(0, Math.min(3, mine.size()))) {
            sb.append("\n• #").append(r.id).append(' ').append(CaseService.pretty(r.category))
                    .append(" (").append(r.createdAt.format(DAY)).append("): ");
            switch (r.status) {
                case SUBMITTED -> sb.append("waiting for review by ")
                        .append(r.station != null ? r.station.name : "the station").append('.');
                case REJECTED -> sb.append("rejected").append(r.reviewNote != null ? ": \"" + r.reviewNote + "\"" : ".");
                case VERIFIED -> {
                    sb.append("verified");
                    InvestigationCase c = r.caseId == null ? null : cases.findById(r.caseId).orElse(null);
                    if (c != null) {
                        sb.append(", case ").append(c.caseNumber).append(" is ").append(caseStatus(c.status))
                                .append(c.assignedOfficer != null ? " with " + c.assignedOfficer.fullName : "")
                                .append('.');
                    } else {
                        sb.append('.');
                    }
                }
            }
        }
        if (mine.size() > 3) sb.append("\nSee all ").append(mine.size()).append(" under \"My reports\".");
        return sb.toString();
    }

    private String reportRejected(AuthUser me) {
        if (!me.is(Role.CITIZEN)) {
            return "Supervisors reject a report with a short reason that the citizen sees in \"My reports\". "
                    + "A rejected report doesn't become a case or training data.";
        }
        Optional<CrimeReport> rejected = reports.findByReporterIdOrderByCreatedAtDesc(me.id()).stream()
                .filter(r -> r.status == ReportStatus.REJECTED).findFirst();
        if (rejected.isEmpty()) return "None of your reports has been rejected. Ask \"status of my report\" to see where they are.";
        CrimeReport r = rejected.get();
        return "Report #" + r.id + " (" + CaseService.pretty(r.category) + ", " + r.createdAt.format(DAY) + ") was rejected by "
                + (r.station != null ? r.station.name : "the station")
                + (r.reviewNote != null ? ": \"" + r.reviewNote + "\"" : ".")
                + "\nIf you can add what was missing, send a new report with the extra details.";
    }

    private String riskHere(Double lat, Double lon) {
        if (lat == null || lon == null) return "I need a location for that. Open the Safety Radar, or allow location access and ask again.";
        if (models.snapshot().isEmpty()) return "The hotspot model is still being trained. Please try again in a few minutes.";
        ModelService.Risk r = models.riskAt(lat, lon, models.cityNow());
        if (r.zone() == null) {
            return "That place is outside the area Sentinel has data for (central Chicago), so I can't give a forecast there.";
        }
        String level = r.level().charAt(0) + r.level().substring(1).toLowerCase(Locale.ROOT);
        String where = r.distanceKm() * 1000 <= r.zone().radiusMeters
                ? "You're inside hotspot zone " + (r.zone().zoneIndex + 1)
                : "The nearest hotspot zone is " + (r.zone().zoneIndex + 1) + ", " + Math.round(r.distanceKm() * 1000) + " m away";
        String advice = switch (r.level()) {
            case "HIGH" -> "Stay in lit, busy places and keep valuables out of sight.";
            case "ELEVATED" -> "Above average for this hour, so stay alert.";
            case "MODERATE" -> "About average for this hour.";
            default -> "Quieter than usual for this hour.";
        };
        return where + ". Risk right now: " + level + " (" + Math.round(r.percentile()) + "th percentile of all zone-hours). "
                + "Most common here: " + CaseService.pretty(r.zone().topCategory).toLowerCase(Locale.ROOT)
                + ". Expected incidents in the next 3 hours: " + r.expectedNext3h() + ". " + advice
                + "\n(Based on the place you last used in the app.)";
    }

    private String bestTime(Double lat, Double lon) {
        if (lat == null || lon == null) return "I need a location for that. Open the Safety Radar, or allow location access and ask again.";
        if (models.snapshot().isEmpty()) return "The hotspot model is still being trained. Please try again in a few minutes.";
        ModelService.Risk r = models.riskAt(lat, lon, models.cityNow());
        if (r.zone() == null) return "That place is outside the area Sentinel has data for (central Chicago).";
        int[] profile = models.hourlyProfileToday(r.zone().zoneIndex);
        Integer[] hours = new Integer[24];
        for (int h = 0; h < 24; h++) hours[h] = h;
        Arrays.sort(hours, Comparator.comparingInt(h -> profile[h]));
        List<String> quiet = new ArrayList<>();
        List<String> busy = new ArrayList<>();
        for (int i = 0; i < 3; i++) quiet.add(hour(hours[i]));
        for (int i = 23; i > 20; i--) busy.add(hour(hours[i]));
        return "For zone " + (r.zone().zoneIndex + 1) + " today (Chicago time):\n• Quietest hours: " + String.join(", ", quiet)
                + "\n• Riskiest hours: " + String.join(", ", busy)
                + "\nThe Safety Radar shows the full hour-by-hour chart.";
    }

    private String hotspotNow() {
        if (models.snapshot().isEmpty()) return "";
        var map = models.hotspotMap();
        var top = map.zones().stream().max(Comparator.comparingDouble(z -> z.nowPercentile())).orElse(null);
        if (top == null) return "";
        return "\nThe current model has " + map.zones().size() + " zones. The riskiest one this hour is zone " + (top.zoneIndex() + 1)
                + " (mostly " + CaseService.pretty(top.topCategory()).toLowerCase(Locale.ROOT) + ").";
    }

    private String modelQuality() {
        String how = "Sentinel's models are trained from scratch on its own database. K-means groups crimes into hotspot "
                + "zones (k is picked with the elbow method), and a forecaster learns how many crimes each zone has in each "
                + "of the 168 hours of the week. It is tested on the latest 4 weeks, which it didn't see during training.";
        if (models.snapshot().isEmpty()) return how + "\nThe first model is still being trained.";
        ModelRun run = models.snapshot().get().run();
        return how + "\nCurrent model (v" + run.version + ", trained " + run.trainedAt.format(DAY) + "): " + run.k + " zones from "
                + String.format(Locale.US, "%,d", run.trainedRecords) + " crimes, silhouette "
                + String.format(Locale.US, "%.2f", run.silhouette) + ", forecast error "
                + String.format(Locale.US, "%.1f", run.improvementPct) + "% lower than a flat baseline on "
                + String.format(Locale.US, "%,d", run.testCrimes) + " held-out crimes."
                + "\nThis chat's own model: " + chatModel.info().intents() + " topics, "
                + chatModel.info().heldOutAccuracy() + "% accuracy on questions it never saw.";
    }

    private String myCases(AuthUser me) {
        Set<CaseStatus> open = CaseService.openStatuses();
        List<InvestigationCase> list = switch (me.role()) {
            case OFFICER -> cases.findByAssignedOfficerIdOrderByUpdatedAtDesc(me.id());
            case SUPERVISOR -> cases.findByStationIdOrderByUpdatedAtDesc(me.stationId());
            case HEAD, ADMIN -> cases.findAllByOrderByUpdatedAtDesc();
            default -> null;
        };
        if (list == null) {
            return "Citizens don't have cases. When the station verifies your report it becomes a case, and you can follow "
                    + "it under \"My reports\". Ask \"status of my report\".";
        }
        List<InvestigationCase> active = list.stream().filter(c -> open.contains(c.status))
                .sorted(Comparator.comparing((InvestigationCase c) -> c.priority).reversed()
                        .thenComparing(c -> c.updatedAt, Comparator.reverseOrder()))
                .toList();
        long unassigned = active.stream().filter(c -> c.assignedOfficer == null).count();
        long closed = list.stream().filter(c -> c.status.isClosed()).count();
        String scope = switch (me.role()) {
            case OFFICER -> "You have";
            case SUPERVISOR -> "Your station has";
            default -> "All stations have";
        };
        StringBuilder sb = new StringBuilder(scope + " " + active.size() + " open case" + (active.size() == 1 ? "" : "s")
                + " and " + closed + " closed.");
        if (!me.is(Role.OFFICER) && unassigned > 0) sb.append(' ').append(unassigned).append(" still need an officer.");
        if (!active.isEmpty()) sb.append("\nMost urgent:");
        for (InvestigationCase c : active.subList(0, Math.min(3, active.size()))) {
            sb.append("\n• ").append(c.caseNumber).append(" · ").append(c.priority).append(" · ").append(c.title)
                    .append(" (").append(caseStatus(c.status)).append(')');
        }
        return sb.toString();
    }

    private String patrol(AuthUser me) {
        if (me.is(Role.CITIZEN)) {
            return "Patrol planning is for police. To see how risky a place is right now, open the Safety Radar or ask "
                    + "\"is it safe here now\".";
        }
        if (models.snapshot().isEmpty()) return "The hotspot model is still being trained. Please try again in a few minutes.";
        var zones = new ArrayList<>(models.hotspotMap().zones());
        zones.sort(Comparator.comparingDouble((com.sentinel.backend.web.Dtos.HotspotDto z) -> z.expectedNext3h()).reversed());
        StringBuilder sb = new StringBuilder("Zones with the most crime expected in the next 3 hours:");
        for (var z : zones.subList(0, Math.min(3, zones.size()))) {
            sb.append("\n• Zone ").append(z.zoneIndex() + 1).append(": ").append(z.expectedNext3h()).append(" expected, ")
                    .append(z.nowLevel().toLowerCase(Locale.ROOT)).append(" risk, mostly ")
                    .append(CaseService.pretty(z.topCategory()).toLowerCase(Locale.ROOT));
        }
        sb.append("\nOpen \"Patrol plan\" for the shortest route through them from your station.");
        return sb.toString();
    }

    private String reviewQueue(AuthUser me) {
        return switch (me.role()) {
            case SUPERVISOR -> {
                List<CrimeReport> q = reports.findByStatusAndStationIdOrderByCreatedAtAsc(ReportStatus.SUBMITTED, me.stationId());
                yield q.isEmpty() ? "No reports are waiting for your review. Nice work."
                        : q.size() + " report" + (q.size() == 1 ? " is" : "s are") + " waiting for your review. The oldest is #"
                          + q.get(0).id + " (" + CaseService.pretty(q.get(0).category) + ", sent " + q.get(0).createdAt.format(DAY)
                          + "). Open \"Review reports\" to verify or reject them.";
            }
            case HEAD -> {
                List<CrimeReport> q = reports.findByStatusOrderByCreatedAtAsc(ReportStatus.SUBMITTED);
                if (q.isEmpty()) yield "No citizen reports are waiting for review at any station.";
                Map<String, Long> by = new TreeMap<>();
                for (CrimeReport r : q) by.merge(r.station != null ? r.station.name : "No station", 1L, Long::sum);
                StringBuilder sb = new StringBuilder(q.size() + " reports are waiting for review:");
                by.forEach((k, v) -> sb.append("\n• ").append(k).append(": ").append(v));
                yield sb.toString();
            }
            case CITIZEN -> reportStatus(me);
            default -> "Citizen reports are reviewed by each station's supervisor (and the department head). "
                       + "Once verified, they become cases that can be assigned to officers.";
        };
    }

    private String stats(AuthUser me) {
        long recs = records.count();
        String model = models.snapshot().map(s -> s.run().k + " hotspot zones").orElse("no model yet");
        if (me.is(Role.CITIZEN)) {
            long mine = reports.findByReporterIdOrderByCreatedAtDesc(me.id()).size();
            return "Sentinel has " + String.format(Locale.US, "%,d", recs) + " crime records and " + model
                    + ". You've sent " + mine + " report" + (mine == 1 ? "" : "s") + ".";
        }
        long open = cases.countByStatusIn(CaseService.openStatuses());
        long all = cases.count();
        return "Crime records: " + String.format(Locale.US, "%,d", recs) + " (" + model + ")"
                + "\nCitizen reports: " + reports.count() + " in total, " + reports.countByStatus(ReportStatus.SUBMITTED) + " waiting for review"
                + "\nCases: " + open + " open, " + (all - open) + " closed"
                + "\nOfficers: " + users.countByRole(Role.OFFICER) + ", citizens: " + users.countByRole(Role.CITIZEN)
                + "\nAnalytics has the charts.";
    }

    private String nearestStation(Double lat, Double lon) {
        List<Station> all = stations.findAll();
        if (all.isEmpty()) return "No stations are set up yet.";
        if (lat == null || lon == null) {
            StringBuilder sb = new StringBuilder("Sentinel's stations:");
            for (Station s : all) sb.append("\n• ").append(s.name).append(" (").append(s.address).append(')');
            return sb.toString();
        }
        Station best = all.stream().min(Comparator.comparingDouble(s -> GeoUtil.haversineKm(lat, lon, s.latitude, s.longitude))).get();
        double km = GeoUtil.haversineKm(lat, lon, best.latitude, best.longitude);
        return "The nearest station is " + best.name + " (" + best.address + "), "
                + String.format(Locale.US, "%.1f", km) + " km away. It reviews reports from this area.";
    }

    private String whoAmI(AuthUser me) {
        AppUser u = users.findById(me.id()).orElse(null);
        if (u == null) return "You're signed in as " + me.fullName() + ".";
        return "You're signed in as " + u.fullName + " (" + roleName(u.role) + ")"
                + (u.station != null ? ", " + u.station.name : "")
                + (u.badgeNumber != null ? ", badge " + u.badgeNumber : "")
                + ". Email: " + u.email + ".";
    }

    // ------------------------------------------------------------------ helpers

    private List<String> followUps(Role role, String intent) {
        List<String> out = new ArrayList<>();
        for (String s : defaults(role)) if (!s.equals(LABELS.get(intent)) && out.size() < 3) out.add(s);
        return out;
    }

    static List<String> defaults(Role role) {
        return switch (role) {
            case CITIZEN -> List.of("Status of my report", "Is it safe here now?", "Safest time today",
                    "How do I report a crime?", "Safety tips at night");
            case OFFICER -> List.of("My cases", "Where should we patrol now?", "How do I update a case?",
                    "What is the crime-series check?");
            case SUPERVISOR -> List.of("Pending reports", "My cases", "Where should we patrol now?",
                    "How do I assign an officer?");
            case HEAD -> List.of("Give me the stats", "Pending reports", "How accurate is the model?",
                    "How do I retrain the model?");
            case ADMIN -> List.of("How do officers get accounts?", "Give me the stats", "Who can see my data?");
        };
    }

    private static void addLabel(List<String> out, String intent) {
        String l = intent == null ? null : LABELS.get(intent);
        if (l != null && !out.contains(l)) out.add(l);
    }

    private static String caseStatus(CaseStatus s) {
        return switch (s) {
            case OPEN -> "open";
            case ASSIGNED -> "assigned";
            case IN_PROGRESS -> "in progress";
            case CLOSED_SOLVED -> "closed (solved)";
            case CLOSED_UNSOLVED -> "closed (unsolved)";
        };
    }

    private static String roleName(Role r) {
        return switch (r) {
            case CITIZEN -> "citizen";
            case OFFICER -> "investigating officer";
            case SUPERVISOR -> "station supervisor";
            case HEAD -> "department head";
            case ADMIN -> "administrator";
        };
    }

    private static String hour(int h) {
        int x = h % 12 == 0 ? 12 : h % 12;
        return x + (h < 12 ? " AM" : " PM");
    }

    static String firstName(String full) {
        if (full == null || full.isBlank()) return "there";
        String[] parts = full.trim().split("\\s+");
        // skip titles such as "Det." or "Insp."
        for (String p : parts) if (!p.endsWith(".")) return p;
        return parts[parts.length - 1];
    }
}
