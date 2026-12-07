package com.sentinel.app.ui;

import android.os.Bundle;
import android.text.TextUtils;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;
import com.sentinel.app.R;
import com.sentinel.app.data.ApiCallback;
import com.sentinel.app.data.Models;

import org.osmdroid.events.MapEventsReceiver;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.MapEventsOverlay;
import org.osmdroid.views.overlay.Marker;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Citizen crime report: category, description, place on the map, time, optional anonymity. */
public class ReportCrimeActivity extends BaseActivity {
    private MapView map;
    private Marker pin;
    private GeoPoint chosen;
    private LocalDate date = LocalDate.now();
    private LocalTime time = LocalTime.now().withSecond(0).withNano(0);
    private LocationHelper location;
    private final List<String> categories = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (isFinishing()) return;
        setContentView(R.layout.activity_report_crime);
        setupToolbar(findViewById(R.id.toolbar), "Report a crime", true);
        location = new LocationHelper(this);

        MaterialAutoCompleteTextView category = findViewById(R.id.input_category);
        api().categories().enqueue(new ApiCallback<List<String>>(this) {
            @Override public void onSuccess(List<String> body) {
                categories.clear();
                categories.addAll(body);
                List<String> labels = new ArrayList<>();
                for (String c : body) labels.add(Ui.pretty(c));
                category.setSimpleItems(labels.toArray(new String[0]));
            }
        });

        double[] last = session.lastPoint();
        map = findViewById(R.id.map);
        MapUtil.setup(map, new GeoPoint(last[0], last[1]), 15.0);
        MapUtil.keepTouches(map);
        map.getOverlays().add(new MapEventsOverlay(new MapEventsReceiver() {
            @Override public boolean singleTapConfirmedHelper(GeoPoint p) { place(p); return true; }
            @Override public boolean longPressHelper(GeoPoint p) { place(p); return true; }
        }));

        findViewById(R.id.button_my_location).setOnClickListener(v -> location.request(new LocationHelper.Callback() {
            @Override public void onLocation(double lat, double lon) {
                GeoPoint p = new GeoPoint(lat, lon);
                place(p);
                map.getController().animateTo(p);
            }
            @Override public void onUnavailable(String reason) {
                Toast.makeText(ReportCrimeActivity.this, reason + ". Tap the map instead.", Toast.LENGTH_LONG).show();
            }
        }));

        MaterialButton dateBtn = findViewById(R.id.button_date);
        MaterialButton timeBtn = findViewById(R.id.button_time);
        refreshWhen(dateBtn, timeBtn);
        dateBtn.setOnClickListener(v -> {
            MaterialDatePicker<Long> picker = MaterialDatePicker.Builder.datePicker()
                    .setTitleText("Date of the incident")
                    .setSelection(date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
                    .build();
            picker.addOnPositiveButtonClickListener(ms -> {
                date = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate();
                refreshWhen(dateBtn, timeBtn);
            });
            picker.show(getSupportFragmentManager(), "date");
        });
        timeBtn.setOnClickListener(v -> {
            MaterialTimePicker picker = new MaterialTimePicker.Builder()
                    .setTimeFormat(TimeFormat.CLOCK_24H)
                    .setHour(time.getHour()).setMinute(time.getMinute())
                    .setTitleText("Time of the incident").build();
            picker.addOnPositiveButtonClickListener(x -> {
                time = LocalTime.of(picker.getHour(), picker.getMinute());
                refreshWhen(dateBtn, timeBtn);
            });
            picker.show(getSupportFragmentManager(), "time");
        });

        TextInputEditText description = findViewById(R.id.input_description);
        TextInputEditText address = findViewById(R.id.input_address);
        MaterialSwitch anonymous = findViewById(R.id.switch_anonymous);
        MaterialButton submit = findViewById(R.id.button_submit);
        LinearProgressIndicator progress = findViewById(R.id.progress);

        submit.setOnClickListener(v -> {
            int idx = indexOf(category.getText().toString());
            String desc = LoginActivity.text(description);
            if (idx < 0) { Toast.makeText(this, "Choose what happened", Toast.LENGTH_SHORT).show(); return; }
            if (desc.length() < 10) { description.setError("Please describe it in a few words (10+ characters)"); return; }
            if (chosen == null) { Toast.makeText(this, "Tap the map to mark where it happened", Toast.LENGTH_SHORT).show(); return; }
            LocalDateTime when = LocalDateTime.of(date, time);
            if (when.isAfter(LocalDateTime.now().plusMinutes(5))) { Toast.makeText(this, "The time can't be in the future", Toast.LENGTH_SHORT).show(); return; }

            Models.CreateReport r = new Models.CreateReport();
            r.category = categories.get(idx);
            r.description = desc;
            r.latitude = chosen.getLatitude();
            r.longitude = chosen.getLongitude();
            String addr = LoginActivity.text(address);
            r.address = addr.isEmpty() ? null : addr;
            r.occurredAt = when.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
            r.anonymous = anonymous.isChecked();

            submit.setEnabled(false);
            show(progress, true);
            api().createReport(r).enqueue(new ApiCallback<Models.Report>(this) {
                @Override public void onSuccess(Models.Report body) {
                    Toast.makeText(ReportCrimeActivity.this, "Report sent to " + body.stationName, Toast.LENGTH_LONG).show();
                    ReportDetailActivity.start(ReportCrimeActivity.this, body.id);
                    finish();
                }
                @Override public void onFinally() {
                    submit.setEnabled(true);
                    show(progress, false);
                }
            });
        });
    }

    private int indexOf(String label) {
        for (int i = 0; i < categories.size(); i++) if (Ui.pretty(categories.get(i)).equals(label)) return i;
        return -1;
    }

    private void place(GeoPoint p) {
        chosen = p;
        session.setLastPoint(p.getLatitude(), p.getLongitude());
        if (pin == null) {
            pin = MapUtil.marker(map, p.getLatitude(), p.getLongitude(), MapUtil.dotIcon(this, getColor(R.color.rose_500), 22), "Incident");
            map.getOverlays().add(pin);
        } else {
            pin.setPosition(p);
        }
        map.invalidate();
    }

    private void refreshWhen(MaterialButton d, MaterialButton t) {
        d.setText(date.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US)));
        t.setText(time.format(DateTimeFormatter.ofPattern("HH:mm")));
    }

    @Override protected void onResume() { super.onResume(); if (map != null) map.onResume(); }

    @Override protected void onPause() { if (map != null) map.onPause(); super.onPause(); }
}
