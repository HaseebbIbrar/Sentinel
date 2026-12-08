package com.sentinel.backend.service;

import com.sentinel.backend.config.ApiException;
import com.sentinel.backend.config.AuthUser;
import com.sentinel.backend.domain.*;
import com.sentinel.backend.ml.GeoUtil;
import com.sentinel.backend.repo.*;
import com.sentinel.backend.web.Dtos.SosRequest;
import com.sentinel.backend.web.Dtos.SosResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * One-tap SOS. The nearest station's supervisors and officers and the department head are alerted at once,
 * with the live location. Outside the stations' area only the head is alerted, and the app shows the local
 * emergency numbers. Sentinel never replaces calling the emergency number.
 */
@Service
public class SosService {
    static final double AREA_KM = 30;

    private final SosAlertRepository alerts;
    private final StationRepository stations;
    private final UserRepository users;
    private final NotificationService notify;

    public SosService(SosAlertRepository alerts, StationRepository stations, UserRepository users,
                      NotificationService notify) {
        this.alerts = alerts;
        this.stations = stations;
        this.users = users;
        this.notify = notify;
    }

    @Transactional
    public SosResponse send(AuthUser me, SosRequest req) {
        if (alerts.countByUserIdAndCreatedAtAfter(me.id(), LocalDateTime.now().minusMinutes(1)) >= 3) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "SOS already sent. Help has been alerted; please call the emergency number.");
        }
        AppUser u = users.findById(me.id()).orElseThrow();
        Station nearest = stations.findAll().stream()
                .min(Comparator.comparingDouble(s -> GeoUtil.haversineKm(req.latitude(), req.longitude(), s.latitude, s.longitude)))
                .orElse(null);
        double km = nearest == null ? 0 : GeoUtil.haversineKm(req.latitude(), req.longitude(), nearest.latitude, nearest.longitude);
        boolean inArea = nearest != null && km <= AREA_KM;

        SosAlert a = new SosAlert();
        a.user = u;
        a.latitude = req.latitude();
        a.longitude = req.longitude();
        a.accuracyMeters = req.accuracyMeters();
        a.nearestStation = nearest;
        a.distanceKm = km;
        alerts.save(a);

        List<AppUser> to = new ArrayList<>(notify.heads());
        if (inArea) {
            to.addAll(notify.supervisorsOf(nearest));
            to.addAll(notify.officersOf(nearest));
        }
        to.removeIf(x -> x.id.equals(u.id));
        String where = inArea
                ? String.format(Locale.US, "%.1f km from %s", km, nearest.name)
                : "outside the stations' area";
        String body = u.fullName + (u.phone != null ? " (" + u.phone + ")" : "") + " sent an SOS " + where
                + (req.accuracyMeters() != null ? String.format(Locale.US, ", location accurate to about %.0f m", req.accuracyMeters()) : "")
                + ". Tap to see where.";
        int count = 0;
        java.util.Set<Long> seen = new java.util.HashSet<>();
        for (AppUser x : to) {
            if (!seen.add(x.id)) continue;
            Notification n = notify.send(x, "SOS", "SOS: " + u.fullName + " needs help", body, "SOS", a.id);
            n.latitude = req.latitude();
            n.longitude = req.longitude();
            count++;
        }
        String message = inArea
                ? "Alert sent to " + nearest.name + " with your location. Call the emergency number too."
                : "You're outside Sentinel's station area, so please call your local emergency number now. The department head has been alerted.";
        return new SosResponse(a.id, nearest != null ? nearest.name : null, nearest != null ? nearest.address : null,
                Math.round(km * 10) / 10.0, inArea, count, message);
    }
}
