package com.sentinel.app.ui;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.sentinel.app.R;
import com.sentinel.app.data.ApiCallback;
import com.sentinel.app.data.Models;

import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;

import java.util.List;
import java.util.Locale;

/** Case file: details, assignment, status, crime-series check, and the notes log. */
public class CaseDetailActivity extends BaseActivity {
    private long id;
    private Models.Case current;
    private MapView map;

    public static void start(Context c, long id) {
        c.startActivity(new Intent(c, CaseDetailActivity.class).putExtra("id", id));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (isFinishing()) return;
        setContentView(R.layout.activity_case_detail);
        setupToolbar(findViewById(R.id.toolbar), "Case", true);
        id = getIntent().getLongExtra("id", -1);
        map = findViewById(R.id.map);
        MapUtil.setup(map, MapUtil.DEFAULT_CENTER, 15.5);
        MapUtil.keepTouches(map);

        findViewById(R.id.button_assign).setOnClickListener(v -> chooseOfficer());
        findViewById(R.id.button_similar).setOnClickListener(v -> findSimilar());
        findViewById(R.id.button_note).setOnClickListener(v -> addNote());
        load();
    }

    private void load() {
        show(findViewById(R.id.progress), true);
        api().caseById(id).enqueue(new ApiCallback<Models.Case>(this) {
            @Override public void onSuccess(Models.Case c) { render(c); }
            @Override public void onFinally() { show(findViewById(R.id.progress), false); }
        });
        loadNotes();
    }

    private void render(Models.Case c) {
        current = c;
        if (getSupportActionBar() != null) getSupportActionBar().setTitle(c.caseNumber);
        Ui.pill(findViewById(R.id.priority), Ui.pretty(c.priority) + " priority", Ui.priorityColor(this, c.priority));
        Ui.pill(findViewById(R.id.status), Ui.pretty(c.status), Ui.statusColor(this, c.status));
        ((TextView) findViewById(R.id.title)).setText(c.title);
        StringBuilder meta = new StringBuilder();
        meta.append(Ui.pretty(c.category)).append("  ·  ").append(c.stationName);
        meta.append("\nHappened: ").append(Ui.time(c.occurredAt));
        meta.append("\nOpened: ").append(Ui.time(c.createdAt));
        if (c.reporterName != null) meta.append("\nReported by: ").append(c.reporterName);
        if (c.zoneIndex != null) meta.append("\nHotspot zone ").append(c.zoneIndex + 1);
        if (c.riskPercentile != null) meta.append(String.format(Locale.US, " · forecast risk %s percentile", Ui.ordinal(c.riskPercentile)));
        if (c.closedAt != null) meta.append("\nClosed: ").append(Ui.time(c.closedAt));
        ((TextView) findViewById(R.id.meta)).setText(meta);
        ((TextView) findViewById(R.id.description)).setText(c.description);

        map.getOverlays().clear();
        map.getOverlays().add(MapUtil.marker(map, c.latitude, c.longitude, MapUtil.dotIcon(this, Ui.priorityColor(this, c.priority), 22), c.title));
        map.getController().setCenter(new GeoPoint(c.latitude, c.longitude));
        map.invalidate();

        ((TextView) findViewById(R.id.officer)).setText(c.officerName != null
                ? c.officerName + (c.officerBadge != null ? "  (" + c.officerBadge + ")" : "") : "Not assigned yet");
        boolean manager = hasRole("SUPERVISOR", "HEAD");
        boolean closed = c.status.startsWith("CLOSED");
        show(findViewById(R.id.button_assign), manager && !closed);
        ((TextView) findViewById(R.id.button_assign)).setText(c.officerId == null ? "Assign" : "Reassign");
        buildStatusActions(c, manager, closed);
    }

    private void buildStatusActions(Models.Case c, boolean manager, boolean closed) {
        ChipGroup group = findViewById(R.id.status_actions);
        group.removeAllViews();
        boolean canAct = hasRole("OFFICER", "SUPERVISOR", "HEAD");
        if (!canAct) return;
        String[][] actions = closed
                ? (manager ? new String[][]{{"OPEN", "Reopen"}} : new String[0][])
                : new String[][]{{"IN_PROGRESS", "In progress"}, {"CLOSED_SOLVED", "Close: solved"}, {"CLOSED_UNSOLVED", "Close: unsolved"}};
        for (String[] a : actions) {
            if (a[0].equals(c.status)) continue;
            Chip chip = new Chip(this);
            chip.setText(a[1]);
            chip.setOnClickListener(v -> changeStatus(a[0], a[1]));
            group.addView(chip);
        }
    }

