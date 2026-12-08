package com.sentinel.backend.service;

import com.sentinel.backend.config.ApiException;
import com.sentinel.backend.config.AuthUser;
import com.sentinel.backend.domain.*;
import com.sentinel.backend.ml.GeoUtil;
import com.sentinel.backend.repo.CaseNoteRepository;
import com.sentinel.backend.repo.CaseRepository;
import com.sentinel.backend.repo.CrimeRecordRepository;
import com.sentinel.backend.repo.UserRepository;
import com.sentinel.backend.web.Dtos.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.Year;
import java.util.*;

@Service
public class CaseService {
    private static final EnumSet<CaseStatus> OPEN = EnumSet.of(CaseStatus.OPEN, CaseStatus.ASSIGNED, CaseStatus.IN_PROGRESS);
    private static final double SERIES_RADIUS_KM = 1.0;
    private static final int SERIES_DAYS = 45;

    private final CaseRepository cases;
    private final CaseNoteRepository notes;
    private final UserRepository users;
    private final CrimeRecordRepository records;
    private final ModelService models;
    private final NotificationService notify;

    public CaseService(CaseRepository cases, CaseNoteRepository notes, UserRepository users,
                       CrimeRecordRepository records, ModelService models, NotificationService notify) {
        this.notify = notify;
        this.cases = cases;
        this.notes = notes;
        this.users = users;
        this.records = records;
        this.models = models;
    }

    /** Opens a case from a verified report. Priority comes from the forecast risk and the crime's severity. */
    @Transactional
    public InvestigationCase openFromReport(CrimeReport r, AppUser by) {
        InvestigationCase c = new InvestigationCase();
        c.report = r;
        c.category = r.category;
        c.title = pretty(r.category) + (r.address != null && !r.address.isBlank() ? " at " + r.address : " reported by citizen");
        c.description = r.description;
        c.latitude = r.latitude;
        c.longitude = r.longitude;
        c.occurredAt = r.occurredAt;
        c.station = r.station;

        Priority p = Priority.MEDIUM;
        if (models.snapshot().isPresent()) {
            ModelService.Risk risk = models.riskAt(r.latitude, r.longitude, r.occurredAt);
            if (risk.zone() != null) {
                c.zoneIndex = risk.zone().zoneIndex;
                c.riskPercentile = risk.percentile();
                p = risk.percentile() >= 85 ? Priority.HIGH : risk.percentile() >= 60 ? Priority.MEDIUM : Priority.LOW;
            }
        }
        if (CrimeCategories.SEVERE.contains(r.category)) p = p.bump();
        c.priority = p;
        cases.save(c);
        c.caseNumber = String.format("SN-%d-%06d", Year.now().getValue(), c.id);
        addSystemNote(c, by, "Case opened from citizen report #" + r.id + ". Priority " + p
                + (c.riskPercentile != null ? " (forecast risk " + Math.round(c.riskPercentile) + "th percentile)." : "."));
        return c;
    }

    @Transactional(readOnly = true)
    public List<CaseDto> list(AuthUser me, String status) {
        List<InvestigationCase> list = switch (me.role()) {
            case HEAD, ADMIN -> cases.findAllByOrderByUpdatedAtDesc();
            case SUPERVISOR -> cases.findByStationIdOrderByUpdatedAtDesc(me.stationId());
            case OFFICER -> cases.findByAssignedOfficerIdOrderByUpdatedAtDesc(me.id());
            default -> throw ApiException.forbidden("Citizens can follow their reports under My reports");
        };
        return list.stream()
                .filter(c -> status == null || status.isBlank() || matches(c.status, status))
                .map(Mapper::caseDto).toList();
    }

    private static boolean matches(CaseStatus s, String filter) {
        if ("ACTIVE".equalsIgnoreCase(filter)) return OPEN.contains(s);
        if ("CLOSED".equalsIgnoreCase(filter)) return s.isClosed();
        return s.name().equalsIgnoreCase(filter);
    }

    @Transactional(readOnly = true)
    public CaseDto get(AuthUser me, Long id) {
        InvestigationCase c = find(id);
        Access.requireView(me, c);
        return Mapper.caseDto(c);
    }

    @Transactional
    public CaseDto assign(AuthUser me, Long id, Long officerId) {
        InvestigationCase c = find(id);
        Access.requireManage(me, c);
        if (c.status.isClosed()) throw ApiException.badRequest("This case is closed");
        AppUser officer = users.findById(officerId).orElseThrow(() -> ApiException.notFound("Officer"));
        if (officer.role != Role.OFFICER || !officer.active) throw ApiException.badRequest("That account is not an active officer");
        if (me.is(Role.SUPERVISOR) && (officer.station == null || !officer.station.id.equals(me.stationId()))) {
            throw ApiException.badRequest("You can only assign officers from your own station");
        }
        c.assignedOfficer = officer;
        c.status = CaseStatus.ASSIGNED;
        c.updatedAt = LocalDateTime.now();
        addSystemNote(c, users.findById(me.id()).orElseThrow(), "Assigned to " + officer.fullName
                + (officer.badgeNumber != null ? " (" + officer.badgeNumber + ")" : "") + ".");
        notify.caseAssigned(c, officer);
        return Mapper.caseDto(c);
    }

