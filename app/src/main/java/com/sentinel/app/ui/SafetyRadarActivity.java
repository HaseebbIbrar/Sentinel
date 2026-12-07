package com.sentinel.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.sentinel.app.R;
import com.sentinel.app.data.ApiCallback;
import com.sentinel.app.data.Models;
import com.sentinel.app.view.BarChartView;
import com.sentinel.app.view.RadarView;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The signature screen: "how risky is it here, right now?" The radar shows real nearby hotspot
 * zones at their true bearing and distance (outer ring = 3 km), the ring colour is the forecast
 * level for this hour, and the chart shows how the risk moves through today.
 */
public class SafetyRadarActivity extends BaseActivity {
    private static final double RANGE_KM = 3.0;

    private RadarView radar;
    private double lat, lon;
    private LocationHelper location;
    private ActivityResultLauncher<Intent> picker;
    private Models.HotspotMap zones;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (isFinishing()) return;
        setContentView(R.layout.activity_safety_radar);
        setupToolbar(findViewById(R.id.toolbar), "Safety radar", true);
        radar = findViewById(R.id.radar);
        location = new LocationHelper(this);
        picker = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), res -> {
            if (res.getResultCode() == RESULT_OK && res.getData() != null) {
                check(res.getData().getDoubleExtra("lat", lat), res.getData().getDoubleExtra("lon", lon));
            }
        });

        findViewById(R.id.button_pick).setOnClickListener(v -> picker.launch(new Intent(this, MapPickerActivity.class)));
        findViewById(R.id.button_locate).setOnClickListener(v -> location.request(new LocationHelper.Callback() {
            @Override public void onLocation(double la, double lo) { check(la, lo); }
            @Override public void onUnavailable(String reason) {
                Toast.makeText(SafetyRadarActivity.this, reason + ". Use Pick on map instead.", Toast.LENGTH_LONG).show();
            }
        }));

        double[] last = session.lastPoint();
        api().hotspots().enqueue(new ApiCallback<Models.HotspotMap>(this) {
            @Override public void onSuccess(Models.HotspotMap body) {
                zones = body;
                check(last[0], last[1]);
            }
            @Override public void onError(int code, String message) {
                super.onError(code, message);
                check(last[0], last[1]);
            }
        });
    }

    private void check(double la, double lo) {
        lat = la;
        lon = lo;
        session.setLastPoint(la, lo);
        ((TextView) findViewById(R.id.place)).setText(String.format(Locale.US, "Checking %.5f, %.5f", la, lo));
        show(findViewById(R.id.progress), true);
        api().risk(la, lo).enqueue(new ApiCallback<Models.RiskNow>(this) {
            @Override public void onSuccess(Models.RiskNow r) { render(r); }
            @Override public void onFinally() { show(findViewById(R.id.progress), false); }
        });
    }

    private void render(Models.RiskNow r) {
        int color = Ui.levelColor(this, r.level);
        radar.setLevelColor(color);
        radar.setBlips(nearbyBlips());

        TextView level = findViewById(R.id.level);
        level.setText(r.covered ? Ui.pretty(r.level).toUpperCase(Locale.ROOT) + " RISK" : "NO DATA");
        level.setTextColor(color);
        TextView detail = findViewById(R.id.level_detail);
        if (r.covered) {
            detail.setText(String.format(Locale.US, "Zone %d · %s percentile for this hour · %.2f crimes expected in the next 3 h\n%s, %s the zone (%.0f m from its centre)",
                    r.zoneIndex + 1, Ui.ordinal(r.percentile), r.expectedNext3h, Ui.time(r.cityTime),
                    r.insideZone ? "inside" : "near", r.distanceMeters));
        } else {
            detail.setText(String.format(Locale.US, "Nearest zone is %.1f km away", r.distanceMeters / 1000));
        }
        ((TextView) findViewById(R.id.advice)).setText(r.advice);
        ((TextView) findViewById(R.id.place)).setText(String.format(Locale.US, "Location %.5f, %.5f", lat, lon));

        BarChartView hourly = findViewById(R.id.hourly);
        List<String> hl = new ArrayList<>();
        List<Double> hv = new ArrayList<>();
        for (int h = 0; h < 24; h++) {
            hl.add(String.valueOf(h));
            hv.add(r.hourlyProfile != null && r.hourlyProfile.length == 24 ? (double) r.hourlyProfile[h] : 0d);
        }
        hourly.setData(hl, hv, false);
        hourly.setLabelEvery(3);
        int nowHour = r.cityTime != null ? safeHour(r.cityTime) : -1;
        hourly.setHighlight(nowHour);

        BarChartView cats = findViewById(R.id.categories);
        List<String> cl = new ArrayList<>();
        List<Double> cv = new ArrayList<>();
        for (Models.NameCount c : r.topCategories) {
            cl.add(Ui.pretty(c.name));
            cv.add((double) c.count);
        }
        cats.setData(cl, cv, true);
    }

    private static int safeHour(String iso) {
        try {
            return LocalDateTime.parse(iso).getHour();
        } catch (Exception e) {
            return -1;
        }
    }

    /** Zones within 3 km, placed by real bearing and distance, coloured by their level right now. */
    private List<RadarView.Blip> nearbyBlips() {
        List<RadarView.Blip> out = new ArrayList<>();
        if (zones == null) return out;
        for (Models.Hotspot z : zones.zones) {
            double km = haversineKm(lat, lon, z.latitude, z.longitude);
            if (km > RANGE_KM) continue;
            float size = "HIGH".equals(z.nowLevel) ? 6f : "ELEVATED".equals(z.nowLevel) ? 5f : 4f;
            out.add(new RadarView.Blip((float) bearing(lat, lon, z.latitude, z.longitude), (float) (km / RANGE_KM),
                    Ui.levelColor(this, z.nowLevel), size));
        }
        return out;
    }

    static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1), dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2) + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * 6371.0088 * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    static double bearing(double lat1, double lon1, double lat2, double lon2) {
        double p1 = Math.toRadians(lat1), p2 = Math.toRadians(lat2), dl = Math.toRadians(lon2 - lon1);
        double y = Math.sin(dl) * Math.cos(p2);
        double x = Math.cos(p1) * Math.sin(p2) - Math.sin(p1) * Math.cos(p2) * Math.cos(dl);
        return (Math.toDegrees(Math.atan2(y, x)) + 360) % 360;
    }
}
