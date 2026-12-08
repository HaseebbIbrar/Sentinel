package com.sentinel.backend.web;

import com.sentinel.backend.config.AuthUser;
import com.sentinel.backend.service.SosService;
import com.sentinel.backend.web.Dtos.SosRequest;
import com.sentinel.backend.web.Dtos.SosResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/sos")
public class SosController {
    private final SosService sos;

    public SosController(SosService sos) { this.sos = sos; }

    @PostMapping
    public SosResponse send(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody SosRequest req) {
        return sos.send(me, req);
    }
}
