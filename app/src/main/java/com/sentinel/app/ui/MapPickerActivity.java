package com.sentinel.app.ui;

import android.content.Intent;
import android.os.Bundle;

import com.sentinel.app.R;

import org.osmdroid.api.IGeoPoint;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;

/** Full-screen map with a fixed centre pin; returns the chosen point as "lat"/"lon" extras. */
public class MapPickerActivity extends BaseActivity {
    private MapView map;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (isFinishing()) return;
        setContentView(R.layout.activity_map_picker);
        setupToolbar(findViewById(R.id.toolbar), getString(R.string.pick_place), true);
        double[] last = session.lastPoint();
        map = findViewById(R.id.map);
        MapUtil.setup(map, new GeoPoint(last[0], last[1]), 14.5);
        findViewById(R.id.button_confirm).setOnClickListener(v -> {
            IGeoPoint c = map.getMapCenter();
            session.setLastPoint(c.getLatitude(), c.getLongitude());
            setResult(RESULT_OK, new Intent().putExtra("lat", c.getLatitude()).putExtra("lon", c.getLongitude()));
            finish();
        });
    }

    @Override protected void onResume() { super.onResume(); if (map != null) map.onResume(); }

    @Override protected void onPause() { if (map != null) map.onPause(); super.onPause(); }
}
