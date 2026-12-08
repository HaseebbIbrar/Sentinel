package com.sentinel.app.data;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** JSON shapes exchanged with the backend (mirrors backend web/Dtos.java). Times are ISO strings. */
public final class Models {
    private Models() {}

    // ---- auth
    public static class LoginRequest {
        public String email, password;
        public LoginRequest(String email, String password) { this.email = email; this.password = password; }
    }

    public static class RegisterRequest {
        public String fullName, email, password, phone;
        public RegisterRequest(String fullName, String email, String password, String phone) {
            this.fullName = fullName; this.email = email; this.password = password; this.phone = phone;
        }
    }

    public static class User {
        public Long id, stationId;
        public String fullName, email, role, badgeNumber, phone, stationName, createdAt;
        public boolean active;
        public boolean mustChangePassword;
    }

    public static class AuthResponse {
        public String token;
        public User user;
    }

    // ---- stations
    public static class Station {
        public Long id;
        public String name, code, address;
        public double latitude, longitude;
        @Override public String toString() { return name; }
    }

    // ---- reports
    public static class CreateReport {
        public String category, description, address, occurredAt;
        public double latitude, longitude;
        public boolean anonymous;
    }

    public static class Review {
        public String note;
        public Review(String note) { this.note = note; }
    }

    public static class Report {
        public Long id, stationId, caseId;
        public String category, description, address, occurredAt, createdAt, status, reporterName, reporterPhone,
                stationName, reviewNote, riskLevel;
        public double latitude, longitude;
        public boolean anonymous;
        public Double riskPercentile;
    }

    // ---- cases
    public static class Case {
        public Long id, stationId, officerId;
        public String caseNumber, title, category, description, occurredAt, priority, status, stationName,
                officerName, officerBadge, reporterName, createdAt, updatedAt, closedAt;
        public double latitude, longitude;
        public Integer zoneIndex;
        public Double riskPercentile;
    }

    public static class Assign {
        public Long officerId;
        public Assign(Long officerId) { this.officerId = officerId; }
    }

    public static class StatusChange {
        public String status, note;
        public StatusChange(String status, String note) { this.status = status; this.note = note; }
    }

    public static class NoteRequest {
        public String text;
        public NoteRequest(String text) { this.text = text; }
    }

    public static class Note {
        public Long id;
        public String authorName, authorRole, text, createdAt;
    }

    public static class SimilarCrime {
        public String source, reference, category, description, occurredAt;
        public double distanceMeters, daysApart, similarity;
    }

    public static class SimilarResult {
        public List<SimilarCrime> matches = new ArrayList<>();
        public boolean possibleSeries;
        public String summary;
    }

    // ---- hotspots / risk / patrol
    public static class NameCount {
        public String name;
        public long count;
    }

    public static class Hotspot {
        public int zoneIndex, crimeCount, peakHour, peakDay;
        public double latitude, longitude, radiusMeters, densityPerKm2, densityPercentile, arrestRate,
                nowPercentile, expectedNext3h;
        public String riskLevel, topCategory, nowLevel;
        public List<NameCount> categories = new ArrayList<>();
    }

    public static class HotspotMap {
        public int modelVersion;
        public String trainedAt, cityTime;
        public List<Hotspot> zones = new ArrayList<>();
    }

    public static class RiskNow {
        public boolean covered, insideZone;
        public Integer zoneIndex;
        public double distanceMeters, percentile, expectedNext3h;
        public String level, topCategory, cityTime, advice;
        public int peakHour;
        public List<NameCount> topCategories = new ArrayList<>();
        public int[] hourlyProfile = new int[24];
    }

    public static class PatrolStop {
        public int order, zoneIndex;
        public double latitude, longitude, radiusMeters, expectedIncidents, legKm;
        public String topCategory, level, arriveAt;
    }

    public static class PatrolPlan {
        public Long stationId;
        public String stationName, summary;
        public double stationLat, stationLon, totalKm, expectedCovered, expectedTotal, coveragePct;
        public int day, startHour, hours;
        public List<PatrolStop> stops = new ArrayList<>();
    }

    // ---- analytics
    public static class ModelSummary {
        public int version, k, trainedRecords, testCrimes;
        public double silhouette, weeksOfData, forecastMae, baselineMae, improvementPct;
        public String dataFrom, dataTo, trainedAt, trainedBy;
        public long trainingMillis;
        public Map<String, Double> kScores;   // silhouette per k tried
        public Map<String, Double> kInertia;  // K-means inertia per k (elbow curve)
    }

    public static class StationStat {
        public Long stationId;
        public String name;
        public long openCases, closedCases, officers, pendingReports;
    }

    public static class Overview {
        public long crimeRecords, reportsTotal, reportsPending, casesOpen, casesClosed, officers, citizens;
        public List<NameCount> byCategory = new ArrayList<>();
        public long[] byHour = new long[24];
        public long[] byDayOfWeek = new long[7];
        public List<NameCount> byMonth = new ArrayList<>();
        public List<StationStat> stations = new ArrayList<>();
        public ModelSummary model;
    }

    // ---- admin
    public static class CreateUser {
        public String fullName, email, password, role, badgeNumber, phone;
        public Long stationId;
    }

    public static class Active {
        public boolean active;
        public Active(boolean active) { this.active = active; }
    }

    // ---------------------------------------------------------------- support chat
    public static class ChatRequest {
        public String message;
        public Double latitude, longitude;
        public ChatRequest(String message, Double latitude, Double longitude) {
            this.message = message;
            this.latitude = latitude;
            this.longitude = longitude;
        }
    }

    public static class ChatReply {
        public String reply, intent;
        public double confidence;
        public List<String> suggestions;
    }

    public static class ChatInfo {
        public int intents, examples, features, testQuestions;
        public double heldOutAccuracy, macroF1;
    }

    // ------------------------------------------------------- notifications
    public static class Notification {
        public long id;
        public String type, title, body, refType, createdAt;
        public Long refId;
        public Double latitude, longitude;
        public boolean read;
    }

    public static class UnreadCount { public long count; }

    // -------------------------------------------------------------- photos
    public static class Photo {
        public long id, sizeBytes;
        public String source, uploadedBy, uploaderRole, caption, contentType, createdAt;
    }

    // ----------------------------------------------------------------- SOS
    public static class SosRequest {
        public double latitude, longitude;
        public Double accuracyMeters;
        public SosRequest(double latitude, double longitude, Double accuracyMeters) {
            this.latitude = latitude;
            this.longitude = longitude;
            this.accuracyMeters = accuracyMeters;
        }
    }

    public static class SosResponse {
        public long id;
        public String stationName, stationAddress, message;
        public double distanceKm;
        public boolean inArea;
        public int alerted;
    }

    // ----------------------------------------------------------- passwords
    public static class ChangePassword {
        public String currentPassword, newPassword;
        public ChangePassword(String currentPassword, String newPassword) {
            this.currentPassword = currentPassword;
            this.newPassword = newPassword;
        }
    }

    public static class ResetPassword {
        public String newPassword;
        public ResetPassword(String newPassword) { this.newPassword = newPassword; }
    }
}
