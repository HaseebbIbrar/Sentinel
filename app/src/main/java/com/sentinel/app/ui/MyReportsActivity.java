package com.sentinel.app.ui;

import android.content.Intent;
import android.os.Bundle;

import com.sentinel.app.R;
import com.sentinel.app.data.ApiCallback;
import com.sentinel.app.data.Models;

import java.util.List;

public class MyReportsActivity extends ListActivity<Models.Report> {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (isFinishing()) return;
        fab.setText(R.string.tile_report);
        fab.setIconResource(R.drawable.ic_add);
        show(fab, true);
        fab.setOnClickListener(v -> startActivity(new Intent(this, ReportCrimeActivity.class)));
    }

    @Override protected String title() { return getString(R.string.tile_my_reports); }

    @Override protected String emptyText() { return getString(R.string.my_reports_empty); }

    @Override
    protected void bind(RowAdapter.Holder h, Models.Report r) {
        h.title.setText(Ui.pretty(r.category));
        Ui.pill(h.pill, Ui.pretty(r.status), Ui.statusColor(this, r.status));
        h.subtitle.setText(r.description);
        String meta = Ui.time(r.createdAt) + (r.stationName != null ? "  ·  " + r.stationName : "");
        if (r.reviewNote != null && !r.reviewNote.isEmpty()) meta += "\n" + getString(R.string.station_note, r.reviewNote);
        h.meta.setText(meta);
    }

    @Override
    protected void open(Models.Report r) { ReportDetailActivity.start(this, r.id); }

    @Override
    protected void load() {
        api().myReports().enqueue(new ApiCallback<List<Models.Report>>(this) {
            @Override public void onSuccess(List<Models.Report> body) { showItems(body); }
            @Override public void onFinally() { refresh.setRefreshing(false); }
        });
    }
}
