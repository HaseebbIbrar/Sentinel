package com.sentinel.backend.service;

import com.sentinel.backend.config.ApiException;
import com.sentinel.backend.config.AuthUser;
import com.sentinel.backend.domain.*;
import com.sentinel.backend.repo.*;
import com.sentinel.backend.web.Dtos.NotificationDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

/** In-app notifications: who hears about what, and the bell's unread count. */
@Service
public class NotificationService {
    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notifications;
    private final UserRepository users;
    private final CrimeReportRepository reports;
    private final CaseRepository cases;

    public NotificationService(NotificationRepository notifications, UserRepository users,
                               CrimeReportRepository reports, CaseRepository cases) {
        this.notifications = notifications;
        this.users = users;
        this.reports = reports;
        this.cases = cases;
    }

    // ------------------------------------------------------------------ sending

    public Notification send(AppUser to, String type, String title, String body, String refType, Long refId) {
        if (to == null) return null;
        Notification n = new Notification();
        n.user = to;
        n.type = type;
        n.title = title;
        n.body = body;
        n.refType = refType;
        n.refId = refId;
        return notifications.save(n);
    }

    public void sendAll(Collection<AppUser> to, String type, String title, String body, String refType, Long refId) {
        Set<Long> seen = new HashSet<>();
        for (AppUser u : to) if (u != null && seen.add(u.id)) send(u, type, title, body, refType, refId);
    }

    public List<AppUser> supervisorsOf(Station s) {
        return s == null ? List.of() : users.findByRoleAndStationIdAndActiveTrueOrderByFullName(Role.SUPERVISOR, s.id);
    }

    public List<AppUser> officersOf(Station s) {
        return s == null ? List.of() : users.findByRoleAndStationIdAndActiveTrueOrderByFullName(Role.OFFICER, s.id);
    }

    public List<AppUser> heads() { return users.findByRoleAndActiveTrue(Role.HEAD); }

    // ----------------------------------------------------------------- events

    public void reportSubmitted(CrimeReport r) {
        sendAll(supervisorsOf(r.station), "REPORT", "New citizen report",
                "#" + r.id + " " + CaseService.pretty(r.category) + (r.address != null && !r.address.isBlank() ? " near " + r.address : "")
                        + " is waiting for your review.", "REPORT", r.id);
    }

    public void reportVerified(CrimeReport r, InvestigationCase c) {
        send(r.reporter, "REPORT", "Report verified",
                "Your report #" + r.id + " (" + CaseService.pretty(r.category) + ") was verified. Case " + c.caseNumber
                        + " has been opened.", "REPORT", r.id);
    }

    public void reportRejected(CrimeReport r) {
        send(r.reporter, "REPORT", "Report rejected",
                "Your report #" + r.id + " (" + CaseService.pretty(r.category) + ") was rejected: " + r.reviewNote,
                "REPORT", r.id);
    }

    public void caseAssigned(InvestigationCase c, AppUser officer) {
        send(officer, "CASE", "New case assigned",
                c.caseNumber + " · " + c.priority + " priority · " + c.title, "CASE", c.id);
    }

    public void caseStatusChanged(InvestigationCase c, AuthUser by, CaseStatus prev) {
        String now = statusName(c.status);
        if (c.assignedOfficer != null && !c.assignedOfficer.id.equals(by.id())) {
            send(c.assignedOfficer, "CASE", "Case updated", c.caseNumber + " is now " + now + " (changed by " + by.fullName() + ").",
                    "CASE", c.id);
        }
        if (by.role() == Role.OFFICER) {
            sendAll(supervisorsOf(c.station), "CASE", "Case " + now,
                    c.caseNumber + " · " + c.title + " was moved from " + statusName(prev) + " to " + now + " by " + by.fullName() + ".",
                    "CASE", c.id);
        }
        if (c.report != null && (c.status.isClosed() || c.status == CaseStatus.IN_PROGRESS) && c.status != prev) {
            String text = c.status.isClosed()
                    ? "The case from your report #" + c.report.id + " was closed (" + (c.status == CaseStatus.CLOSED_SOLVED ? "solved" : "unsolved") + ")."
                    : "An officer is now investigating your report #" + c.report.id + ".";
            send(c.report.reporter, "REPORT", c.status.isClosed() ? "Case closed" : "Investigation started", text, "REPORT", c.report.id);
        }
    }

