package com.sentinel.app.ui;

import android.net.Uri;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.FileProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.sentinel.app.BuildConfig;
import com.sentinel.app.R;
import com.sentinel.app.data.ApiCallback;
import com.sentinel.app.data.Models;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import okhttp3.MultipartBody;
import retrofit2.Call;

/** "Take a photo" or "Choose from gallery", then hands back the picked images. Create it in onCreate. */
public class PhotoPicker {
    public interface Picked { void onPicked(List<Uri> uris); }

    public interface Uploader { Call<Models.Photo> upload(MultipartBody.Part part); }

    static final int MAX = 6;

    private final BaseActivity activity;
    private final Picked picked;
    private final ActivityResultLauncher<PickVisualMediaRequest> gallery;
    private final ActivityResultLauncher<Uri> camera;
    private Uri pendingCapture;

    public PhotoPicker(BaseActivity activity, Picked picked) {
        this.activity = activity;
        this.picked = picked;
        gallery = activity.registerForActivityResult(new ActivityResultContracts.PickMultipleVisualMedia(MAX), uris -> {
            if (uris != null && !uris.isEmpty()) picked.onPicked(uris);
        });
        camera = activity.registerForActivityResult(new ActivityResultContracts.TakePicture(), ok -> {
            if (Boolean.TRUE.equals(ok) && pendingCapture != null) picked.onPicked(Collections.singletonList(pendingCapture));
            pendingCapture = null;
        });
    }

    public void show() {
        String[] options = {activity.getString(R.string.photo_take), activity.getString(R.string.photo_choose)};
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.add_photos)
                .setItems(options, (d, which) -> {
                    if (which == 0) takePhoto();
                    else gallery.launch(new PickVisualMediaRequest.Builder()
                            .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build());
                })
                .show();
    }

    private void takePhoto() {
        try {
            File dir = new File(activity.getCacheDir(), "shared");
            if (!dir.exists() && !dir.mkdirs()) throw new IllegalStateException("no cache folder");
            File f = new File(dir, "camera_" + System.currentTimeMillis() + ".jpg");
            pendingCapture = FileProvider.getUriForFile(activity, BuildConfig.APPLICATION_ID + ".files", f);
            camera.launch(pendingCapture);
        } catch (Exception e) {
            Toast.makeText(activity, activity.getString(R.string.photo_failed, e.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    /** Shrinks and uploads the photos one after another, then calls done (on the main thread). */
    public static void uploadAll(BaseActivity a, List<Uri> uris, Uploader uploader, Runnable done) {
        List<Uri> queue = new ArrayList<>(uris);
        next(a, queue, uploader, done);
    }

    private static void next(BaseActivity a, List<Uri> queue, Uploader uploader, Runnable done) {
        if (queue.isEmpty() || a.isFinishing()) {
            if (done != null) done.run();
            return;
        }
        Uri uri = queue.remove(0);
        Photos.WORK.execute(() -> {
            byte[] jpeg;
            try {
                jpeg = Photos.compress(a, uri);
            } catch (Exception e) {
                a.runOnUiThread(() -> {
                    Toast.makeText(a, a.getString(R.string.photo_failed, String.valueOf(e.getMessage())), Toast.LENGTH_LONG).show();
                    next(a, queue, uploader, done);
                });
                return;
            }
            a.runOnUiThread(() -> uploader.upload(Photos.part(jpeg)).enqueue(new ApiCallback<Models.Photo>(a) {
                @Override public void onSuccess(Models.Photo p) { }
                @Override public void onError(int code, String message) {
                    Toast.makeText(a, a.getString(R.string.photo_failed, message), Toast.LENGTH_LONG).show();
                }
                @Override public void onFinally() { next(a, queue, uploader, done); }
            }));
        });
    }
}
