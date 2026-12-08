package com.sentinel.app.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import com.sentinel.app.data.Models;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Builds a case report as a PDF with Android's own PdfDocument (no library): details, a to-scale location
 * sketch with the nearby hotspot zones and stations, every note, the crime-series matches and the photos.
 * The document is in English, as an official case file.
 */
final class CasePdf {
    private static final int W = 595, H = 842, M = 40; // A4 in points
    private static final int NAVY = Color.rgb(7, 17, 31), CYAN = Color.rgb(8, 145, 178), GREY = Color.rgb(90, 104, 122),
            LINE = Color.rgb(215, 222, 230), TEXT = Color.rgb(20, 28, 40);

    static final class Data {
        Models.Case c;
        List<Models.Note> notes;
        Models.SimilarResult similar;
        List<Models.Hotspot> zones;
        List<Models.Station> stations;
        List<Bitmap> photos;
        List<Models.Photo> photoInfo;
    }

    private final Context ctx;
    private final PdfDocument doc = new PdfDocument();
    private PdfDocument.Page page;
    private Canvas cv;
    private int y, pageNo;
    private final String caseNumber;
    private final TextPaint body = paint(10, TEXT, false), small = paint(8.5f, GREY, false), bold = paint(10, TEXT, true),
            h2 = paint(13, NAVY, true);

    private CasePdf(Context ctx, String caseNumber) {
        this.ctx = ctx;
        this.caseNumber = caseNumber;
    }

    static File write(Context ctx, Data d) throws IOException {
        CasePdf p = new CasePdf(ctx, d.c.caseNumber);
        p.build(d);
        File dir = new File(ctx.getCacheDir(), "shared");
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("can't create cache folder");
        File f = new File(dir, "Case-" + d.c.caseNumber + ".pdf");
        try (FileOutputStream out = new FileOutputStream(f)) {
            p.doc.writeTo(out);
        } finally {
            p.doc.close();
        }
        return f;
    }

    // ------------------------------------------------------------------ layout

