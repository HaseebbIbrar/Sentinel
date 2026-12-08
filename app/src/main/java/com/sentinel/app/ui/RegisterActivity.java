package com.sentinel.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.Toast;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.sentinel.app.R;
import com.sentinel.app.data.ApiCallback;
import com.sentinel.app.data.Models;

public class RegisterActivity extends BaseActivity {

    @Override
    protected boolean requiresLogin() { return false; }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);
        setupToolbar(findViewById(R.id.toolbar), getString(R.string.create_account), true);

        TextInputEditText name = findViewById(R.id.input_name);
        TextInputEditText email = findViewById(R.id.input_email);
        TextInputEditText phone = findViewById(R.id.input_phone);
        TextInputEditText password = findViewById(R.id.input_password);
        MaterialButton create = findViewById(R.id.button_create);
        LinearProgressIndicator progress = findViewById(R.id.progress);

        create.setOnClickListener(v -> {
            String n = LoginActivity.text(name), e = LoginActivity.text(email), p = LoginActivity.text(password);
            if (TextUtils.isEmpty(n) || TextUtils.isEmpty(e) || TextUtils.isEmpty(p)) {
                Toast.makeText(this, R.string.fill_all_fields, Toast.LENGTH_SHORT).show();
                return;
            }
            if (p.length() < 8) {
                password.setError(getString(R.string.password_short));
                return;
            }
            create.setEnabled(false);
            show(progress, true);
            String ph = LoginActivity.text(phone);
            api().register(new Models.RegisterRequest(n, e, p, ph.isEmpty() ? null : ph))
                    .enqueue(new ApiCallback<Models.AuthResponse>(this) {
                        @Override public void onSuccess(Models.AuthResponse body) {
                            session.save(body.token, body.user);
                            Intent home = new Intent(RegisterActivity.this, HomeActivity.class);
                            home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                            startActivity(home);
                            finish();
                        }
                        @Override public void onFinally() {
                            create.setEnabled(true);
                            show(progress, false);
                        }
                    });
        });
    }
}
