package com.sentinel.app.ui;

import android.os.Bundle;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.sentinel.app.R;
import com.sentinel.app.data.ApiCallback;
import com.sentinel.app.data.Models;

import java.util.List;

/** Officer: own cases. Supervisor: the station's. Head / admin: all. */
public class CasesActivity extends ListActivity<Models.Case> {
    private String filter = "ACTIVE";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (isFinishing()) return;
        show(findViewById(R.id.filter_scroll), true);
        ChipGroup group = findViewById(R.id.filters);
        group.setSingleSelection(true);
        group.setSelectionRequired(true);
        String[][] options = {{"ACTIVE", getString(R.string.filter_active)}, {"", getString(R.string.filter_all)}, {"CLOSED", getString(R.string.filter_closed)}};
        for (String[] o : options) {
            Chip c = new Chip(this);
            c.setText(o[1]);
            c.setCheckable(true);
            c.setChecked(o[0].equals(filter));
            c.setOnClickListener(v -> {
                filter = o[0];
                refresh.setRefreshing(true);
                load();
            });
            group.addView(c);
        }
    }

    @Override
    protected String title() {
        return getString(hasRole("OFFICER") ? R.string.tile_my_cases : hasRole("SUPERVISOR") ? R.string.tile_station_cases : R.string.tile_all_cases);
    }

    @Override protected String emptyText() { return "No cases here."; }

    @Override
    protected void bind(RowAdapter.Holder h, Models.Case c) {
        h.title.setText(c.caseNumber + "  " + Ui.pretty(c.category));
        Ui.pill(h.pill, Ui.pretty(c.priority), Ui.priorityColor(this, c.priority));
        h.subtitle.setText(c.title);
        h.meta.setText((c.officerName != null ? c.officerName : getString(R.string.unassigned)) + "  ·  " + c.stationName
                + "\n" + getString(R.string.updated_at, Ui.time(c.updatedAt)));
        h.pill2.setVisibility(android.view.View.VISIBLE);
        Ui.pill(h.pill2, Ui.pretty(c.status), Ui.statusColor(this, c.status));
    }

    @Override
    protected void open(Models.Case c) { CaseDetailActivity.start(this, c.id); }

    @Override
    protected void load() {
        api().cases(filter.isEmpty() ? null : filter).enqueue(new ApiCallback<List<Models.Case>>(this) {
            @Override public void onSuccess(List<Models.Case> body) { showItems(body); }
            @Override public void onFinally() { refresh.setRefreshing(false); }
        });
    }
}
