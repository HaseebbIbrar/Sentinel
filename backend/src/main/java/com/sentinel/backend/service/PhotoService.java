package com.sentinel.backend.service;

import com.sentinel.backend.config.ApiException;
import com.sentinel.backend.config.AuthUser;
import com.sentinel.backend.domain.*;
import com.sentinel.backend.repo.*;
import com.sentinel.backend.web.Dtos.PhotoDto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Photo evidence on reports and cases, with the same access rules as the report or case itself. */
@Service
public class PhotoService {
    static final long MAX_BYTES = 3 * 1024 * 1024;
    static final int MAX_PER_ITEM = 6;

    public record Image(String contentType, byte[] data) {}

    private final AttachmentRepository photos;
    private final CrimeReportRepository reports;
    private final CaseRepository cases;
    private final UserRepository users;

    public PhotoService(AttachmentRepository photos, CrimeReportRepository reports, CaseRepository cases,
                        UserRepository users) {
        this.photos = photos;
        this.reports = reports;
        this.cases = cases;
        this.users = users;
    }

    @Transactional
    public PhotoDto addToReport(AuthUser me, Long reportId, MultipartFile file, String caption) {
        CrimeReport r = reports.findById(reportId).orElseThrow(() -> ApiException.notFound("Report"));
        requireReportAccess(me, r);
        if (photos.countByReportId(reportId) >= MAX_PER_ITEM) throw ApiException.badRequest("A report can have up to " + MAX_PER_ITEM + " photos");
        Attachment a = attachment(me, file, caption);
        a.report = r;
        photos.save(a);
        return dto(a, "REPORT");
    }

    @Transactional
    public PhotoDto addToCase(AuthUser me, Long caseId, MultipartFile file, String caption) {
        InvestigationCase c = cases.findById(caseId).orElseThrow(() -> ApiException.notFound("Case"));
        Access.requireView(me, c);
        if (photos.countByInvestigationCaseId(caseId) >= MAX_PER_ITEM * 3) throw ApiException.badRequest("This case has too many photos");
        Attachment a = attachment(me, file, caption);
        a.investigationCase = c;
        photos.save(a);
        c.updatedAt = java.time.LocalDateTime.now();
        return dto(a, "CASE");
    }

    @Transactional(readOnly = true)
    public List<PhotoDto> forReport(AuthUser me, Long reportId) {
        CrimeReport r = reports.findById(reportId).orElseThrow(() -> ApiException.notFound("Report"));
        requireReportAccess(me, r);
        return photos.findByReportIdOrderByCreatedAtAsc(reportId).stream().map(m -> dto(m, "REPORT")).toList();
    }

    /** The case's own photos plus the ones the citizen attached to the original report. */
    @Transactional(readOnly = true)
    public List<PhotoDto> forCase(AuthUser me, Long caseId) {
        InvestigationCase c = cases.findById(caseId).orElseThrow(() -> ApiException.notFound("Case"));
        Access.requireView(me, c);
        List<PhotoDto> out = new ArrayList<>();
        if (c.report != null) {
            photos.findByReportIdOrderByCreatedAtAsc(c.report.id).forEach(m -> out.add(dto(m, "REPORT")));
        }
        photos.findByInvestigationCaseIdOrderByCreatedAtAsc(caseId).forEach(m -> out.add(dto(m, "CASE")));
        return out;
    }

    @Transactional(readOnly = true)
    public Image image(AuthUser me, Long id) {
        Attachment a = photos.findById(id).orElseThrow(() -> ApiException.notFound("Photo"));
        if (a.report != null) {
            boolean viaCase = false;
            if (a.report.caseId != null) {
                InvestigationCase c = cases.findById(a.report.caseId).orElse(null);
                viaCase = c != null && Access.canView(me, c);
            }
            if (!viaCase) requireReportAccess(me, a.report);
        } else if (a.investigationCase != null) {
            Access.requireView(me, a.investigationCase);
        }
        return new Image(a.contentType, a.data);
    }

    // ------------------------------------------------------------------ helpers

    /** The reporter, the reviewing station's supervisor, the head, the admin, or the officer on the case. */
    private void requireReportAccess(AuthUser me, CrimeReport r) {
        if (r.reporter.id.equals(me.id())) return;
        switch (me.role()) {
            case HEAD, ADMIN -> { return; }
            case SUPERVISOR -> {
                if (r.station != null && r.station.id.equals(me.stationId())) return;
            }
            case OFFICER -> {
                if (r.caseId != null) {
                    InvestigationCase c = cases.findById(r.caseId).orElse(null);
                    if (c != null && Access.canView(me, c)) return;
                }
            }
            default -> { }
        }
        throw ApiException.forbidden("You can't see this report's photos");
    }

    private Attachment attachment(AuthUser me, MultipartFile file, String caption) {
        if (file == null || file.isEmpty()) throw ApiException.badRequest("No photo received");
        if (file.getSize() > MAX_BYTES) throw ApiException.badRequest("Photos can be up to 3 MB");
        byte[] data;
        try {
            data = file.getBytes();
        } catch (IOException e) {
            throw ApiException.badRequest("Couldn't read the photo");
        }
        String type = imageType(data);
        if (type == null) throw ApiException.badRequest("Only JPEG, PNG or WebP photos can be attached");
        AppUser u = users.findById(me.id()).orElseThrow();
        Attachment a = new Attachment();
        a.uploadedBy = u;
        a.uploaderName = u.fullName;
        a.uploaderRole = u.role.name();
        a.caption = caption == null || caption.isBlank() ? null : caption.trim().substring(0, Math.min(255, caption.trim().length()));
        a.contentType = type;
        a.sizeBytes = data.length;
        a.data = data;
        return a;
    }

    /** Checks the file's first bytes, not just the name or the type the phone claims. */
    static String imageType(byte[] d) {
        if (d.length > 3 && (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8 && (d[2] & 0xFF) == 0xFF) return "image/jpeg";
        if (d.length > 8 && (d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G') return "image/png";
        if (d.length > 12 && d[0] == 'R' && d[1] == 'I' && d[2] == 'F' && d[3] == 'F'
                && d[8] == 'W' && d[9] == 'E' && d[10] == 'B' && d[11] == 'P') return "image/webp";
        return null;
    }

    private static PhotoDto dto(Attachment a, String source) {
        return new PhotoDto(a.id, source, a.uploaderName, a.uploaderRole, a.caption, a.contentType, a.sizeBytes, a.createdAt);
    }

    private static PhotoDto dto(AttachmentRepository.PhotoMeta m, String source) {
        return new PhotoDto(m.getId(), source, m.getUploaderName(), m.getUploaderRole(), m.getCaption(),
                m.getContentType(), m.getSizeBytes(), m.getCreatedAt());
    }
}