    public void noteAdded(InvestigationCase c, AuthUser by) {
        if (c.assignedOfficer != null && !c.assignedOfficer.id.equals(by.id())) {
            send(c.assignedOfficer, "CASE", "New note on " + c.caseNumber, by.fullName() + " added a note to " + c.title + ".",
                    "CASE", c.id);
        }
    }

    static String statusName(CaseStatus s) {
        return switch (s) {
            case OPEN -> "open";
            case ASSIGNED -> "assigned";
            case IN_PROGRESS -> "in progress";
            case CLOSED_SOLVED -> "closed (solved)";
            case CLOSED_UNSOLVED -> "closed (unsolved)";
        };
    }

    // ------------------------------------------------------------------- reading

    @Transactional(readOnly = true)
    public List<NotificationDto> list(AuthUser me) {
        return notifications.findTop60ByUserIdOrderByCreatedAtDesc(me.id()).stream().map(Mapper::notification).toList();
    }

    @Transactional(readOnly = true)
    public long unread(AuthUser me) { return notifications.countByUserIdAndReadFalse(me.id()); }

    @Transactional
    public NotificationDto markRead(AuthUser me, Long id) {
        Notification n = notifications.findById(id).orElseThrow(() -> ApiException.notFound("Notification"));
        if (!n.user.id.equals(me.id())) throw ApiException.forbidden("Not your notification");
        n.read = true;
        return Mapper.notification(n);
    }

    @Transactional
    public int markAllRead(AuthUser me) { return notifications.markAllRead(me.id()); }

    // ------------------------------------------------------------------- backfill

    /**
     * Installations that already had activity before notifications existed get the matching messages once,
     * so every role has a populated bell. Older ones arrive already read.
     */
    @Transactional
    public void backfillIfEmpty() {
        if (notifications.count() > 0 || reports.count() == 0) return;
        LocalDateTime recent = LocalDateTime.now().minusDays(3);
        int made = 0;
        for (CrimeReport r : reports.findAll()) {
            switch (r.status) {
                case SUBMITTED -> {
                    for (AppUser s : supervisorsOf(r.station)) {
                        made += back(s, "REPORT", "New citizen report", "#" + r.id + " " + CaseService.pretty(r.category)
                                + (r.address != null ? " near " + r.address : "") + " is waiting for your review.",
                                "REPORT", r.id, r.createdAt, false);
                    }
                }
                case REJECTED -> made += back(r.reporter, "REPORT", "Report rejected", "Your report #" + r.id + " ("
                        + CaseService.pretty(r.category) + ") was rejected: " + r.reviewNote, "REPORT", r.id,
                        r.reviewedAt, r.reviewedAt == null || r.reviewedAt.isBefore(recent));
                case VERIFIED -> made += back(r.reporter, "REPORT", "Report verified", "Your report #" + r.id + " ("
                        + CaseService.pretty(r.category) + ") was verified and a case has been opened.", "REPORT", r.id,
                        r.reviewedAt, r.reviewedAt == null || r.reviewedAt.isBefore(recent));
            }
        }
        for (InvestigationCase c : cases.findAll()) {
            if (c.assignedOfficer != null) {
                made += back(c.assignedOfficer, "CASE", "New case assigned", c.caseNumber + " · " + c.priority
                        + " priority · " + c.title, "CASE", c.id, c.createdAt.plusHours(2),
                        c.status != CaseStatus.ASSIGNED);
            }
            if (c.status.isClosed() && c.report != null) {
                made += back(c.report.reporter, "REPORT", "Case closed", "The case from your report #" + c.report.id
                        + " was closed (" + (c.status == CaseStatus.CLOSED_SOLVED ? "solved" : "unsolved") + ").",
                        "REPORT", c.report.id, c.closedAt != null ? c.closedAt : c.updatedAt,
                        c.closedAt != null && c.closedAt.isBefore(recent));
            }
        }
        if (made > 0) log.info("Added {} notifications for earlier activity", made);
    }

    private int back(AppUser to, String type, String title, String body, String refType, Long refId,
                     LocalDateTime at, boolean read) {
        Notification n = send(to, type, title, body, refType, refId);
        if (n == null) return 0;
        if (at != null) n.createdAt = at;
        n.read = read;
        return 1;
    }
}
