package com.sentinel.app.ui;

import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.slider.Slider;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.sentinel.app.R;
import com.sentinel.app.data.ApiCallback;
import com.sentinel.app.data.Models;

import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Polyline;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Forecast-driven patrol route: picks the zones with the most crime expected during the chosen
 * shift and orders them into the shortest loop from the station (nearest-neighbour + 2-opt).
 */
public class PatrolPlanActivity extends BaseActivity {
    private MapView map;
    private final List<Models.Station> stations = new ArrayList<>();
    private Long stationId;
    private int day = LocalDateTime.now().getDayOfWeek().getValue();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (isFinishing()) return;
        setContentView(R.layout.activity_patrol_plan);
        setupToolbar(findViewById(R.id.toolbar), hasRole("OFFICER") ? "Patrol route" : "Patrol planner", true);
        map = findViewById(R.id.map);
        MapUtil.setup(map, MapUtil.DEFAULT_CENTER, 13.0);
        MapUtil.keepTouches(map);

        stationId = me().stationId;
        MaterialAutoCompleteTextView stationInput = findViewById(R.id.input_station);
        boolean anyStation = hasRole("HEAD");
        stationInput.setEnabled(anyStation);
        api().stations().enqueue(new ApiCallback<List<Models.Station>>(this) {
            @Override public void onSuccess(List<Models.Station> body) {
                stations.clear();
                stations.addAll(body);
                String[] names = new String[body.size()];
                for (int i = 0; i < body.size(); i++) names[i] = body.get(i).name;
                stationInput.setSimpleItems(names);
                if (stationId == null && !body.isEmpty()) stationId = body.get(0).id;
                for (Models.Station s : body) if (s.id.equals(stationId)) stationInput.setText(s.name, false);
            }
        });
        stationInput.setOnItemClickListener((p, v, pos, idd) -> stationId = stations.get(pos).id);

        MaterialAutoCompleteTextView dayInput = findViewById(R.id.input_day);
        dayInput.setSimpleItems(Ui.DAYS);
        dayInput.setText(Ui.DAYS[day - 1], false);
        dayInput.setOnItemClickListener((p, v, pos, idd) -> day = pos + 1);

        Slider start = findViewById(R.id.slider_start);
        Slider hours = findViewById(R.id.slider_hours);
        Slider stops = findViewById(R.id.slider_stops);
        start.setValue(LocalDateTime.now().getHour());
        TextView ls = findViewById(R.id.label_start), lh = findViewById(R.id.label_hours), lst = findViewById(R.id.label_stops);
        Runnable labels = () -> {
            ls.setText("Shift starts at " + Ui.hour((int) start.getValue()));
            lh.setText("Shift length: " + (int) hours.getValue() + " h");
            lst.setText("Stops: " + (int) stops.getValue());
        };
        labels.run();
        start.addOnChangeListener((s, v, u) -> labels.run());
        hours.addOnChangeListener((s, v, u) -> labels.run());
        stops.addOnChangeListener((s, v, u) -> labels.run());

        findViewById(R.id.button_plan).setOnClickListener(v -> plan((int) start.getValue(), (int) hours.getValue(), (int) stops.getValue()));
    }

    private void plan(int startHour, int hours, int stops) {
        show(findViewById(R.id.progress), true);
        api().patrolPlan(stationId, day, startHour, hours, stops).enqueue(new ApiCallback<Models.PatrolPlan>(this) {
            @Override public void onSuccess(Models.PatrolPlan p) { render(p); }
            @Override public void onFinally() { show(findViewById(R.id.progress), false); }
        });
    }

    private void render(Models.PatrolPlan p) {
        map.getOverlays().clear();
        List<GeoPoint> route = new ArrayList<>();
        GeoPoint station = new GeoPoint(p.stationLat, p.stationLon);
        route.add(station);
        for (Models.PatrolStop s : p.stops) {
            int color = Ui.levelColor(this, s.level);
            map.getOverlays().add(MapUtil.circle(map, s.latitude, s.longitude, s.radiusMeters, color, 0.18f));
            route.add(new GeoPoint(s.latitude, s.longitude));
        }
        route.add(station);
        Polyline line = new Polyline(map);
        line.setPoints(route);
        line.getOutlinePaint().setColor(getColor(R.color.cyan_400));
        line.getOutlinePaint().setStrokeWidth(Ui.dp(this, 4));
        line.setInfoWindow(null);
        map.getOverlays().add(line);
        for (Models.PatrolStop s : p.stops) {
            map.getOverlays().add(MapUtil.marker(map, s.latitude, s.longitude,
                    MapUtil.numberIcon(this, String.valueOf(s.order), Ui.levelColor(this, s.level)), "Stop " + s.order));
        }
        map.getOverlays().add(MapUtil.marker(map, p.stationLat, p.stationLon, MapUtil.numberIcon(this, "S", getColor(R.color.cyan_400)), p.stationName));
        map.zoomToBoundingBox(BoundingBox.fromGeoPoints(route).increaseByScale(1.3f), false);
        map.invalidate();

        ((TextView) findViewById(R.id.summary)).setText(p.summary);
        LinearLayout box = findViewById(R.id.stops);
        box.removeAllViews();
        for (Models.PatrolStop s : p.stops) {
            TextView t = new TextView(this);
            t.setText(String.format(Locale.US, "%d.  %s  ·  Zone %d  ·  %s risk\n     %.1f km leg · %.2f crimes expected this shift · mostly %s",
                    s.order, s.arriveAt, s.zoneIndex + 1, Ui.pretty(s.level), s.legKm, s.expectedIncidents, Ui.pretty(s.topCategory).toLowerCase(Locale.ROOT)));
            t.setTextColor(getColor(R.color.text_primary));
            int pad = Ui.dp(this, 10);
            t.setPadding(pad, pad, pad, pad);
            box.addView(t);
        }
    }

    @Override protected void onResume() { super.onResume(); if (map != null) map.onResume(); }

    @Override protected void onPause() { if (map != null) map.onPause(); super.onPause(); }
}
