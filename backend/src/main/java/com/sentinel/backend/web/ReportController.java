package com.sentinel.backend.web;

import com.sentinel.backend.config.AuthUser;
import com.sentinel.backend.service.CrimeCategories;
import com.sentinel.backend.service.ReportService;
import com.sentinel.backend.web.Dtos.*;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
public class ReportController {
    private final ReportService reports;

    public ReportController(ReportService reports) { this.reports = reports; }

    @GetMapping("/categories")
    public List<String> categories() { return CrimeCategories.REPORTABLE; }

    @PostMapping("/reports")
    public ReportDto create(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody CreateReportRequest req) {
        return reports.create(me, req);
    }

    @GetMapping("/reports/mine")
    public List<ReportDto> mine(@AuthenticationPrincipal AuthUser me) { return reports.mine(me); }

    @GetMapping("/reports/queue")
    @PreAuthorize("hasAnyRole('SUPERVISOR','HEAD')")
    public List<ReportDto> queue(@AuthenticationPrincipal AuthUser me) { return reports.queue(me); }

    @GetMapping("/reports/{id}")
    public ReportDto get(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) { return reports.get(me, id); }

    @PostMapping("/reports/{id}/verify")
    @PreAuthorize("hasAnyRole('SUPERVISOR','HEAD')")
    public ReportDto verify(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                            @Valid @RequestBody(required = false) ReviewRequest req) {
        return reports.verify(me, id, req != null ? req.note() : null);
    }

    @PostMapping("/reports/{id}/reject")
    @PreAuthorize("hasAnyRole('SUPERVISOR','HEAD')")
    public ReportDto reject(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                            @Valid @RequestBody ReviewRequest req) {
        return reports.reject(me, id, req.note());
    }
}
