package com.sentinel.app.ui;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.sentinel.app.R;
import com.sentinel.app.data.ApiCallback;
import com.sentinel.app.data.Models;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;

/** The "Photos" block on the report and case screens: thumbnails, plus "Add photo" with upload. */
public class PhotoSection {
    public interface Lister { Call<List<Models.Photo>> list(); }

    private final BaseActivity activity;
    private final Lister lister;
    private final LinearLayout strip;
    private final TextView empty;
    private final View add;
    private final PhotoPicker picker;
    private final List<Models.Photo> photos = new ArrayList<>();

    /** Call from onCreate, after setContentView. */
    public PhotoSection(BaseActivity activity, Lister lister, PhotoPicker.Uploader uploader) {
        this.activity = activity;
        this.lister = lister;
        strip = activity.findViewById(R.id.photo_strip);
        empty = activity.findViewById(R.id.photos_empty);
        add = activity.findViewById(R.id.button_add_photo);
        picker = new PhotoPicker(activity, uris -> {
            int room = PhotoPicker.MAX - photos.size();
            if (room <= 0) {
                Toast.makeText(activity, activity.getString(R.string.photo_limit, PhotoPicker.MAX), Toast.LENGTH_LONG).show();
                return;
            }
            List<android.net.Uri> take = uris.size() > room ? uris.subList(0, room) : uris;
            Toast.makeText(activity, R.string.photo_uploading, Toast.LENGTH_SHORT).show();
            add.setEnabled(false);
            PhotoPicker.uploadAll(activity, take, uploader, () -> {
                add.setEnabled(true);
                reload();
            });
        });
        add.setOnClickListener(v -> picker.show());
    }

    public void setCanAdd(boolean can) { add.setVisibility(can ? View.VISIBLE : View.GONE); }

    public List<Models.Photo> photos() { return photos; }

    public void reload() {
        lister.list().enqueue(new ApiCallback<List<Models.Photo>>(activity) {
            @Override public void onSuccess(List<Models.Photo> list) {
                photos.clear();
                if (list != null) photos.addAll(list);
                strip.removeAllViews();
                for (Models.Photo p : photos) strip.addView(Photos.thumbnail(PhotoSection.this.activity, PhotoSection.this.activity.api(), p));
                empty.setVisibility(photos.isEmpty() ? View.VISIBLE : View.GONE);
            }
            @Override public void onError(int code, String message) { empty.setVisibility(View.VISIBLE); }
        });
    }
}
