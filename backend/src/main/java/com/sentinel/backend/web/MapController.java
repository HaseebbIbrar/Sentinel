package com.sentinel.backend.web;

import com.sentinel.backend.config.AuthUser;
import com.sentinel.backend.service.AdminService;
import com.sentinel.backend.service.ModelService;
import com.sentinel.backend.service.PatrolService;
import com.sentinel.backend.web.Dtos.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

/** Hotspot map, the "risk right here, right now" radar, and patrol planning. */
@RestController
@RequestMapping("/api")
public class MapController {
    private final ModelService models;
    private final PatrolService patrol;
    private final AdminService admin;

    public MapController(ModelService models, PatrolService patrol, AdminService admin) {
        this.models = models;
        this.patrol = patrol;
        this.admin = admin;
    }

    @GetMapping("/hotspots")
    public HotspotMap hotspots() { return models.hotspotMap(); }

    @GetMapping("/risk")
    public RiskNow risk(@RequestParam double lat, @RequestParam double lon) {
        LocalDateTime now = models.cityNow();
        ModelService.Risk r = models.riskAt(lat, lon, now);
        if (r.zone() == null) {
            return new RiskNow(false, null, Math.round(r.distanceKm() * 1000), false, 0, "UNKNOWN", 0, null, 0,
                    List.of(), new int[24], now,
                    "This location is outside the area our crime data covers, so there is no forecast here.");
        }
        boolean inside = r.distanceKm() * 1000 <= r.zone().radiusMeters;
        String advice = switch (r.level()) {
            case "HIGH" -> "High-risk hour here. Stay in well-lit, busy places, keep valuables out of sight, and avoid lingering.";
            case "ELEVATED" -> "Risk is above average right now. Watch out especially for " + r.zone().topCategory.toLowerCase() + ".";
            case "MODERATE" -> "Normal caution. Most common here: " + r.zone().topCategory.toLowerCase() + ".";
            default -> "This is one of the quieter hours for this area.";
        };
        return new RiskNow(true, r.zone().zoneIndex, Math.round(r.distanceKm() * 1000), inside, r.percentile(),
                r.level(), r.expectedNext3h(), r.zone().topCategory, r.zone().peakHour, models.categories(r.zone()),
                models.hourlyProfileToday(r.zone().zoneIndex), now, advice);
    }

    @GetMapping("/patrol-plan")
    @PreAuthorize("hasAnyRole('OFFICER','SUPERVISOR','HEAD')")
    public PatrolPlanDto patrolPlan(@AuthenticationPrincipal AuthUser me,
                                    @RequestParam(required = false) Long stationId,
                                    @RequestParam(required = false) Integer day,
                                    @RequestParam(required = false) Integer startHour,
                                    @RequestParam(required = false) Integer hours,
                                    @RequestParam(required = false) Integer stops) {
        return patrol.plan(me, stationId, day, startHour, hours, stops);
    }

    @GetMapping("/stations")
    public List<StationDto> stations() { return admin.stations(); }
}