    @Transactional
    public CaseDto updateStatus(AuthUser me, Long id, String statusName, String note) {
        InvestigationCase c = find(id);
        Access.requireView(me, c);
        CaseStatus next;
        try {
            next = CaseStatus.valueOf(statusName.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("Unknown status " + statusName);
        }
        if (me.is(Role.OFFICER) && (next == CaseStatus.OPEN || next == CaseStatus.ASSIGNED)) {
            throw ApiException.forbidden("Only a supervisor can reopen or reassign a case");
        }
        CaseStatus prev = c.status;
        c.status = next;
        c.updatedAt = LocalDateTime.now();
        c.closedAt = next.isClosed() ? LocalDateTime.now() : null;
        String text = "Status " + prev + " → " + next + (note != null && !note.isBlank() ? ": " + note.trim() : ".");
        addSystemNote(c, users.findById(me.id()).orElseThrow(), text);
        notify.caseStatusChanged(c, me, prev);
        return Mapper.caseDto(c);
    }

    @Transactional(readOnly = true)
    public List<NoteDto> notes(AuthUser me, Long id) {
        InvestigationCase c = find(id);
        Access.requireView(me, c);
        return notes.findByInvestigationCaseIdOrderByCreatedAtAsc(id).stream().map(Mapper::note).toList();
    }

    @Transactional
    public NoteDto addNote(AuthUser me, Long id, String text) {
        InvestigationCase c = find(id);
        Access.requireView(me, c);
        c.updatedAt = LocalDateTime.now();
        notify.noteAdded(c, me);
        return Mapper.note(addSystemNote(c, users.findById(me.id()).orElseThrow(), text.trim()));
    }

    /**
     * Crime-series detection: past crimes of the same type within 1 km and 45 days, ranked by a
     * similarity score (closer in space and time = more similar), plus other open cases in the same zone.
     * Three or more strong matches flag a possible series.
     */
    @Transactional(readOnly = true)
    public SimilarResult similar(AuthUser me, Long id) {
        InvestigationCase c = find(id);
        Access.requireView(me, c);
        LocalDateTime when = c.occurredAt != null ? c.occurredAt : c.createdAt;
        double dLat = SERIES_RADIUS_KM / 110.574;
        double dLon = SERIES_RADIUS_KM / (111.320 * Math.cos(Math.toRadians(c.latitude)));
        List<CrimeRecord> nearby = records.findNearby(c.category, c.latitude - dLat, c.latitude + dLat,
                c.longitude - dLon, c.longitude + dLon, when.minusDays(SERIES_DAYS), when.plusDays(SERIES_DAYS));

        List<SimilarCrime> out = new ArrayList<>();
        for (CrimeRecord r : nearby) {
            if (c.report != null && ("RPT-" + c.report.id).equals(r.externalId)) continue; // the case itself
            double km = GeoUtil.haversineKm(c.latitude, c.longitude, r.latitude, r.longitude);
            if (km > SERIES_RADIUS_KM) continue;
            double days = Math.abs(Duration.between(when, r.occurredAt).toHours()) / 24.0;
            double hourGap = Math.abs(when.getHour() - r.occurredAt.getHour());
            hourGap = Math.min(hourGap, 24 - hourGap);
            double sim = 0.45 * (1 - km / SERIES_RADIUS_KM) + 0.40 * (1 - days / SERIES_DAYS) + 0.15 * (1 - hourGap / 12.0);
            out.add(new SimilarCrime(r.source == RecordSource.OPEN_DATA ? "Historical record" : "Verified report",
                    r.externalId, r.primaryType, r.description, r.occurredAt,
                    Math.round(km * 1000), Math.round(days * 10) / 10.0, Math.round(sim * 100) / 100.0));
        }
        if (c.zoneIndex != null) {
            for (InvestigationCase o : cases.findByZoneIndexAndStatusIn(c.zoneIndex, OPEN)) {
                if (o.id.equals(c.id) || !o.category.equals(c.category)) continue;
                double km = GeoUtil.haversineKm(c.latitude, c.longitude, o.latitude, o.longitude);
                LocalDateTime ow = o.occurredAt != null ? o.occurredAt : o.createdAt;
                double days = Math.abs(Duration.between(when, ow).toHours()) / 24.0;
                double sim = Math.max(0, 0.5 * (1 - Math.min(km, 3) / 3) + 0.5 * (1 - Math.min(days, 90) / 90));
                out.add(new SimilarCrime("Open case", o.caseNumber, o.category, o.title, ow,
                        Math.round(km * 1000), Math.round(days * 10) / 10.0, Math.round(sim * 100) / 100.0));
            }
        }
        out.sort(Comparator.comparingDouble(SimilarCrime::similarity).reversed());
        List<SimilarCrime> top = out.size() > 15 ? out.subList(0, 15) : out;
        long strong = top.stream().filter(s -> s.similarity() >= 0.6).count();
        boolean series = strong >= 3;
        String summary = out.isEmpty()
                ? "No similar " + pretty(c.category).toLowerCase() + " incidents within 1 km and 45 days."
                : out.size() + " similar incident(s) found; " + strong + " strong match(es)."
                  + (series ? " Possible crime series: review them together." : "");
        return new SimilarResult(new ArrayList<>(top), series, summary);
    }

    private InvestigationCase find(Long id) {
        return cases.findById(id).orElseThrow(() -> ApiException.notFound("Case"));
    }

    private CaseNote addSystemNote(InvestigationCase c, AppUser author, String text) {
        CaseNote n = new CaseNote();
        n.investigationCase = c;
        n.author = author;
        n.text = text;
        return notes.save(n);
    }

    static String pretty(String category) {
        if (category == null || category.isBlank()) return "Incident";
        String s = category.toLowerCase(Locale.ROOT);
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    static Set<CaseStatus> openStatuses() { return OPEN; }
}
