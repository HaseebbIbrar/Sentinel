package com.sentinel.app.ui;

import android.app.Activity;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.sentinel.app.R;

/** English / Urdu switch. The choice is remembered by Android and the screens are redrawn at once. */
final class Lang {
    private Lang() {}

    static boolean isUrdu() {
        LocaleListCompat l = AppCompatDelegate.getApplicationLocales();
        return !l.isEmpty() && l.get(0) != null && "ur".equals(l.get(0).getLanguage());
    }

    static void choose(Activity a) {
        String[] names = {a.getString(R.string.language_english), a.getString(R.string.language_urdu)};
        new MaterialAlertDialogBuilder(a)
                .setTitle(R.string.language)
                .setSingleChoiceItems(names, isUrdu() ? 1 : 0, (d, which) -> {
                    d.dismiss();
                    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(which == 1 ? "ur" : "en"));
                })
                .setMessage(null)
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}
