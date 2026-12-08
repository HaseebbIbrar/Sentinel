package com.sentinel.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.splashscreen.SplashScreen;

import com.sentinel.app.R;
import com.sentinel.app.data.SessionManager;
import com.sentinel.app.view.RadarView;

import java.util.Arrays;

/** System splash (logo on navy) hands over to an animated radar intro, then sign-in or home. */
public class SplashActivity extends AppCompatActivity {
    private static final long INTRO_MS = 2400;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SplashScreen.installSplashScreen(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);

        RadarView radar = findViewById(R.id.radar);
        radar.setBlips(Arrays.asList(
                new RadarView.Blip(35, 0.72f, 0xFFF43F5E, 5),
                new RadarView.Blip(140, 0.48f, 0xFFF97316, 4),
                new RadarView.Blip(230, 0.85f, 0xFFEAB308, 4),
                new RadarView.Blip(300, 0.35f, 0xFFF43F5E, 3.5f)));

        View logo = findViewById(R.id.logo);
        logo.setScaleX(0.6f);
        logo.setScaleY(0.6f);
        logo.setAlpha(0f);
        logo.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(700).setInterpolator(new OvershootInterpolator()).start();
        fadeUp(findViewById(R.id.title), 250);
        fadeUp(findViewById(R.id.tagline), 450);
        fadeUp(findViewById(R.id.footer), 650);

        TextView status = findViewById(R.id.status);
        handler.postDelayed(() -> status.setText(R.string.loading_forecast), 1100);
        handler.postDelayed(this::route, INTRO_MS);
    }

    private static void fadeUp(View v, long delay) {
        v.setAlpha(0f);
        v.setTranslationY(40f);
        v.animate().alpha(1f).translationY(0f).setStartDelay(delay).setDuration(600).start();
    }

    private void route() {
        if (isFinishing()) return;
        boolean signedIn = new SessionManager(this).isLoggedIn();
        startActivity(new Intent(this, signedIn ? HomeActivity.class : LoginActivity.class));
        finish();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
