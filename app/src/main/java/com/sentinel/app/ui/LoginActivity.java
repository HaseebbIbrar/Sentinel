package com.sentinel.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.sentinel.app.R;
import com.sentinel.app.data.ApiCallback;
import com.sentinel.app.data.Models;

public class LoginActivity extends BaseActivity {
    /** Starter accounts created by the backend on first start (role label, email, password), for quick sign-in. */
    private static final String[][] DEMO = {
            {"Citizen", "citizen@sentinel.test", "Citizen@123", "CITIZEN"},
            {"Officer", "officer1@sentinel.test", "Officer@123", "OFFICER"},
            {"Supervisor", "supervisor1@sentinel.test", "Super@123", "SUPERVISOR"},
            {"Dept. Head", "head@sentinel.test", "Head@123", "HEAD"},
            {"Admin", "admin@sentinel.test", "Admin@123", "ADMIN"}};

    private TextView serverLabel;

    @Override
    protected boolean requiresLogin() { return false; }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (session.isLoggedIn()) {
            openHome();
            return;
        }
        setContentView(R.layout.activity_login);
        ensureLocalNetworkAccess();
        TextInputEditText email = findViewById(R.id.input_email);
        TextInputEditText password = findViewById(R.id.input_password);
        MaterialButton signIn = findViewById(R.id.button_sign_in);
        LinearProgressIndicator progress = findViewById(R.id.progress);
        serverLabel = findViewById(R.id.server_label);
        showServer();
        // one tap flips between English and Urdu
        findViewById(R.id.button_language).setOnClickListener(v -> androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(
                androidx.core.os.LocaleListCompat.forLanguageTags(Lang.isUrdu() ? "en" : "ur")));

        ChipGroup chips = findViewById(R.id.demo_chips);
        for (String[] d : DEMO) {
            Chip chip = new Chip(this);
            chip.setText(Ui.pretty("ROLE_" + d[3]));
            chip.setOnClickListener(v -> {
                email.setText(d[1]);
                password.setText(d[2]);
            });
            chips.addView(chip);
        }

        signIn.setOnClickListener(v -> {
            String e = text(email), p = text(password);
            if (TextUtils.isEmpty(e) || TextUtils.isEmpty(p)) {
                Toast.makeText(this, R.string.fill_all_fields, Toast.LENGTH_SHORT).show();
                return;
            }
            signIn.setEnabled(false);
            show(progress, true);
            api().login(new Models.LoginRequest(e, p)).enqueue(new ApiCallback<Models.AuthResponse>(this) {
                @Override public void onSuccess(Models.AuthResponse body) {
                    session.save(body.token, body.user);
                    openHome();
                }
                @Override public void onFinally() {
                    signIn.setEnabled(true);
                    show(progress, false);
                }
            });
        });

        findViewById(R.id.link_register).setOnClickListener(v -> startActivity(new Intent(this, RegisterActivity.class)));
        findViewById(R.id.button_server).setOnClickListener(v -> editServer());
    }

    private void showServer() { serverLabel.setText(getString(R.string.server_label, session.serverUrl())); }

    /** Lets a real phone point at the PC running the backend (e.g. http://192.168.1.20:8081/). */
    private void editServer() {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        input.setText(session.serverUrl());
        int pad = Ui.dp(this, 20);
        input.setPadding(pad, pad, pad, pad);
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.server_address)
                .setMessage(R.string.server_help)
                .setView(input)
                .setPositiveButton(R.string.save, (d, w) -> {
                    session.setServerUrl(input.getText().toString());
                    showServer();
                    ensureLocalNetworkAccess();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void openHome() {
        startActivity(new Intent(this, HomeActivity.class));
        finish();
    }

    static String text(TextInputEditText f) {
        return f.getText() == null ? "" : f.getText().toString().trim();
    }
}
