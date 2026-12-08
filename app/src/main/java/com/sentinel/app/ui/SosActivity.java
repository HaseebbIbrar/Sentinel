package com.sentinel.app.ui;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.sentinel.app.R;
import com.sentinel.app.data.ApiCallback;
import com.sentinel.app.data.Models;

import java.util.Locale;

/**
 * One-tap SOS. A 3-second countdown (so a mistaken tap can be cancelled), then the live location goes to
 * the nearest station's officers and the department head. The emergency numbers are always one tap away.
 */
public class SosActivity extends BaseActivity {
    private static final int COUNTDOWN = 3;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private LocationHelper location;
    private TextView big, status, detail;
    private MaterialButton action, share;
    private ObjectAnimator pulse;
    private int left = COUNTDOWN;
    private boolean cancelled, sent, countdownDone;
    private Double lat, lon;
    private String locationProblem;

    @Override protected boolean showChatButton() { return false; }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (isFinishing()) return;
        setContentView(R.layout.activity_sos);
        setupToolbar(findViewById(R.id.toolbar), getString(R.string.sos_title), true);
        big = findViewById(R.id.sos_big);
        status = findViewById(R.id.sos_status);
        detail = findViewById(R.id.sos_detail);
        action = findViewById(R.id.sos_action);
        share = findViewById(R.id.share_location);
        location = new LocationHelper(this);

        findViewById(R.id.call_us).setOnClickListener(v -> dial("911"));
        findViewById(R.id.call_pk_police).setOnClickListener(v -> dial("15"));
        findViewById(R.id.call_pk_rescue).setOnClickListener(v -> dial("1122"));
        share.setOnClickListener(v -> shareLocation());

        View circle = findViewById(R.id.sos_circle);
        pulse = ObjectAnimator.ofPropertyValuesHolder(circle,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.08f), PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.08f));
        pulse.setDuration(600);
        pulse.setRepeatCount(ValueAnimator.INFINITE);
        pulse.setRepeatMode(ValueAnimator.REVERSE);
        pulse.start();

        action.setOnClickListener(v -> {
            if (!sent && !countdownDone) {
                cancelled = true;
                handler.removeCallbacksAndMessages(null);
                pulse.cancel();
                big.setText(R.string.sos);
                status.setText(R.string.sos_cancelled);
                detail.setText("");
                action.setText(R.string.sos_send_again);
            } else {
                restart();
            }
        });

        locate();
        tick();
    }

    private void restart() {
        cancelled = false;
        sent = false;
        countdownDone = false;
        left = COUNTDOWN;
        action.setText(R.string.sos_cancel);
        pulse.start();
        if (lat == null) locate();
        tick();
    }

    private void tick() {
        if (cancelled) return;
        if (left > 0) {
            big.setText(String.valueOf(left));
            status.setText(getString(R.string.sos_countdown, left));
            detail.setText(lat != null ? getString(R.string.sos_location, where()) : getString(R.string.sos_locating));
            left--;
            handler.postDelayed(this::tick, 1000);
        } else {
            countdownDone = true;
            big.setText(R.string.sos);
            trySend();
        }
    }

    private void locate() {
        location.request(new LocationHelper.Callback() {
            @Override public void onLocation(double la, double lo) {
                lat = la;
                lon = lo;
                share.setEnabled(true);
                if (countdownDone && !sent && !cancelled) trySend();
            }
            @Override public void onUnavailable(String reason) {
                locationProblem = reason;
                if (countdownDone && !cancelled) trySend();
            }
        });
    }

    private void trySend() {
        if (sent || cancelled) return;
        if (lat == null) {
            if (locationProblem != null) {
                pulse.cancel();
                status.setText(R.string.sos_title);
                detail.setText(getString(R.string.sos_no_location, locationProblem));
                action.setText(R.string.retry);
                locationProblem = null;
            } else {
                status.setText(R.string.sos_locating);
            }
            return;
        }
        sent = true;
        status.setText(R.string.sos_sending);
        detail.setText(getString(R.string.sos_location, where()));
        api().sos(new Models.SosRequest(lat, lon, null)).enqueue(new ApiCallback<Models.SosResponse>(this) {
            @Override public void onSuccess(Models.SosResponse r) {
                pulse.cancel();
                status.setText(R.string.sos_sent);
                detail.setText(r.message + "\n" + getString(R.string.sos_location, where()));
                action.setText(R.string.sos_send_again);
            }
            @Override public void onError(int code, String message) {
                pulse.cancel();
                sent = false;
                status.setText(R.string.sos_title);
                detail.setText(getString(R.string.sos_failed, message));
                action.setText(R.string.retry);
            }
        });
    }

    private String where() { return String.format(Locale.US, "%.5f, %.5f", lat, lon); }

    private void dial(String number) {
        startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + number)));
    }

    private void shareLocation() {
        if (lat == null) return;
        String link = String.format(Locale.US, "https://maps.google.com/?q=%.6f,%.6f", lat, lon);
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, getString(R.string.sos_share_text, link));
        startActivity(Intent.createChooser(send, getString(R.string.sos_share)));
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (pulse != null) pulse.cancel();
        super.onDestroy();
    }
}
