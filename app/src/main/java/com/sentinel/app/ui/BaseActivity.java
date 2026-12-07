package com.sentinel.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.sentinel.app.data.ApiClient;
import com.sentinel.app.data.ApiService;
import com.sentinel.app.data.Models;
import com.sentinel.app.data.SessionManager;

/** Session check, API access and toolbar set-up shared by every signed-in screen. */
public abstract class BaseActivity extends AppCompatActivity {
    protected SessionManager session;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        session = new SessionManager(this);
        if (requiresLogin() && !session.isLoggedIn()) goToLogin();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (requiresLogin() && !session.isLoggedIn() && !isFinishing()) goToLogin();
    }

    protected boolean requiresLogin() { return true; }

    protected ApiService api() { return ApiClient.get(this); }

    protected Models.User me() { return session.user(); }

    protected boolean hasRole(String... roles) {
        String r = session.role();
        for (String x : roles) if (x.equals(r)) return true;
        return false;
    }

    public void goToLogin() {
        Intent i = new Intent(this, LoginActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        finish();
    }

    protected void setupToolbar(MaterialToolbar toolbar, CharSequence title, boolean back) {
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(title);
            getSupportActionBar().setDisplayHomeAsUpEnabled(back);
        }
        if (back) toolbar.setNavigationOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
    }

    protected static void show(View v, boolean visible) {
        v.setVisibility(visible ? View.VISIBLE : View.GONE);
    }
}
