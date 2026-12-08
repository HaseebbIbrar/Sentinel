package com.sentinel.backend.service;

import com.sentinel.backend.domain.*;
import com.sentinel.backend.web.Dtos.*;

/** Entity → DTO conversions in one place. */
public final class Mapper {
    private Mapper() {}

    public static UserDto user(AppUser u) {
        return new UserDto(u.id, u.fullName, u.email, u.role.name(), u.badgeNumber, u.phone,
                u.station != null ? u.station.id : null, u.station != null ? u.station.name : null,
                u.active, u.createdAt, u.mustChangePassword);
    }

    public static StationDto station(Station s) {
        return new StationDto(s.id, s.name, s.code, s.address, s.latitude, s.longitude);
    }

    /** @param revealReporter false hides the reporter's identity (anonymous report seen by staff). */
    public static ReportDto report(CrimeReport r, boolean revealReporter, Double riskPercentile, String riskLevel) {
        boolean hide = r.anonymous && !revealReporter;
        return new ReportDto(r.id, r.category, r.description, r.latitude, r.longitude, r.address, r.occurredAt,
                r.createdAt, r.status.name(),
                hide ? "Anonymous" : r.reporter.fullName,
                hide ? null : r.reporter.phone,
                r.anonymous,
                r.station != null ? r.station.id : null, r.station != null ? r.station.name : null,
                r.reviewNote, r.caseId, riskPercentile, riskLevel);
    }

    public static CaseDto caseDto(InvestigationCase c) {
        String reporter = null;
        if (c.report != null) reporter = c.report.anonymous ? "Anonymous" : c.report.reporter.fullName;
        AppUser o = c.assignedOfficer;
        return new CaseDto(c.id, c.caseNumber, c.title, c.category, c.description, c.latitude, c.longitude,
                c.occurredAt, c.priority.name(), c.status.name(),
                c.station != null ? c.station.id : null, c.station != null ? c.station.name : null,
                o != null ? o.id : null, o != null ? o.fullName : null, o != null ? o.badgeNumber : null,
                c.zoneIndex, c.riskPercentile, reporter, c.createdAt, c.updatedAt, c.closedAt);
    }

    public static NotificationDto notification(Notification n) {
        return new NotificationDto(n.id, n.type, n.title, n.body, n.refType, n.refId, n.latitude, n.longitude,
                n.read, n.createdAt);
    }

    public static NoteDto note(CaseNote n) {
        return new NoteDto(n.id, n.author.fullName, n.author.role.name(), n.text, n.createdAt);
    }
}
