package com.sentinel.backend.web;

import jakarta.validation.constraints.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** Everything the API sends and receives. Entities are never exposed directly. */
public final class Dtos {
    private Dtos() {}

    // ---------------------------------------------------------------- auth
    public record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {}

    public record RegisterRequest(@NotBlank @Size(max = 80) String fullName,
                                  @NotBlank @Email String email,
                                  @NotBlank @Size(min = 8, max = 72) String password,
                                  @Size(max = 30) String phone) {}

    public record UserDto(Long id, String fullName, String email, String role, String badgeNumber,
                          String phone, Long stationId, String stationName, boolean active, LocalDateTime createdAt,
                          boolean mustChangePassword) {}

    public record ChangePasswordRequest(@NotBlank String currentPassword,
                                        @NotBlank @Size(min = 8, max = 72) String newPassword) {}

    public record ResetPasswordRequest(@NotBlank @Size(min = 8, max = 72) String newPassword) {}

    public record AuthResponse(String token, UserDto user) {}

    // ------------------------------------------------------------- stations
    public record StationDto(Long id, String name, String code, String address, double latitude, double longitude) {}

    public record CreateStationRequest(@NotBlank String name, @NotBlank @Size(max = 20) String code, String address,
                                       @DecimalMin("-90") @DecimalMax("90") double latitude,
                                       @DecimalMin("-180") @DecimalMax("180") double longitude) {}

    // -------------------------------------------------------------- reports
    public record CreateReportRequest(@NotBlank String category,
                                      @NotBlank @Size(min = 10, max = 2000) String description,
                                      @DecimalMin("-90") @DecimalMax("90") double latitude,
                                      @DecimalMin("-180") @DecimalMax("180") double longitude,
                                      @Size(max = 255) String address,
                                      LocalDateTime occurredAt,
                                      boolean anonymous) {}

    public record ReviewRequest(@Size(max = 1000) String note) {}

    public record ReportDto(Long id, String category, String description, double latitude, double longitude,
                            String address, LocalDateTime occurredAt, LocalDateTime createdAt, String status,
                            String reporterName, String reporterPhone, boolean anonymous,
                            Long stationId, String stationName, String reviewNote, Long caseId,
                            Double riskPercentile, String riskLevel) {}

    // ---------------------------------------------------------------- cases
    public record CaseDto(Long id, String caseNumber, String title, String category, String description,
                          double latitude, double longitude, LocalDateTime occurredAt, String priority,
                          String status, Long stationId, String stationName, Long officerId, String officerName,
                          String officerBadge, Integer zoneIndex, Double riskPercentile, String reporterName,
                          LocalDateTime createdAt, LocalDateTime updatedAt, LocalDateTime closedAt) {}

    public record AssignRequest(@NotNull Long officerId) {}

    public record StatusRequest(@NotBlank String status, @Size(max = 2000) String note) {}

    public record NoteRequest(@NotBlank @Size(max = 2000) String text) {}

    public record NoteDto(Long id, String authorName, String authorRole, String text, LocalDateTime createdAt) {}

    public record SimilarCrime(String source, String reference, String category, String description,
                               LocalDateTime occurredAt, double distanceMeters, double daysApart, double similarity) {}

    public record SimilarResult(List<SimilarCrime> matches, boolean possibleSeries, String summary) {}

    // ------------------------------------------------------- hotspots / risk
    public record NameCount(String name, long count) {}

    public record HotspotDto(int zoneIndex, double latitude, double longitude, double radiusMeters, int crimeCount,
                             double densityPerKm2, double densityPercentile, String riskLevel, String topCategory,
                             int peakHour, int peakDay, double arrestRate, List<NameCount> categories,
                             double nowPercentile, String nowLevel, double expectedNext3h) {}

    public record HotspotMap(int modelVersion, LocalDateTime trainedAt, LocalDateTime cityTime, List<HotspotDto> zones) {}

    public record RiskNow(boolean covered, Integer zoneIndex, double distanceMeters, boolean insideZone,
                          double percentile, String level, double expectedNext3h, String topCategory,
                          int peakHour, List<NameCount> topCategories, int[] hourlyProfile,
                          LocalDateTime cityTime, String advice) {}

    public record PatrolStop(int order, int zoneIndex, double latitude, double longitude, double radiusMeters,
                             double expectedIncidents, String topCategory, String level, String arriveAt,
                             double legKm) {}

    public record PatrolPlanDto(Long stationId, String stationName, double stationLat, double stationLon,
                                int day, int startHour, int hours, List<PatrolStop> stops, double totalKm,
                                double expectedCovered, double expectedTotal, double coveragePct, String summary) {}

    // ------------------------------------------------------------ analytics
    public record ModelSummary(int version, int k, double silhouette, int trainedRecords, double weeksOfData,
                               LocalDateTime dataFrom, LocalDateTime dataTo, LocalDateTime trainedAt,
                               String trainedBy, long trainingMillis, double forecastMae, double baselineMae,
                               double improvementPct, int testCrimes, Map<String, Double> kScores,
                               Map<String, Double> kInertia) {}

    public record StationStat(Long stationId, String name, long openCases, long closedCases, long officers,
                              long pendingReports) {}

    public record Overview(long crimeRecords, long reportsTotal, long reportsPending, long casesOpen,
                           long casesClosed, long officers, long citizens, List<NameCount> byCategory,
                           long[] byHour, long[] byDayOfWeek, List<NameCount> byMonth,
                           List<StationStat> stations, ModelSummary model) {}

    // ----------------------------------------------------------------- chat
    public record ChatRequest(@NotBlank @Size(max = 500) String message, Double latitude, Double longitude) {}

    public record ChatReply(String reply, String intent, double confidence, List<String> suggestions) {}

    public record ChatInfo(int intents, int examples, int features, double heldOutAccuracy, double macroF1,
                           int testQuestions, LocalDateTime trainedAt, long trainingMillis) {}

    // -------------------------------------------------------- notifications
    public record NotificationDto(Long id, String type, String title, String body, String refType, Long refId,
                                  Double latitude, Double longitude, boolean read, LocalDateTime createdAt) {}

    public record UnreadCount(long count) {}

    // --------------------------------------------------------------- photos
    public record PhotoDto(Long id, String source, String uploadedBy, String uploaderRole, String caption,
                           String contentType, long sizeBytes, LocalDateTime createdAt) {}

    // ------------------------------------------------------------------ SOS
    public record SosRequest(@DecimalMin("-90") @DecimalMax("90") double latitude,
                             @DecimalMin("-180") @DecimalMax("180") double longitude,
                             Double accuracyMeters) {}

    public record SosResponse(Long id, String stationName, String stationAddress, double distanceKm,
                              boolean inArea, int alerted, String message) {}

    // ---------------------------------------------------------------- admin
    public record CreateUserRequest(@NotBlank @Size(max = 80) String fullName,
                                    @NotBlank @Email String email,
                                    @NotBlank @Size(min = 8, max = 72) String password,
                                    @NotBlank String role,
                                    Long stationId,
                                    @Size(max = 20) String badgeNumber,
                                    @Size(max = 30) String phone) {}

    public record ActiveRequest(boolean active) {}
}
