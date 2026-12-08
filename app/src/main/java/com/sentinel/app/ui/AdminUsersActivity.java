package com.sentinel.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import com.sentinel.app.R;
import com.sentinel.app.data.ApiCallback;
import com.sentinel.app.data.Models;

import java.util.List;

public class AdminUsersActivity extends ListActivity<Models.User> {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (isFinishing()) return;
        fab.setText(R.string.new_account);
        fab.setIconResource(R.drawable.ic_add);
        show(fab, true);
        fab.setOnClickListener(v -> startActivity(new Intent(this, CreateUserActivity.class)));
    }

    @Override protected String title() { return getString(R.string.tile_users); }

    @Override protected String emptyText() { return getString(R.string.no_users); }

    @Override
    protected void bind(RowAdapter.Holder h, Models.User u) {
        h.title.setText(u.fullName);
        Ui.pill(h.pill, HomeActivity.roleLabel(u.role), roleColor(u.role));
        h.subtitle.setText(u.email);
        String meta = u.stationName != null ? u.stationName : getString(R.string.no_station);
        if (u.badgeNumber != null) meta += "  ·  " + u.badgeNumber;
        h.meta.setText(meta);
        h.toggle.setVisibility(View.VISIBLE);
        h.toggle.setChecked(u.active);
        h.toggle.setText(u.active ? R.string.filter_active : R.string.off);
        h.toggle.setOnCheckedChangeListener((b, checked) -> {
            if (checked == u.active) return;
            api().setActive(u.id, new Models.Active(checked)).enqueue(new ApiCallback<Models.User>(this) {
                @Override public void onSuccess(Models.User body) {
                    u.active = body.active;
                    adapter.notifyDataSetChanged();
                }
                @Override public void onError(int code, String message) {
                    super.onError(code, message);
                    adapter.notifyDataSetChanged(); // revert the switch
                }
            });
        });
    }

    private int roleColor(String role) {
        switch (role) {
            case "ADMIN": return getColor(R.color.rose_500);
            case "HEAD": return getColor(R.color.risk_elevated);
            case "SUPERVISOR": return getColor(R.color.risk_moderate);
            case "OFFICER": return getColor(R.color.cyan_400);
            default: return getColor(R.color.risk_low);
        }
    }

    /** Tapping a person offers a password reset (a temporary password they must change at next sign-in). */
    @Override
    protected void open(Models.User u) {
        if (me() != null && u.id != null && u.id.equals(me().id)) {
            startActivity(new Intent(this, ChangePasswordActivity.class));
            return;
        }
        com.google.android.material.textfield.TextInputLayout box = new com.google.android.material.textfield.TextInputLayout(this);
        box.setHint(getString(R.string.temporary_password));
        box.setEndIconMode(com.google.android.material.textfield.TextInputLayout.END_ICON_PASSWORD_TOGGLE);
        com.google.android.material.textfield.TextInputEditText input = new com.google.android.material.textfield.TextInputEditText(box.getContext());
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        box.addView(input);
        int pad = Ui.dp(this, 20);
        android.widget.FrameLayout wrap = new android.widget.FrameLayout(this);
        wrap.setPadding(pad, Ui.dp(this, 8), pad, 0);
        wrap.addView(box);
        androidx.appcompat.app.AlertDialog d = new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.reset_password_for, u.fullName))
                .setMessage(R.string.reset_password_msg)
                .setView(wrap)
                .setPositiveButton(R.string.reset_password, null)
                .setNegativeButton(R.string.cancel, null)
                .show();
        d.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> {
            String pw = input.getText() == null ? "" : input.getText().toString();
            if (pw.length() < 8) { box.setError(getString(R.string.password_short)); return; }
            api().resetPassword(u.id, new Models.ResetPassword(pw)).enqueue(new ApiCallback<Models.User>(this) {
                @Override public void onSuccess(Models.User body) {
                    d.dismiss();
                    android.widget.Toast.makeText(AdminUsersActivity.this, getString(R.string.reset_done, u.fullName),
                            android.widget.Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    @Override
    protected void load() {
        api().users().enqueue(new ApiCallback<List<Models.User>>(this) {
            @Override public void onSuccess(List<Models.User> body) { showItems(body); }
            @Override public void onFinally() { refresh.setRefreshing(false); }
        });
    }
}
