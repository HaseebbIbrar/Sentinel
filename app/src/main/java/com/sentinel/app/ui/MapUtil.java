package com.sentinel.app.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;

import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.CustomZoomButtonsController;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polygon;

/** OpenStreetMap (osmdroid) helpers: dark-styled map, zone circles, numbered and dot markers. */
public final class MapUtil {
    private MapUtil() {}

    /** Turns the standard light map tiles into a navy "night" map that matches the app's theme. */
    private static final ColorMatrixColorFilter DARK_TILES = new ColorMatrixColorFilter(new ColorMatrix(new float[]{
            -0.70f, 0, 0, 0, 200,   // invert, then pull towards navy
            0, -0.70f, 0, 0, 215,
            0, 0, -0.62f, 0, 235,
            0, 0, 0, 1, 0}));

    /** Chicago Loop: the centre of the imported data. */
    public static final GeoPoint DEFAULT_CENTER = new GeoPoint(41.8800, -87.6400);

    public static void setup(MapView map, GeoPoint center, double zoom) {
        map.setTileSource(TileSourceFactory.MAPNIK);
        map.setMultiTouchControls(true);
        map.getZoomController().setVisibility(CustomZoomButtonsController.Visibility.NEVER);
        map.getOverlayManager().getTilesOverlay().setColorFilter(DARK_TILES);
        map.setTilesScaledToDpi(true);
        map.getController().setZoom(zoom);
        map.getController().setCenter(center);
    }

    /** Lets a map inside a ScrollView be dragged without the page scrolling. */
    @SuppressLint("ClickableViewAccessibility")
    public static void keepTouches(MapView map) {
        map.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN || e.getAction() == MotionEvent.ACTION_MOVE) {
                v.getParent().requestDisallowInterceptTouchEvent(true);
            }
            return false;
        });
    }

    public static Polygon circle(MapView map, double lat, double lon, double radiusM, int color, float fillAlpha) {
        Polygon p = new Polygon(map);
        p.setPoints(Polygon.pointsAsCircle(new GeoPoint(lat, lon), radiusM));
        p.getFillPaint().setColor(withAlpha(color, (int) (255 * fillAlpha)));
        p.getOutlinePaint().setColor(color);
        p.getOutlinePaint().setStrokeWidth(3f);
        p.setInfoWindow(null);
        return p;
    }

    public static Marker marker(MapView map, double lat, double lon, Drawable icon, String title) {
        Marker m = new Marker(map);
        m.setPosition(new GeoPoint(lat, lon));
        m.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER);
        if (icon != null) m.setIcon(icon);
        m.setTitle(title);
        m.setInfoWindow(null);
        return m;
    }

    /** Filled circle with a number in it (patrol stops). */
    public static Drawable numberIcon(Context c, String label, int color) {
        int size = Ui.dp(c, 30);
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFF061019);
        cv.drawCircle(size / 2f, size / 2f, size / 2f, p);
        p.setColor(color);
        cv.drawCircle(size / 2f, size / 2f, size / 2f - Ui.dp(c, 2), p);
        p.setColor(0xFF061019);
        p.setTextSize(Ui.dp(c, 13));
        p.setFakeBoldText(true);
        p.setTextAlign(Paint.Align.CENTER);
        cv.drawText(label, size / 2f, size / 2f - (p.descent() + p.ascent()) / 2, p);
        return new BitmapDrawable(c.getResources(), b);
    }

    public static Drawable dotIcon(Context c, int color, float sizeDp) {
        int size = Ui.dp(c, sizeDp);
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFFFFFFFF);
        cv.drawCircle(size / 2f, size / 2f, size / 2f, p);
        p.setColor(color);
        cv.drawCircle(size / 2f, size / 2f, size / 2f - Ui.dp(c, 2), p);
        return new BitmapDrawable(c.getResources(), b);
    }

    public static int withAlpha(int color, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0x00FFFFFF);
    }
}
