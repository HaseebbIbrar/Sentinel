package com.sentinel.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;

import com.google.android.material.textfield.TextInputEditText;
import com.sentinel.app.R;
import com.sentinel.app.data.ApiCallback;
import com.sentinel.app.data.Models;

/** Change your own password. After an admin reset the user is sent here first and can't skip it. */
public class ChangePasswordActivity extends BaseActivity {
    static final String FORCED = "forced";

    @Override protected boolean showChatButton() { return false; }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (isFinishing()) return;
        setContentView(R.layout.activity_change_password);
        boolean forced = getIntent().getBooleanExtra(FORCED, false);
        setupToolbar(findViewById(R.id.toolbar), getString(R.string.change_password), !forced);
        show(findViewById(R.id.forced_message), forced);
        View signOut = findViewById(R.id.button_sign_out);
        show(signOut, forced);
        signOut.setOnClickListener(v -> {
            session.clear();
            goToLogin();
        });
        if (forced) {
            getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
                @Override public void handleOnBackPressed() { finishAffinity(); }
            });
        }

        TextInputEditText current = findViewById(R.id.input_current);
        TextInputEditText next = findViewById(R.id.input_new);
        TextInputEditText confirm = findViewById(R.id.input_confirm);
        View save = findViewById(R.id.button_save);
        save.setOnClickListener(v -> {
            String cur = LoginActivity.text(current), nw = LoginActivity.text(next), again = LoginActivity.text(confirm);
            if (cur.isEmpty() || nw.isEmpty()) {
                Toast.makeText(this, R.string.fill_all_fields, Toast.LENGTH_SHORT).show();
                return;
            }
            if (nw.length() < 8) { next.setError(getString(R.string.password_short)); return; }
            if (!nw.equals(again)) { confirm.setError(getString(R.string.password_mismatch)); return; }
            save.setEnabled(false);
            api().changePassword(new Models.ChangePassword(cur, nw)).enqueue(new ApiCallback<Models.User>(this) {
                @Override public void onSuccess(Models.User u) {
                    session.save(session.token(), u);
                    Toast.makeText(ChangePasswordActivity.this, R.string.password_changed, Toast.LENGTH_LONG).show();
                    if (forced) {
                        startActivity(new Intent(ChangePasswordActivity.this, HomeActivity.class)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                    }
                    finish();
                }
                @Override public void onFinally() { save.setEnabled(true); }
            });
        });
    }
}
