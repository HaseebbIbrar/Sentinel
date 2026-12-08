package com.sentinel.backend.service;

import com.sentinel.backend.config.ApiException;
import com.sentinel.backend.config.AuthUser;
import com.sentinel.backend.domain.*;
import com.sentinel.backend.ml.GeoUtil;
import com.sentinel.backend.repo.CrimeRecordRepository;
import com.sentinel.backend.repo.CrimeReportRepository;
import com.sentinel.backend.repo.StationRepository;
import com.sentinel.backend.repo.UserRepository;
import com.sentinel.backend.web.Dtos.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Service
public class ReportService {
    private final CrimeReportRepository reports;
    private final StationRepository stations;
    private final UserRepository users;
    private final CrimeRecordRepository records;
    private final CaseService caseService;
    private final ModelService models;
    private final NotificationService notify;

    public ReportService(CrimeReportRepository reports, StationRepository stations, UserRepository users,
                         CrimeRecordRepository records, CaseService caseService, ModelService models,
                         NotificationService notify) {
        this.notify = notify;
        this.reports = reports;
        this.stations = stations;
        this.users = users;
        this.records = records;
        this.caseService = caseService;
        this.models = models;
    }

    @Transactional
    public ReportDto create(AuthUser me, CreateReportRequest req) {
        String category = req.category().trim().toUpperCase(Locale.ROOT);
        if (!CrimeCategories.REPORTABLE.contains(category)) throw ApiException.badRequest("Unknown category " + req.category());
        LocalDateTime when = req.occurredAt() != null ? req.occurredAt() : models.cityNow();
        // The reporter's phone sends its local time, which can be up to 14 h ahead of UTC.
        if (when.isAfter(LocalDateTime.now(java.time.ZoneOffset.UTC).plusHours(14).plusMinutes(10))) {
            throw ApiException.badRequest("The time can't be in the future");
        }

        CrimeReport r = new CrimeReport();
        r.reporter = users.findById(me.id()).orElseThrow();
        r.anonymous = req.anonymous();
        r.category = category;
        r.description = req.description().trim();
        r.latitude = req.latitude();
        r.longitude = req.longitude();
        r.address = req.address();
        r.occurredAt = when;
        r.station = stations.findAll().stream()
                .min(Comparator.comparingDouble(s -> GeoUtil.haversineKm(s.latitude, s.longitude, r.latitude, r.longitude)))
                .orElse(null);
        reports.save(r);
        notify.reportSubmitted(r);
        return dto(r, true);
    }

    @Transactional(readOnly = true)
    public List<ReportDto> mine(AuthUser me) {
        return reports.findByReporterIdOrderByCreatedAtDesc(me.id()).stream().map(r -> dto(r, true)).toList();
    }

    /** Reports waiting for review: a supervisor sees their station's, the head sees all. */
    @Transactional(readOnly = true)
    public List<ReportDto> queue(AuthUser me) {
        List<CrimeReport> list = me.is(Role.SUPERVISOR)
                ? reports.findByStatusAndStationIdOrderByCreatedAtAsc(ReportStatus.SUBMITTED, me.stationId())
                : reports.findByStatusOrderByCreatedAtAsc(ReportStatus.SUBMITTED);
        return list.stream().map(r -> dto(r, false)).toList();
    }

    @Transactional(readOnly = true)
    public ReportDto get(AuthUser me, Long id) {
        CrimeReport r = find(id);
        boolean own = r.reporter.id.equals(me.id());
        if (!own && me.is(Role.CITIZEN)) throw ApiException.forbidden("Not your report");
        if (!own && me.is(Role.SUPERVISOR) && (r.station == null || !r.station.id.equals(me.stationId()))) {
            throw ApiException.forbidden("This report belongs to another station");
        }
        return dto(r, own);
    }

    /** Verify: the report becomes an investigation case AND a training record for the next model run. */
    @Transactional
    public ReportDto verify(AuthUser me, Long id, String note) {
        CrimeReport r = reviewable(me, id);
        AppUser reviewer = users.findById(me.id()).orElseThrow();
        r.status = ReportStatus.VERIFIED;
        r.reviewNote = note;
        r.reviewedBy = reviewer;
        r.reviewedAt = LocalDateTime.now();

        CrimeRecord rec = new CrimeRecord();
        rec.externalId = "RPT-" + r.id;
        rec.source = RecordSource.VERIFIED_REPORT;
        rec.primaryType = r.category;
        rec.description = r.description.length() > 255 ? r.description.substring(0, 255) : r.description;
        rec.locationDescription = r.address;
        rec.occurredAt = r.occurredAt;
        rec.latitude = r.latitude;
        rec.longitude = r.longitude;
        records.save(rec);

        InvestigationCase c = caseService.openFromReport(r, reviewer);
        r.caseId = c.id;
        notify.reportVerified(r, c);
        return dto(r, false);
    }

    @Transactional
    public ReportDto reject(AuthUser me, Long id, String note) {
        CrimeReport r = reviewable(me, id);
        if (note == null || note.isBlank()) throw ApiException.badRequest("Give the citizen a reason for rejecting");
        r.status = ReportStatus.REJECTED;
        r.reviewNote = note.trim();
        r.reviewedBy = users.findById(me.id()).orElseThrow();
        r.reviewedAt = LocalDateTime.now();
        notify.reportRejected(r);
        return dto(r, false);
    }

    private CrimeReport reviewable(AuthUser me, Long id) {
        CrimeReport r = find(id);
        if (r.status != ReportStatus.SUBMITTED) throw ApiException.badRequest("This report was already reviewed");
        if (me.is(Role.SUPERVISOR) && (r.station == null || !r.station.id.equals(me.stationId()))) {
            throw ApiException.forbidden("This report belongs to another station");
        }
        return r;
    }

    private CrimeReport find(Long id) {
        return reports.findById(id).orElseThrow(() -> ApiException.notFound("Report"));
    }

    private ReportDto dto(CrimeReport r, boolean revealReporter) {
        Double pct = null;
        String level = null;
        if (models.snapshot().isPresent()) {
            ModelService.Risk risk = models.riskAt(r.latitude, r.longitude, r.occurredAt);
            if (risk.zone() != null) {
                pct = risk.percentile();
                level = risk.level();
            }
        }
        return Mapper.report(r, revealReporter, pct, level);
    }
}
