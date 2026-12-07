package com.sentinel.backend.service;

import com.sentinel.backend.config.ApiException;
import com.sentinel.backend.config.AuthUser;
import com.sentinel.backend.domain.Hotspot;
import com.sentinel.backend.domain.Role;
import com.sentinel.backend.domain.Station;
import com.sentinel.backend.ml.GeoUtil;
import com.sentinel.backend.ml.PatrolPlanner;
import com.sentinel.backend.ml.RiskForecaster;
import com.sentinel.backend.repo.StationRepository;
import com.sentinel.backend.web.Dtos.*;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Turns the forecast into a patrol route for one station and shift. */
@Service
public class PatrolService {
    private static final double PATROL_SPEED_KMH = 25;   // urban patrol car, average
    private static final int MINUTES_PER_STOP = 20;

    private final ModelService models;
    private final StationRepository stations;

    public PatrolService(ModelService models, StationRepository stations) {
        this.models = models;
        this.stations = stations;
    }

    /**
     * @param day       1 = Monday ... 7 = Sunday; null = today
     * @param startHour 0..23; null = the current hour
     */
    public PatrolPlanDto plan(AuthUser me, Long stationId, Integer day, Integer startHour, Integer hours, Integer stops) {
        Long sid = stationId != null ? stationId : me.stationId();
        if (sid == null) throw ApiException.badRequest("Choose a station");
        if ((me.is(Role.SUPERVISOR) || me.is(Role.OFFICER)) && !sid.equals(me.stationId())) {
            throw ApiException.forbidden("You can only plan patrols for your own station");
        }
        Station st = stations.findById(sid).orElseThrow(() -> ApiException.notFound("Station"));
        ModelService.Snapshot snap = models.require();

        var now = models.cityNow();
        int d = clamp(day != null ? day : now.getDayOfWeek().getValue(), 1, 7);
        int h0 = clamp(startHour != null ? startHour : now.getHour(), 0, 23);
        int len = clamp(hours != null ? hours : 8, 1, 12);
        int n = clamp(stops != null ? stops : 6, 2, 10);
        int startSlot = (d - 1) * 24 + h0;

        Map<Integer, Hotspot> byZone = new HashMap<>();
        List<PatrolPlanner.Candidate> candidates = new ArrayList<>();
        for (Hotspot z : snap.zones()) {
            byZone.put(z.zoneIndex, z);
            candidates.add(new PatrolPlanner.Candidate(z.zoneIndex, z.centroidLat, z.centroidLon,
                    snap.forecaster().expected(z.zoneIndex, startSlot, len)));
        }
        PatrolPlanner.Plan plan = PatrolPlanner.plan(st.latitude, st.longitude, candidates, n);

        List<PatrolStop> out = new ArrayList<>();
        double minutes = 0;
        double lat = st.latitude, lon = st.longitude;
        int order = 1;
        for (PatrolPlanner.Candidate c : plan.route()) {
            double leg = GeoUtil.haversineKm(lat, lon, c.lat(), c.lon());
            minutes += leg / PATROL_SPEED_KMH * 60;
            Hotspot z = byZone.get(c.zone());
            int slot = (startSlot + (int) (minutes / 60)) % RiskForecaster.SLOTS;
            double pct = snap.forecaster().percentile(snap.forecaster().rate(c.zone(), slot));
            int clock = (int) Math.round(h0 * 60 + minutes) % (24 * 60);
            out.add(new PatrolStop(order++, c.zone(), c.lat(), c.lon(), z.radiusMeters,
                    round2(c.expected()), z.topCategory, RiskForecaster.level(pct),
                    String.format("%02d:%02d", clock / 60, clock % 60), round2(leg)));
            minutes += MINUTES_PER_STOP;
            lat = c.lat();
            lon = c.lon();
        }
        String[] dayNames = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
        String summary = String.format("%s %02d:00 for %d h: %d stops, %.1f km loop. Covers %.0f%% of the %.1f crimes forecast across all zones in this shift.",
                dayNames[d - 1], h0, len, out.size(), plan.totalKm(), plan.coveragePct(), plan.allExpected());
        return new PatrolPlanDto(st.id, st.name, st.latitude, st.longitude, d, h0, len, out, round2(plan.totalKm()),
                round2(plan.coveredExpected()), round2(plan.allExpected()), Math.round(plan.coveragePct() * 10) / 10.0, summary);
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

    private static double round2(double v) { return Math.round(v * 100) / 100.0; }
}
