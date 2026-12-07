package com.sentinel.app.ui;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.sentinel.app.R;
import com.sentinel.app.data.ApiCallback;
import com.sentinel.app.data.Models;
import com.sentinel.app.view.BarChartView;

import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polygon;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Every K-means zone as a circle, coloured by forecast risk right now or by overall crime density. */
public class HotspotMapActivity extends BaseActivity {
    private MapView map;
    private Models.HotspotMap data;
    private boolean nowMode = true;
    private Marker me;
    private LocationHelper location;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (isFinishing()) return;
        setContentView(R.layout.activity_hotspot_map);
        setupToolbar(findViewById(R.id.toolbar), "Hotspot map", true);
        location = new LocationHelper(this);
        map = findViewById(R.id.map);
        MapUtil.setup(map, MapUtil.DEFAULT_CENTER, 13.3);

        MaterialButtonToggleGroup mode = findViewById(R.id.mode);
        mode.check(R.id.mode_now);
        mode.addOnButtonCheckedListener((g, id, checked) -> {
            if (!checked) return;
            nowMode = id == R.id.mode_now;
            draw();
        });
        buildLegend();

        findViewById(R.id.fab_location).setOnClickListener(v -> location.request(new LocationHelper.Callback() {
            @Override public void onLocation(double lat, double lon) {
                GeoPoint p = new GeoPoint(lat, lon);
                if (me != null) map.getOverlays().remove(me);
                me = MapUtil.marker(map, lat, lon, MapUtil.dotIcon(HotspotMapActivity.this, getColor(R.color.cyan_400), 20), "You");
                map.getOverlays().add(me);
                map.getController().animateTo(p);
                map.invalidate();
            }
            @Override public void onUnavailable(String reason) {
                Toast.makeText(HotspotMapActivity.this, reason, Toast.LENGTH_LONG).show();
            }
        }));

        api().hotspots().enqueue(new ApiCallback<Models.HotspotMap>(this) {
            @Override public void onSuccess(Models.HotspotMap body) {
                data = body;
                draw();
            }
        });
    }

    private void buildLegend() {
        LinearLayout legend = findViewById(R.id.legend);
        String[] levels = {"LOW", "MODERATE", "ELEVATED", "HIGH"};
        for (String l : levels) {
            TextView t = new TextView(this);
            Ui.pill(t, Ui.pretty(l), Ui.levelColor(this, l));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
            lp.setMargins(4, 0, 4, 0);
            t.setGravity(Gravity.CENTER);
            legend.addView(t, lp);
        }
    }

    private void draw() {
        if (data == null) return;
        List<Object> keep = new ArrayList<>();
        if (me != null) keep.add(me);
        map.getOverlays().clear();
        // biggest first so small zones stay clickable on top
        List<Models.Hotspot> zones = new ArrayList<>(data.zones);
        zones.sort((a, b) -> Double.compare(b.radiusMeters, a.radiusMeters));
        for (Models.Hotspot z : zones) {
            String level = nowMode ? z.nowLevel : z.riskLevel;
            int color = Ui.levelColor(this, level);
            Polygon c = MapUtil.circle(map, z.latitude, z.longitude, z.radiusMeters, color, nowMode ? 0.32f : 0.25f);
            c.setOnClickListener((poly, mv, pos) -> {
                showZone(z);
                return true;
            });
            map.getOverlays().add(c);
            map.getOverlays().add(MapUtil.marker(map, z.latitude, z.longitude,
                    MapUtil.numberIcon(this, String.valueOf(z.zoneIndex + 1), color), "Zone " + (z.zoneIndex + 1)));
        }
        for (Object o : keep) map.getOverlays().add((Marker) o);
        ((TextView) findViewById(R.id.info)).setText(String.format(Locale.US,
                "%d zones · model v%d · city time %s · tap a zone",
                data.zones.size(), data.modelVersion, Ui.time(data.cityTime)));
        map.invalidate();
    }

    private void showZone(Models.Hotspot z) {
        BottomSheetDialog sheet = new BottomSheetDialog(this);
        View v = getLayoutInflater().inflate(R.layout.sheet_zone, null);
        ((TextView) v.findViewById(R.id.zone_title)).setText("Zone " + (z.zoneIndex + 1));
        Ui.pill(v.findViewById(R.id.zone_level), "Now: " + Ui.pretty(z.nowLevel), Ui.levelColor(this, z.nowLevel));
        String stats = String.format(Locale.US,
                "%,d crimes in the data  ·  radius %.0f m\n"
                        + "Density %.0f crimes/km² (%s percentile, %s overall)\n"
                        + "Busiest: %s around %s  ·  arrests in %.0f%% of cases\n"
                        + "Forecast for the next 3 hours: %.2f crimes (%s percentile now)",
                z.crimeCount, z.radiusMeters, z.densityPerKm2, Ui.ordinal(z.densityPercentile), Ui.pretty(z.riskLevel),
                Ui.DAYS[Math.max(0, Math.min(6, z.peakDay - 1))], Ui.hour(z.peakHour), z.arrestRate * 100,
                z.expectedNext3h, Ui.ordinal(z.nowPercentile));
        ((TextView) v.findViewById(R.id.zone_stats)).setText(stats);
        List<String> labels = new ArrayList<>();
        List<Double> values = new ArrayList<>();
        for (Models.NameCount c : z.categories) {
            labels.add(Ui.pretty(c.name));
            values.add((double) c.count);
        }
        ((BarChartView) v.findViewById(R.id.zone_chart)).setData(labels, values, true);
        sheet.setContentView(v);
        sheet.show();
    }

    @Override protected void onResume() { super.onResume(); if (map != null) map.onResume(); }

    @Override protected void onPause() { if (map != null) map.onPause(); super.onPause(); }
}
