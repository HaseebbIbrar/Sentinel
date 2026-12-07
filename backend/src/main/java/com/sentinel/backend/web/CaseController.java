package com.sentinel.backend.web;

import com.sentinel.backend.config.AuthUser;
import com.sentinel.backend.service.AdminService;
import com.sentinel.backend.service.CaseService;
import com.sentinel.backend.web.Dtos.*;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@PreAuthorize("hasAnyRole('OFFICER','SUPERVISOR','HEAD','ADMIN')")
public class CaseController {
    private final CaseService cases;
    private final AdminService admin;

    public CaseController(CaseService cases, AdminService admin) {
        this.cases = cases;
        this.admin = admin;
    }

    @GetMapping("/cases")
    public List<CaseDto> list(@AuthenticationPrincipal AuthUser me, @RequestParam(required = false) String status) {
        return cases.list(me, status);
    }

    @GetMapping("/cases/{id}")
    public CaseDto get(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) { return cases.get(me, id); }

    @PostMapping("/cases/{id}/assign")
    @PreAuthorize("hasAnyRole('SUPERVISOR','HEAD')")
    public CaseDto assign(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @Valid @RequestBody AssignRequest req) {
        return cases.assign(me, id, req.officerId());
    }

    @PostMapping("/cases/{id}/status")
    public CaseDto status(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @Valid @RequestBody StatusRequest req) {
        return cases.updateStatus(me, id, req.status(), req.note());
    }

    @GetMapping("/cases/{id}/notes")
    public List<NoteDto> notes(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) { return cases.notes(me, id); }

    @PostMapping("/cases/{id}/notes")
    public NoteDto addNote(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @Valid @RequestBody NoteRequest req) {
        return cases.addNote(me, id, req.text());
    }

    @GetMapping("/cases/{id}/similar")
    public SimilarResult similar(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) { return cases.similar(me, id); }

    @GetMapping("/officers")
    @PreAuthorize("hasAnyRole('SUPERVISOR','HEAD','ADMIN')")
    public List<UserDto> officers(@AuthenticationPrincipal AuthUser me, @RequestParam(required = false) Long stationId) {
        return admin.officersOf(me, stationId);
    }
}
