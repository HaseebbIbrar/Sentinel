package com.sentinel.app.ui;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.sentinel.app.R;
import com.sentinel.app.data.ApiCallback;
import com.sentinel.app.data.Models;

import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;

public class ReportDetailActivity extends BaseActivity {
    private long id;
    private MapView map;
    private PhotoSection photoSection;

    public static void start(Context c, long id) {
        c.startActivity(new Intent(c, ReportDetailActivity.class).putExtra("id", id));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (isFinishing()) return;
        setContentView(R.layout.activity_report_detail);
        setupToolbar(findViewById(R.id.toolbar), getString(R.string.type_report), true);
        id = getIntent().getLongExtra("id", -1);
        map = findViewById(R.id.map);
        MapUtil.setup(map, MapUtil.DEFAULT_CENTER, 15.5);
        MapUtil.keepTouches(map);
        photoSection = new PhotoSection(this, () -> api().reportPhotos(id), part -> api().addReportPhoto(id, part));
        load();
    }

    private void load() {
        show(findViewById(R.id.progress), true);
        api().report(id).enqueue(new ApiCallback<Models.Report>(this) {
            @Override public void onSuccess(Models.Report r) { render(r); }
            @Override public void onFinally() { show(findViewById(R.id.progress), false); }
        });
        photoSection.reload();
    }

    private void render(Models.Report r) {
        ((TextView) findViewById(R.id.category)).setText(Ui.pretty(r.category));
        Ui.pill(findViewById(R.id.status), Ui.pretty(r.status), Ui.statusColor(this, r.status));
        String meta = getString(R.string.report_number, r.id) + "\n" + getString(R.string.happened_at, Ui.time(r.occurredAt))
                + "\n" + getString(R.string.reported_at, Ui.time(r.createdAt))
                + "\n" + getString(R.string.reported_by, r.reporterName + (r.reporterPhone != null ? " (" + r.reporterPhone + ")" : ""))
                + (r.address != null ? "\n" + getString(R.string.at_place, r.address) : "")
                + (r.stationName != null ? "\n" + getString(R.string.station_name, r.stationName) : "");
        ((TextView) findViewById(R.id.meta)).setText(meta);
        ((TextView) findViewById(R.id.description)).setText(r.description);

        GeoPoint p = new GeoPoint(r.latitude, r.longitude);
        map.getOverlays().clear();
        map.getOverlays().add(MapUtil.marker(map, r.latitude, r.longitude, MapUtil.dotIcon(this, getColor(R.color.rose_500), 22), getString(R.string.incident)));
        map.getController().setCenter(p);
        map.invalidate();

        TextView risk = findViewById(R.id.risk);
        if (r.riskLevel != null) {
            risk.setText(getString(R.string.report_forecast, Ui.pretty(r.riskLevel), Ui.ordinal(r.riskPercentile)));
            risk.setTextColor(Ui.levelColor(this, r.riskLevel));
        } else {
            risk.setText(R.string.outside_area);
        }

        TextView review = findViewById(R.id.review);
        show(review, r.reviewNote != null && !r.reviewNote.isEmpty());
        if (r.reviewNote != null) review.setText(getString(R.string.station_note, r.reviewNote));

        // the reporter can add more evidence while the report is open; reviewers can too
        photoSection.setCanAdd(!"REJECTED".equals(r.status) && !hasRole("ADMIN", "OFFICER"));
        boolean staff = hasRole("SUPERVISOR", "HEAD");
        show(findViewById(R.id.actions), staff && "SUBMITTED".equals(r.status));
        findViewById(R.id.button_verify).setOnClickListener(v -> review(true));
        findViewById(R.id.button_reject).setOnClickListener(v -> review(false));
        boolean canOpenCase = r.caseId != null && hasRole("SUPERVISOR", "HEAD", "OFFICER", "ADMIN");
        show(findViewById(R.id.button_case), canOpenCase);
        if (canOpenCase) findViewById(R.id.button_case).setOnClickListener(v -> CaseDetailActivity.start(this, r.caseId));
    }

    private void review(boolean verify) {
        EditText note = new EditText(this);
        note.setHint(verify ? R.string.verify_note_hint : R.string.reject_reason_hint);
        int pad = Ui.dp(this, 20);
        note.setPadding(pad, pad, pad, pad);
        new MaterialAlertDialogBuilder(this)
                .setTitle(verify ? R.string.verify_title : R.string.reject_title)
                .setMessage(verify ? R.string.verify_message : R.string.reject_message)
                .setView(note)
                .setPositiveButton(verify ? R.string.verify : R.string.reject, (d, w) -> {
                    Models.Review body = new Models.Review(note.getText().toString().trim());
                    ApiCallback<Models.Report> cb = new ApiCallback<Models.Report>(this) {
                        @Override public void onSuccess(Models.Report r) {
                            Toast.makeText(ReportDetailActivity.this, verify ? R.string.verified_done : R.string.rejected_done, Toast.LENGTH_SHORT).show();
                            render(r);
                        }
                    };
                    if (verify) api().verify(id, body).enqueue(cb); else api().reject(id, body).enqueue(cb);
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    @Override protected void onResume() { super.onResume(); if (map != null) map.onResume(); }

    @Override protected void onPause() { if (map != null) map.onPause(); super.onPause(); }
}