    private void build(Data d) {
        Models.Case c = d.c;
        newPage();
        // title band
        Paint band = new Paint();
        band.setColor(NAVY);
        cv.drawRect(0, 0, W, 92, band);
        cv.drawText("SENTINEL · CASE REPORT", M, 34, paint(10, Color.rgb(103, 232, 249), true));
        cv.drawText(c.caseNumber, M, 64, paint(22, Color.WHITE, true));
        TextPaint gen = paint(8.5f, Color.rgb(143, 166, 191), false);
        String generated = "Generated " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.US));
        cv.drawText(generated, W - M - gen.measureText(generated), 64, gen);
        y = 112;

        text(c.title, paint(15, TEXT, true), 0);
        y += 4;
        String[][] rows = {
                {"Category", Ui.prettyEn(c.category)},
                {"Priority", Ui.prettyEn(c.priority)},
                {"Status", Ui.prettyEn(c.status)},
                {"Station", nz(c.stationName)},
                {"Investigator", c.officerName != null ? c.officerName + (c.officerBadge != null ? " (" + c.officerBadge + ")" : "") : "Not assigned"},
                {"Happened", Ui.time(c.occurredAt)},
                {"Opened", Ui.time(c.createdAt)},
                {"Closed", c.closedAt != null ? Ui.time(c.closedAt) : "-"},
                {"Reported by", nz(c.reporterName)},
                {"Location", String.format(Locale.US, "%.5f, %.5f", c.latitude, c.longitude)},
                {"Hotspot zone", c.zoneIndex != null ? "Zone " + (c.zoneIndex + 1) : "Outside the zones"},
                {"Forecast risk", c.riskPercentile != null ? Ui.ordinalEn(c.riskPercentile) + " percentile when the case was opened" : "-"}};
        for (int i = 0; i < rows.length; i += 2) {
            ensure(18);
            kv(rows[i][0], rows[i][1], M);
            if (i + 1 < rows.length) kv(rows[i + 1][0], rows[i + 1][1], M + (W - 2 * M) / 2);
            y += 16;
        }

        section("Description");
        text(nz(c.description), body, 0);

        section("Location sketch");
        drawMap(d);

        section("Case notes (" + (d.notes == null ? 0 : d.notes.size()) + ")");
        if (d.notes == null || d.notes.isEmpty()) text("No notes.", small, 0);
        else for (Models.Note n : d.notes) {
            ensure(34);
            text(n.authorName + " · " + Ui.prettyEn(n.authorRole) + " · " + Ui.time(n.createdAt), small, 0);
            text(n.text, body, 0);
            y += 6;
        }

        section("Crime-series check");
        if (d.similar == null) {
            text("Not available.", small, 0);
        } else {
            text(nz(d.similar.summary), d.similar.possibleSeries ? paint(10, Color.rgb(220, 38, 38), true) : body, 0);
            y += 4;
            int shown = 0;
            for (Models.SimilarCrime s : d.similar.matches) {
                if (shown++ >= 10) break;
                ensure(30);
                text(String.format(Locale.US, "%s · %s · %s · %.0f m · %.1f days apart · similarity %.2f",
                        s.source, s.reference, Ui.prettyEn(s.category), s.distanceMeters, s.daysApart, s.similarity), small, 0);
                if (s.description != null) text(s.description, body, 8);
                y += 3;
            }
        }

        if (d.photos != null && !d.photos.isEmpty()) {
            section("Photos (" + d.photos.size() + ")");
            int colW = (W - 2 * M - 12) / 2;
            for (int i = 0; i < d.photos.size(); i++) {
                Bitmap b = d.photos.get(i);
                float scale = Math.min(colW / (float) b.getWidth(), 220f / b.getHeight());
                int pw = (int) (b.getWidth() * scale), ph = (int) (b.getHeight() * scale);
                if (i % 2 == 0) ensure(ph + 26);
                int x = M + (i % 2) * (colW + 12);
                cv.drawBitmap(b, null, new RectF(x, y, x + pw, y + ph), null);
                Models.Photo info = d.photoInfo.get(i);
                cv.drawText(nz(info.uploadedBy) + " · " + Ui.time(info.createdAt), x, y + ph + 12, small);
                if (i % 2 == 1 || i == d.photos.size() - 1) y += 236;
            }
        }
        finishPage();
    }

    /** A to-scale sketch: 6 km across, centred on the case, with hotspot zones (coloured by risk now) and stations. */
    private void drawMap(Data d) {
        int w = W - 2 * M, h = 250;
        ensure(h + 30);
        float left = M, top = y;
        double lat0 = d.c.latitude, lon0 = d.c.longitude, kmAcross = 6;
        float pxPerKm = (float) (w / kmAcross);
        double kmPerLon = 111.32 * Math.cos(Math.toRadians(lat0));

        Paint bg = new Paint();
        bg.setColor(Color.rgb(15, 27, 45));
        cv.drawRect(left, top, left + w, top + h, bg);
        Paint grid = new Paint();
        grid.setColor(Color.rgb(34, 52, 77));
        grid.setStrokeWidth(0.6f);
        float cx = left + w / 2f, cy = top + h / 2f;
        for (int k = -3; k <= 3; k++) {
            cv.drawLine(cx + k * pxPerKm, top, cx + k * pxPerKm, top + h, grid);
            if (Math.abs(k * pxPerKm) < h / 2f) cv.drawLine(left, cy + k * pxPerKm, left + w, cy + k * pxPerKm, grid);
        }
        cv.save();
        cv.clipRect(left, top, left + w, top + h);
        if (d.zones != null) {
            for (Models.Hotspot z : d.zones) {
                float zx = cx + (float) ((z.longitude - lon0) * kmPerLon * pxPerKm);
                float zy = cy - (float) ((z.latitude - lat0) * 110.574 * pxPerKm);
                float r = (float) (z.radiusMeters / 1000.0 * pxPerKm);
                int col = Ui.levelColor(ctx, z.nowLevel);
                Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
                fill.setColor(col);
                fill.setAlpha(70);
                cv.drawCircle(zx, zy, r, fill);
                Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
                ring.setColor(col);
                ring.setStyle(Paint.Style.STROKE);
                ring.setStrokeWidth(1.2f);
                cv.drawCircle(zx, zy, r, ring);
                cv.drawText("Zone " + (z.zoneIndex + 1), zx - 14, zy + 3, paint(7.5f, Color.WHITE, true));
            }
        }
        if (d.stations != null) {
            for (Models.Station s : d.stations) {
                float sx = cx + (float) ((s.longitude - lon0) * kmPerLon * pxPerKm);
                float sy = cy - (float) ((s.latitude - lat0) * 110.574 * pxPerKm);
                Paint sq = new Paint(Paint.ANTI_ALIAS_FLAG);
                sq.setColor(Color.rgb(34, 211, 238));
                cv.drawRect(sx - 4, sy - 4, sx + 4, sy + 4, sq);
                cv.drawText(s.name, sx + 6, sy + 3, paint(7.5f, Color.rgb(165, 243, 252), false));
            }
        }
        Paint pin = new Paint(Paint.ANTI_ALIAS_FLAG);
        pin.setColor(Color.rgb(244, 63, 94));
        cv.drawCircle(cx, cy, 6, pin);
        Paint pinRing = new Paint(Paint.ANTI_ALIAS_FLAG);
        pinRing.setColor(Color.WHITE);
        pinRing.setStyle(Paint.Style.STROKE);
        pinRing.setStrokeWidth(1.5f);
        cv.drawCircle(cx, cy, 6, pinRing);
        cv.drawText(caseNumber, cx + 9, cy - 6, paint(8, Color.WHITE, true));
        cv.restore();

        // scale bar
        Paint bar = new Paint();
        bar.setColor(Color.WHITE);
        bar.setStrokeWidth(2);
        cv.drawLine(left + 12, top + h - 14, left + 12 + pxPerKm, top + h - 14, bar);
        cv.drawText("1 km", left + 12, top + h - 19, paint(7.5f, Color.WHITE, false));
        y += h + 6;
        text("Drawn to scale, 6 km across. Circles: hotspot zones found by K-means, coloured by the forecast risk at the time of export "
                + "(green low, yellow moderate, orange elevated, red high). Squares: police stations. Red dot: this case.", small, 0);
    }

    // ------------------------------------------------------------------ drawing helpers

    private void section(String title) {
        ensure(40);
        y += 10;
        Paint line = new Paint();
        line.setColor(LINE);
        cv.drawLine(M, y, W - M, y, line);
        y += 16;
        cv.drawText(title, M, y, h2);
        y += 8;
    }

    private void kv(String k, String v, float x) {
        cv.drawText(k.toUpperCase(Locale.US), x, y + 8, paint(7, CYAN, true));
        String val = v.length() > 46 ? v.substring(0, 45) + "…" : v;
        cv.drawText(val, x + 88, y + 8, body);
    }

    /** Wrapped text, continuing on a new page when needed. */
    private void text(String s, TextPaint p, int indent) {
        if (s == null) return;
        int width = W - 2 * M - indent;
        StaticLayout layout = StaticLayout.Builder.obtain(s, 0, s.length(), p, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(1.5f, 1f).build();
        for (int line = 0; line < layout.getLineCount(); line++) {
            int lh = layout.getLineBottom(line) - layout.getLineTop(line);
            ensure(lh + 2);
            String part = s.substring(layout.getLineStart(line), layout.getLineEnd(line)).replace("\n", "");
            cv.drawText(part, M + indent, y + lh - layout.getLineDescent(line), p);
            y += lh;
        }
        y += 4;
    }

    private void ensure(int needed) {
        if (y + needed > H - 50) {
            finishPage();
            newPage();
            y = M;
        }
    }

    private void newPage() {
        pageNo++;
        page = doc.startPage(new PdfDocument.PageInfo.Builder(W, H, pageNo).create());
        cv = page.getCanvas();
        Paint white = new Paint();
        white.setColor(Color.WHITE);
        cv.drawRect(0, 0, W, H, white);
    }

    private void finishPage() {
        String foot = "Sentinel · " + caseNumber + " · page " + pageNo;
        cv.drawText(foot, M, H - 24, small);
        String conf = "Confidential: for authorised police use";
        cv.drawText(conf, W - M - small.measureText(conf), H - 24, small);
        doc.finishPage(page);
    }

    private static TextPaint paint(float size, int color, boolean isBold) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setTextSize(size);
        p.setColor(color);
        if (isBold) p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        return p;
    }

    private static String nz(String s) { return s == null || s.isEmpty() ? "-" : s; }
}