    private void changeStatus(String status, String label) {
        EditText note = new EditText(this);
        note.setHint("Note (optional)");
        int pad = Ui.dp(this, 20);
        note.setPadding(pad, pad, pad, pad);
        new MaterialAlertDialogBuilder(this)
                .setTitle(label + "?")
                .setView(note)
                .setPositiveButton("Confirm", (d, w) -> api().setStatus(id, new Models.StatusChange(status, note.getText().toString().trim()))
                        .enqueue(new ApiCallback<Models.Case>(this) {
                            @Override public void onSuccess(Models.Case c) {
                                render(c);
                                loadNotes();
                            }
                        }))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void chooseOfficer() {
        if (current == null) return;
        api().officers(current.stationId).enqueue(new ApiCallback<List<Models.User>>(this) {
            @Override public void onSuccess(List<Models.User> officers) {
                if (officers.isEmpty()) {
                    Toast.makeText(CaseDetailActivity.this, "No active officers at this station", Toast.LENGTH_LONG).show();
                    return;
                }
                String[] names = new String[officers.size()];
                for (int i = 0; i < officers.size(); i++) {
                    Models.User o = officers.get(i);
                    names[i] = o.fullName + (o.badgeNumber != null ? "  ·  " + o.badgeNumber : "");
                }
                new MaterialAlertDialogBuilder(CaseDetailActivity.this)
                        .setTitle("Assign to")
                        .setItems(names, (d, which) -> api().assign(id, new Models.Assign(officers.get(which).id))
                                .enqueue(new ApiCallback<Models.Case>(CaseDetailActivity.this) {
                                    @Override public void onSuccess(Models.Case c) {
                                        render(c);
                                        loadNotes();
                                        Toast.makeText(CaseDetailActivity.this, "Assigned to " + c.officerName, Toast.LENGTH_SHORT).show();
                                    }
                                }))
                        .show();
            }
        });
    }

    private void findSimilar() {
        show(findViewById(R.id.progress), true);
        api().similar(id).enqueue(new ApiCallback<Models.SimilarResult>(this) {
            @Override public void onSuccess(Models.SimilarResult r) {
                TextView summary = findViewById(R.id.similar_summary);
                show(summary, true);
                summary.setText(r.summary);
                summary.setTextColor(getColor(r.possibleSeries ? R.color.risk_high : R.color.text_primary));
                LinearLayout list = findViewById(R.id.similar_list);
                list.removeAllViews();
                for (Models.SimilarCrime s : r.matches) {
                    TextView t = row(String.format(Locale.US, "%s  %s\n%s · %.0f m away · %.1f days apart · match %.0f%%%s",
                            s.source, s.reference, Ui.time(s.occurredAt), s.distanceMeters, s.daysApart, s.similarity * 100,
                            s.description != null ? "\n" + s.description : ""));
                    list.addView(t);
                }
            }
            @Override public void onFinally() { show(findViewById(R.id.progress), false); }
        });
    }

    private void loadNotes() {
        api().notes(id).enqueue(new ApiCallback<List<Models.Note>>(this) {
            @Override public void onSuccess(List<Models.Note> notes) {
                LinearLayout box = findViewById(R.id.notes);
                box.removeAllViews();
                if (notes.isEmpty()) box.addView(row("No notes yet."));
                for (Models.Note n : notes) {
                    box.addView(row(n.authorName + "  ·  " + HomeActivity.roleLabel(n.authorRole) + "  ·  " + Ui.time(n.createdAt) + "\n" + n.text));
                }
            }
        });
    }

    private void addNote() {
        TextInputEditText input = findViewById(R.id.input_note);
        String text = LoginActivity.text(input);
        if (text.isEmpty()) return;
        api().addNote(id, new Models.NoteRequest(text)).enqueue(new ApiCallback<Models.Note>(this) {
            @Override public void onSuccess(Models.Note n) {
                input.setText("");
                loadNotes();
            }
        });
    }

    private TextView row(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(getColor(R.color.text_primary));
        t.setBackgroundColor(getColor(R.color.navy_800));
        int p = Ui.dp(this, 12);
        t.setPadding(p, p, p, p);
        t.setLineSpacing(0, 1.15f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 6);
        t.setLayoutParams(lp);
        return t;
    }

    @Override protected void onResume() { super.onResume(); if (map != null) map.onResume(); }

    @Override protected void onPause() { if (map != null) map.onPause(); super.onPause(); }
}
