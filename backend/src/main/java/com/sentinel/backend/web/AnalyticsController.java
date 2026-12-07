package com.sentinel.backend.web;

import com.sentinel.backend.config.AuthUser;
import com.sentinel.backend.service.AnalyticsService;
import com.sentinel.backend.service.ModelService;
import com.sentinel.backend.web.Dtos.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@PreAuthorize("hasAnyRole('HEAD','ADMIN')")
public class AnalyticsController {
    private final AnalyticsService analytics;
    private final ModelService models;

    public AnalyticsController(AnalyticsService analytics, ModelService models) {
        this.analytics = analytics;
        this.models = models;
    }

    @GetMapping("/analytics/overview")
    public Overview overview() { return analytics.overview(); }

    /** Retrains both models on every record in the database, including newly verified reports. */
    @PostMapping("/model/train")
    @PreAuthorize("hasRole('HEAD')")
    public ModelSummary train(@AuthenticationPrincipal AuthUser me) {
        return models.summary(models.train(me.fullName()));
    }

    @GetMapping("/model/runs")
    public List<ModelSummary> runs() { return models.history(); }
}
