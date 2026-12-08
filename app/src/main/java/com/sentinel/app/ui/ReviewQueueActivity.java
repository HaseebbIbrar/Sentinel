package com.sentinel.app.ui;

import com.sentinel.app.R;
import com.sentinel.app.data.ApiCallback;
import com.sentinel.app.data.Models;

import java.util.List;

/** Supervisor / head: citizen reports waiting to be verified or rejected, oldest first. */
public class ReviewQueueActivity extends ListActivity<Models.Report> {

    @Override protected String title() { return "Review reports"; }

    @Override protected String emptyText() { return "No reports waiting for review."; }

    @Override
    protected void bind(RowAdapter.Holder h, Models.Report r) {
        h.title.setText(Ui.pretty(r.category));
        if (r.riskLevel != null) Ui.pill(h.pill, getString(R.string.risk_level_short, Ui.pretty(r.riskLevel)), Ui.levelColor(this, r.riskLevel));
        else Ui.pill(h.pill, getString(R.string.no_forecast), Ui.levelColor(this, null));
        h.subtitle.setText(r.description);
        h.meta.setText(Ui.time(r.occurredAt) + "  ·  " + getString(R.string.by_name, r.reporterName)
                + (r.stationName != null ? "  ·  " + r.stationName : ""));
    }

    @Override
    protected void open(Models.Report r) { ReportDetailActivity.start(this, r.id); }

    @Override
    protected void load() {
        api().reviewQueue().enqueue(new ApiCallback<List<Models.Report>>(this) {
            @Override public void onSuccess(List<Models.Report> body) { showItems(body); }
            @Override public void onFinally() { refresh.setRefreshing(false); }
        });
    }
}
