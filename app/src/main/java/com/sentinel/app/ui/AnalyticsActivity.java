package com.sentinel.app.ui;

import android.os.Bundle;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.sentinel.app.R;
import com.sentinel.app.data.ApiCallback;
import com.sentinel.app.data.Models;
import com.sentinel.app.view.BarChartView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Department head: crime trends, station workload, and the trained models (with a retrain button). */
public class AnalyticsActivity extends BaseActivity {
    private SwipeRefreshLayout refresh;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (isFinishing()) return;
        setContentView(R.layout.activity_analytics);
        setupToolbar(findViewById(R.id.toolbar), getString(R.string.tile_analytics_models), true);
        refresh = findViewById(R.id.refresh);
        refresh.setOnRefreshListener(this::load);
        MaterialButton train = findViewById(R.id.button_train);
        show(train, hasRole("HEAD"));
        train.setOnClickListener(v -> confirmTrain());
        refresh.setRefreshing(true);
        load();
    }

    private void load() {
        api().overview().enqueue(new ApiCallback<Models.Overview>(this) {
            @Override public void onSuccess(Models.Overview o) { render(o); }
            @Override public void onFinally() { refresh.setRefreshing(false); }
        });
    }

    private void render(Models.Overview o) {
        GridLayout stats = findViewById(R.id.stats);
        stats.removeAllViews();
        stat(stats, String.format(Locale.US, "%,d", o.crimeRecords), getString(R.string.stat_records));
        stat(stats, String.valueOf(o.reportsPending), getString(R.string.stat_pending));
        stat(stats, String.valueOf(o.casesOpen), getString(R.string.stat_open));
        stat(stats, String.valueOf(o.casesClosed), getString(R.string.stat_closed));
        stat(stats, String.valueOf(o.officers), getString(R.string.stat_officers));
        stat(stats, String.valueOf(o.citizens), getString(R.string.stat_citizens));

        renderModel(o.model);

        BarChartView hour = findViewById(R.id.chart_hour);
        List<String> hl = new ArrayList<>();
        List<Double> hv = new ArrayList<>();
        for (int h = 0; h < 24; h++) {
            hl.add(String.valueOf(h));
            hv.add((double) o.byHour[h]);
        }
        hour.setData(hl, hv, false);
        hour.setLabelEvery(3);

        BarChartView dayChart = findViewById(R.id.chart_day);
        List<String> dl = new ArrayList<>();
        List<Double> dv = new ArrayList<>();
        for (int d = 0; d < 7; d++) {
            dl.add(getResources().getStringArray(R.array.days_short)[d]);
            dv.add((double) o.byDayOfWeek[d]);
        }
        dayChart.setData(dl, dv, false);

        BarChartView cat = findViewById(R.id.chart_category);
        List<String> cl = new ArrayList<>();
        List<Double> cv = new ArrayList<>();
        for (Models.NameCount c : o.byCategory) {
            cl.add(Ui.pretty(c.name));
            cv.add((double) c.count);
        }
        cat.setData(cl, cv, true);

        BarChartView month = findViewById(R.id.chart_month);
        List<String> ml = new ArrayList<>();
        List<Double> mv = new ArrayList<>();
        for (Models.NameCount m : o.byMonth) {
            ml.add(m.name.length() >= 7 ? m.name.substring(5) : m.name);
            mv.add((double) m.count);
        }
        month.setData(ml, mv, false);

        LinearLayout st = findViewById(R.id.stations);
        st.removeAllViews();
        for (Models.StationStat s : o.stations) {
            TextView t = new TextView(this);
            t.setText(getString(R.string.station_stat,
                    s.name, s.openCases, s.closedCases, s.officers, s.pendingReports));
            t.setTextColor(getColor(R.color.text_primary));
            int p = Ui.dp(this, 10);
            t.setPadding(p, p, p, p);
            st.addView(t);
        }
    }

    private void renderModel(Models.ModelSummary m) {
        TextView model = findViewById(R.id.model);
        BarChartView k = findViewById(R.id.chart_k);
        if (m == null) {
            model.setText(R.string.no_model);
            return;
        }
        String text = getString(R.string.model_summary,
                m.version, Ui.time(m.trainedAt), m.trainedBy, m.trainingMillis / 1000.0,
                m.trainedRecords, m.weeksOfData, Ui.time(m.dataFrom), Ui.time(m.dataTo),
                m.k, m.silhouette, m.forecastMae, m.baselineMae, m.testCrimes, m.improvementPct);
        model.setText(text);
        Map<String, Double> curve = m.kInertia != null && !m.kInertia.isEmpty() ? m.kInertia : m.kScores;
        if (curve != null && !curve.isEmpty()) {
            List<String> kl = new ArrayList<>();
            List<Double> kv = new ArrayList<>();
            int idx = 0, hi = -1;
            for (Map.Entry<String, Double> e : curve.entrySet()) {
                kl.add(e.getKey());
                kv.add(Math.max(0, e.getValue()));
                if (e.getKey().equals(String.valueOf(m.k))) hi = idx;
                idx++;
            }
            k.setData(kl, kv, false);
            k.setHighlight(hi);
        }
    }

    private void confirmTrain() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.retrain_title)
                .setMessage(R.string.retrain_message)
                .setPositiveButton(R.string.retrain, (d, w) -> train())
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void train() {
        MaterialButton b = findViewById(R.id.button_train);
        b.setEnabled(false);
        b.setText(R.string.training);
        show(findViewById(R.id.progress), true);
        api().train().enqueue(new ApiCallback<Models.ModelSummary>(this) {
            @Override public void onSuccess(Models.ModelSummary m) {
                Toast.makeText(AnalyticsActivity.this, getString(R.string.model_trained, m.version, m.k), Toast.LENGTH_LONG).show();
                load();
            }
            @Override public void onFinally() {
                b.setEnabled(true);
                b.setText(R.string.retrain_models_on_all_records);
                show(findViewById(R.id.progress), false);
            }
        });
    }

    private void stat(GridLayout grid, String value, String label) {
        MaterialCardView card = new MaterialCardView(this);
        card.setCardBackgroundColor(getColor(R.color.navy_800));
        card.setRadius(Ui.dp(this, 16));
        card.setStrokeWidth(0);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 14);
        box.setPadding(p, p, p, p);
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(24);
        v.setTextColor(getColor(R.color.cyan_400));
        v.setTypeface(v.getTypeface(), android.graphics.Typeface.BOLD);
        TextView l = new TextView(this);
        l.setText(label);
        l.setTextSize(12);
        l.setTextColor(getColor(R.color.text_secondary));
        box.addView(v);
        box.addView(l);
        card.addView(box);
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = 0;
        lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
        int m = Ui.dp(this, 4);
        lp.setMargins(m, m, m, m);
        grid.addView(card, lp);
    }
}
