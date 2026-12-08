package com.sentinel.app.ui;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.sentinel.app.R;
import com.sentinel.app.data.ApiService;
import com.sentinel.app.data.Models;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** Photo evidence helpers: shrinking before upload, loading (with the login token), caching and viewing. */
public final class Photos {
    private Photos() {}

    static final int MAX_SIDE = 1600;
    static final ExecutorService WORK = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(24 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap b) { return b.getByteCount(); }
    };

    public interface BitmapCallback { void onBitmap(Bitmap b); }

    // ------------------------------------------------------------------- upload

    /** Reads a picked or captured photo, turns it upright, shrinks it to 1600 px and encodes JPEG (about 200–400 kB). */
    static byte[] compress(Context c, Uri uri) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream in = c.getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(in, null, bounds); }
        if (bounds.outWidth <= 0) throw new IOException("not an image");
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample(bounds.outWidth, bounds.outHeight, MAX_SIDE);
        Bitmap b;
        try (InputStream in = c.getContentResolver().openInputStream(uri)) { b = BitmapFactory.decodeStream(in, null, opts); }
        if (b == null) throw new IOException("not an image");

        int rotate = 0;
        try (InputStream in = c.getContentResolver().openInputStream(uri)) {
            int o = new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            rotate = o == ExifInterface.ORIENTATION_ROTATE_90 ? 90 : o == ExifInterface.ORIENTATION_ROTATE_180 ? 180
                    : o == ExifInterface.ORIENTATION_ROTATE_270 ? 270 : 0;
        } catch (Exception ignored) {
            // no orientation info
        }
        float scale = Math.min(1f, MAX_SIDE / (float) Math.max(b.getWidth(), b.getHeight()));
        if (scale < 1f || rotate != 0) {
            Matrix m = new Matrix();
            m.postScale(scale, scale);
            m.postRotate(rotate);
            Bitmap r = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
            if (r != b) b.recycle();
            b = r;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.JPEG, 80, out);
        b.recycle();
        return out.toByteArray();
    }

    static MultipartBody.Part part(byte[] jpeg) {
        return MultipartBody.Part.createFormData("file", "photo.jpg", RequestBody.create(jpeg, MediaType.parse("image/jpeg")));
    }

    static int sample(int w, int h, int max) {
        int s = 1;
        while (Math.max(w, h) / (s * 2) >= max) s *= 2;
        return s;
    }

    // --------------------------------------------------------------------- load

    /** Downloads a photo through the API (so the login token is sent) and decodes it to about maxPx. */
    public static void load(ApiService api, long id, int maxPx, BitmapCallback cb) {
        String key = id + "@" + maxPx;
        Bitmap hit = CACHE.get(key);
        if (hit != null) {
            cb.onBitmap(hit);
            return;
        }
        api.photo(id).enqueue(new Callback<ResponseBody>() {
            @Override public void onResponse(Call<ResponseBody> call, Response<ResponseBody> res) {
                if (!res.isSuccessful() || res.body() == null) {
                    cb.onBitmap(null);
                    return;
                }
                WORK.execute(() -> {
                    Bitmap b = null;
                    try {
                        byte[] data = res.body().bytes();
                        BitmapFactory.Options bounds = new BitmapFactory.Options();
                        bounds.inJustDecodeBounds = true;
                        BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
                        BitmapFactory.Options o = new BitmapFactory.Options();
                        o.inSampleSize = sample(bounds.outWidth, bounds.outHeight, maxPx);
                        b = BitmapFactory.decodeByteArray(data, 0, data.length, o);
                        if (b != null) CACHE.put(key, b);
                    } catch (IOException ignored) {
                        // shown as missing
                    }
                    Bitmap done = b;
                    MAIN.post(() -> cb.onBitmap(done));
                });
            }
            @Override public void onFailure(Call<ResponseBody> call, Throwable t) { cb.onBitmap(null); }
        });
    }

    /** Blocking version for background threads (PDF export). */
    static Bitmap loadNow(ApiService api, long id, int maxPx) {
        try {
            Response<ResponseBody> res = api.photo(id).execute();
            if (!res.isSuccessful() || res.body() == null) return null;
            byte[] data = res.body().bytes();
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = sample(bounds.outWidth, bounds.outHeight, maxPx);
            return BitmapFactory.decodeByteArray(data, 0, data.length, o);
        } catch (IOException e) {
            return null;
        }
    }

    // --------------------------------------------------------------------- view

    /** A square thumbnail that opens the full photo when tapped. */
    static ImageView thumbnail(Activity a, ApiService api, Models.Photo p) {
        ImageView iv = new ImageView(a);
        int size = Ui.dp(a, 96);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
        lp.setMarginEnd(Ui.dp(a, 8));
        iv.setLayoutParams(lp);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackgroundResource(R.drawable.bg_tile_icon);
        iv.setContentDescription(p.caption != null ? p.caption : a.getString(R.string.photos));
        iv.setClipToOutline(true);
        load(api, p.id, 320, b -> { if (b != null && !a.isFinishing()) iv.setImageBitmap(b); });
        iv.setOnClickListener(v -> open(a, api, p));
        return iv;
    }

    static void open(Activity a, ApiService api, Models.Photo p) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        ImageView big = new ImageView(a);
        big.setAdjustViewBounds(true);
        big.setScaleType(ImageView.ScaleType.FIT_CENTER);
        box.addView(big, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 420)));
        TextView info = new TextView(a);
        int pad = Ui.dp(a, 16);
        info.setPadding(pad, pad / 2, pad, 0);
        info.setTextColor(a.getColor(R.color.text_secondary));
        String text = a.getString(R.string.photo_by, p.uploadedBy, Ui.time(p.createdAt));
        if ("REPORT".equals(p.source)) text += "\n" + a.getString(R.string.photo_from_report);
        if (p.caption != null) text = p.caption + "\n" + text;
        info.setText(text);
        box.addView(info);
        AlertDialog d = new MaterialAlertDialogBuilder(a).setView(box).setPositiveButton(R.string.close, null).show();
        load(api, p.id, 1600, b -> { if (b != null && d.isShowing()) big.setImageBitmap(b); });
    }
}
