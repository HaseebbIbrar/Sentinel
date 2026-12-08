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
    private PhotoSection photoSection;

    public static void start(Context c, long id) {
        c.startActivity(new Intent(c, CaseDetailActivity.class).putExtra("id", id));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (isFinishing()) return;
        setContentView(R.layout.activity_case_detail);
        setupToolbar(findViewById(R.id.toolbar), getString(R.string.type_case), true);
        id = getIntent().getLongExtra("id", -1);
        map = findViewById(R.id.map);
        MapUtil.setup(map, MapUtil.DEFAULT_CENTER, 15.5);
        MapUtil.keepTouches(map);

        findViewById(R.id.button_assign).setOnClickListener(v -> chooseOfficer());
        findViewById(R.id.button_similar).setOnClickListener(v -> findSimilar());
        findViewById(R.id.button_note).setOnClickListener(v -> addNote());
        photoSection = new PhotoSection(this, () -> api().casePhotos(id), part -> api().addCasePhoto(id, part));
        load();
    }

    private void load() {
        show(findViewById(R.id.progress), true);
        api().caseById(id).enqueue(new ApiCallback<Models.Case>(this) {
            @Override public void onSuccess(Models.Case c) { render(c); }
            @Override public void onFinally() { show(findViewById(R.id.progress), false); }
        });
        loadNotes();
        photoSection.reload();
    }

    private void render(Models.Case c) {
        current = c;
        if (getSupportActionBar() != null) getSupportActionBar().setTitle(c.caseNumber);
        Ui.pill(findViewById(R.id.priority), getString(R.string.priority_label, Ui.pretty(c.priority)), Ui.priorityColor(this, c.priority));
        Ui.pill(findViewById(R.id.status), Ui.pretty(c.status), Ui.statusColor(this, c.status));
        ((TextView) findViewById(R.id.title)).setText(c.title);
        StringBuilder meta = new StringBuilder();
        meta.append(Ui.pretty(c.category)).append("  ·  ").append(c.stationName);
        meta.append("\n").append(getString(R.string.happened_at, Ui.time(c.occurredAt)));
        meta.append("\n").append(getString(R.string.opened_at, Ui.time(c.createdAt)));
        if (c.reporterName != null) meta.append("\n").append(getString(R.string.reported_by, c.reporterName));
        if (c.zoneIndex != null) meta.append("\n").append(getString(R.string.hotspot_zone_n, c.zoneIndex + 1));
        if (c.riskPercentile != null) meta.append(" · ").append(getString(R.string.forecast_risk_pct, Ui.ordinal(c.riskPercentile)));
        if (c.closedAt != null) meta.append("\n").append(getString(R.string.closed_at, Ui.time(c.closedAt)));
        ((TextView) findViewById(R.id.meta)).setText(meta);
        ((TextView) findViewById(R.id.description)).setText(c.description);

        map.getOverlays().clear();
        map.getOverlays().add(MapUtil.marker(map, c.latitude, c.longitude, MapUtil.dotIcon(this, Ui.priorityColor(this, c.priority), 22), c.title));
        map.getController().setCenter(new GeoPoint(c.latitude, c.longitude));
        map.invalidate();

        ((TextView) findViewById(R.id.officer)).setText(c.officerName != null
                ? c.officerName + (c.officerBadge != null ? "  (" + c.officerBadge + ")" : "") : getString(R.string.not_assigned));
        boolean manager = hasRole("SUPERVISOR", "HEAD");
        boolean closed = c.status.startsWith("CLOSED");
        show(findViewById(R.id.button_assign), manager && !closed);
        ((TextView) findViewById(R.id.button_assign)).setText(c.officerId == null ? R.string.assign : R.string.reassign);
        buildStatusActions(c, manager, closed);
        photoSection.setCanAdd(hasRole("OFFICER", "SUPERVISOR", "HEAD") && !closed);
    }

    private void buildStatusActions(Models.Case c, boolean manager, boolean closed) {
        ChipGroup group = findViewById(R.id.status_actions);
        group.removeAllViews();
        boolean canAct = hasRole("OFFICER", "SUPERVISOR", "HEAD");
        if (!canAct) return;
        String[][] actions = closed
                ? (manager ? new String[][]{{"OPEN", getString(R.string.reopen)}} : new String[0][])
                : new String[][]{{"IN_PROGRESS", getString(R.string.v_in_progress)}, {"CLOSED_SOLVED", getString(R.string.close_solved)},
                        {"CLOSED_UNSOLVED", getString(R.string.close_unsolved)}};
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
        note.setHint(R.string.note_optional);
        int pad = Ui.dp(this, 20);
        note.setPadding(pad, pad, pad, pad);
        new MaterialAlertDialogBuilder(this)
                .setTitle(label + (Lang.isUrdu() ? "؟" : "?"))
                .setView(note)
                .setPositiveButton(R.string.confirm, (d, w) -> api().setStatus(id, new Models.StatusChange(status, note.getText().toString().trim()))
                        .enqueue(new ApiCallback<Models.Case>(this) {
                            @Override public void onSuccess(Models.Case c) {
                                render(c);
                                loadNotes();
                            }
                        }))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void chooseOfficer() {
        if (current == null) return;
        api().officers(current.stationId).enqueue(new ApiCallback<List<Models.User>>(this) {
            @Override public void onSuccess(List<Models.User> officers) {
                if (officers.isEmpty()) {
                    Toast.makeText(CaseDetailActivity.this, R.string.no_officers, Toast.LENGTH_LONG).show();
                    return;
                }
                String[] names = new String[officers.size()];
                for (int i = 0; i < officers.size(); i++) {
                    Models.User o = officers.get(i);
                    names[i] = o.fullName + (o.badgeNumber != null ? "  ·  " + o.badgeNumber : "");
                }
                new MaterialAlertDialogBuilder(CaseDetailActivity.this)
                        .setTitle(R.string.assign_to)
                        .setItems(names, (d, which) -> api().assign(id, new Models.Assign(officers.get(which).id))
                                .enqueue(new ApiCallback<Models.Case>(CaseDetailActivity.this) {
                                    @Override public void onSuccess(Models.Case c) {
                                        render(c);
                                        loadNotes();
                                        Toast.makeText(CaseDetailActivity.this, getString(R.string.assigned_to, c.officerName), Toast.LENGTH_SHORT).show();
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
                    TextView t = row(getString(R.string.similar_row, s.source, s.reference, Ui.time(s.occurredAt), s.distanceMeters, s.daysApart, s.similarity * 100,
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
                if (notes.isEmpty()) box.addView(row(getString(R.string.no_notes)));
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

    // ------------------------------------------------------------------ PDF export

    private static final int MENU_PDF = 1;

    @Override
    public boolean onCreateOptionsMenu(android.view.Menu menu) {
        menu.add(0, MENU_PDF, 0, R.string.export_pdf).setIcon(R.drawable.ic_pdf)
                .setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@androidx.annotation.NonNull android.view.MenuItem item) {
        if (item.getItemId() == MENU_PDF) {
            exportPdf();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void exportPdf() {
        if (current == null) return;
        show(findViewById(R.id.progress), true);
        Toast.makeText(this, R.string.pdf_making, Toast.LENGTH_SHORT).show();
        Models.Case c = current;
        com.sentinel.app.data.ApiService api = api();
        Photos.WORK.execute(() -> {
            try {
                CasePdf.Data d = new CasePdf.Data();
                d.c = c;
                d.notes = body(api.notes(id).execute());
                d.similar = body(api.similar(id).execute());
                Models.HotspotMap hm = body(api.hotspots().execute());
                d.zones = hm != null ? hm.zones : null;
                d.stations = body(api.stations().execute());
                d.photos = new java.util.ArrayList<>();
                d.photoInfo = new java.util.ArrayList<>();
                List<Models.Photo> ph = body(api.casePhotos(id).execute());
                if (ph != null) {
                    for (Models.Photo p : ph) {
                        if (d.photos.size() >= 6) break;
                        android.graphics.Bitmap b = Photos.loadNow(api, p.id, 900);
                        if (b != null) {
                            d.photos.add(b);
                            d.photoInfo.add(p);
                        }
                    }
                }
                java.io.File f = CasePdf.write(this, d);
                runOnUiThread(() -> {
                    show(findViewById(R.id.progress), false);
                    if (!isFinishing()) pdfReady(f);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    show(findViewById(R.id.progress), false);
                    Toast.makeText(this, getString(R.string.pdf_failed, String.valueOf(e.getMessage())), Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private static <T> T body(retrofit2.Response<T> r) { return r.isSuccessful() ? r.body() : null; }

    private void pdfReady(java.io.File f) {
        android.net.Uri uri = androidx.core.content.FileProvider.getUriForFile(this,
                com.sentinel.app.BuildConfig.APPLICATION_ID + ".files", f);
        MaterialAlertDialogBuilder b = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.pdf_ready)
                .setMessage(getString(R.string.pdf_ready_msg, f.getName()))
                .setPositiveButton(R.string.pdf_open, (dlg, w) -> {
                    Intent view = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    try {
                        startActivity(view);
                    } catch (android.content.ActivityNotFoundException e) {
                        Toast.makeText(this, R.string.no_pdf_app, Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton(R.string.pdf_share, (dlg, w) -> {
                    Intent send = new Intent(Intent.ACTION_SEND).setType("application/pdf")
                            .putExtra(Intent.EXTRA_STREAM, uri)
                            .putExtra(Intent.EXTRA_SUBJECT, f.getName())
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(Intent.createChooser(send, getString(R.string.pdf_share)));
                });
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            b.setNeutralButton(R.string.pdf_save, (dlg, w) -> saveToDownloads(f));
        }
        b.show();
    }

    @androidx.annotation.RequiresApi(29)
    private void saveToDownloads(java.io.File f) {
        android.content.ContentValues v = new android.content.ContentValues();
        v.put(android.provider.MediaStore.Downloads.DISPLAY_NAME, f.getName());
        v.put(android.provider.MediaStore.Downloads.MIME_TYPE, "application/pdf");
        v.put(android.provider.MediaStore.Downloads.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS + "/Sentinel");
        android.net.Uri out = getContentResolver().insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
        if (out == null) {
            Toast.makeText(this, getString(R.string.pdf_failed, "storage"), Toast.LENGTH_LONG).show();
            return;
        }
        try (java.io.InputStream in = new java.io.FileInputStream(f);
             java.io.OutputStream os = getContentResolver().openOutputStream(out)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
            Toast.makeText(this, R.string.pdf_saved, Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, getString(R.string.pdf_failed, String.valueOf(e.getMessage())), Toast.LENGTH_LONG).show();
        }
    }
}
