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
    private final List<android.net.Uri> photos = new ArrayList<>();
    private PhotoPicker picker;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (isFinishing()) return;
        setContentView(R.layout.activity_report_crime);
        setupToolbar(findViewById(R.id.toolbar), getString(R.string.tile_report), true);
        location = new LocationHelper(this);
        picker = new PhotoPicker(this, uris -> {
            for (android.net.Uri u : uris) if (photos.size() < PhotoPicker.MAX) photos.add(u);
            if (photos.size() >= PhotoPicker.MAX) {
                Toast.makeText(this, getString(R.string.photo_limit, PhotoPicker.MAX), Toast.LENGTH_SHORT).show();
            }
            showPreviews();
        });
        findViewById(R.id.button_add_photos).setOnClickListener(v -> picker.show());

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
                Toast.makeText(ReportCrimeActivity.this, getString(R.string.location_tap_map, reason), Toast.LENGTH_LONG).show();
            }
        }));

        MaterialButton dateBtn = findViewById(R.id.button_date);
        MaterialButton timeBtn = findViewById(R.id.button_time);
        refreshWhen(dateBtn, timeBtn);
        dateBtn.setOnClickListener(v -> {
            MaterialDatePicker<Long> picker = MaterialDatePicker.Builder.datePicker()
                    .setTitleText(R.string.incident_date)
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
                    .setTitleText(R.string.incident_time).build();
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
            if (idx < 0) { Toast.makeText(this, R.string.choose_category, Toast.LENGTH_SHORT).show(); return; }
            if (desc.length() < 10) { description.setError(getString(R.string.describe_more)); return; }
            if (chosen == null) { Toast.makeText(this, R.string.mark_on_map, Toast.LENGTH_SHORT).show(); return; }
            LocalDateTime when = LocalDateTime.of(date, time);
            if (when.isAfter(LocalDateTime.now().plusMinutes(5))) { Toast.makeText(this, R.string.time_future, Toast.LENGTH_SHORT).show(); return; }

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
                    Toast.makeText(ReportCrimeActivity.this, getString(R.string.report_sent_to, body.stationName), Toast.LENGTH_LONG).show();
                    if (photos.isEmpty()) {
                        ReportDetailActivity.start(ReportCrimeActivity.this, body.id);
                        finish();
                        return;
                    }
                    Toast.makeText(ReportCrimeActivity.this, getString(R.string.photos_sending, photos.size()), Toast.LENGTH_SHORT).show();
                    PhotoPicker.uploadAll(ReportCrimeActivity.this, photos, part -> api().addReportPhoto(body.id, part), () -> {
                        ReportDetailActivity.start(ReportCrimeActivity.this, body.id);
                        finish();
                    });
                }
                @Override public void onError(int code, String message) {
                    super.onError(code, message);
                    submit.setEnabled(true);
                    show(progress, false);
                }
            });
        });
    }

    /** Small previews of the chosen photos; tap one to remove it. */
    private void showPreviews() {
        android.widget.LinearLayout row = findViewById(R.id.photo_previews);
        row.removeAllViews();
        int size = Ui.dp(this, 84);
        for (android.net.Uri u : new ArrayList<>(photos)) {
            android.widget.ImageView iv = new android.widget.ImageView(this);
            android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(size, size);
            lp.setMarginEnd(Ui.dp(this, 8));
            iv.setLayoutParams(lp);
            iv.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            iv.setBackgroundResource(R.drawable.bg_tile_icon);
            iv.setClipToOutline(true);
            iv.setContentDescription(getString(R.string.remove));
            Photos.WORK.execute(() -> {
                try {
                    android.graphics.BitmapFactory.Options b = new android.graphics.BitmapFactory.Options();
                    b.inJustDecodeBounds = true;
                    try (java.io.InputStream in = getContentResolver().openInputStream(u)) { android.graphics.BitmapFactory.decodeStream(in, null, b); }
                    android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
                    o.inSampleSize = Photos.sample(b.outWidth, b.outHeight, 240);
                    android.graphics.Bitmap bm;
                    try (java.io.InputStream in = getContentResolver().openInputStream(u)) { bm = android.graphics.BitmapFactory.decodeStream(in, null, o); }
                    runOnUiThread(() -> { if (bm != null) iv.setImageBitmap(bm); });
                } catch (Exception ignored) {
                    // preview only
                }
            });
            iv.setOnClickListener(v -> {
                photos.remove(u);
                showPreviews();
            });
            row.addView(iv);
        }
    }

    private int indexOf(String label) {
        for (int i = 0; i < categories.size(); i++) if (Ui.pretty(categories.get(i)).equals(label)) return i;
        return -1;
    }

    private void place(GeoPoint p) {
        chosen = p;
        session.setLastPoint(p.getLatitude(), p.getLongitude());
        if (pin == null) {
            pin = MapUtil.marker(map, p.getLatitude(), p.getLongitude(), MapUtil.dotIcon(this, getColor(R.color.rose_500), 22), getString(R.string.incident));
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
