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
        fab.setText("New account");
        fab.setIconResource(R.drawable.ic_add);
        show(fab, true);
        fab.setOnClickListener(v -> startActivity(new Intent(this, CreateUserActivity.class)));
    }

    @Override protected String title() { return "Users"; }

    @Override protected String emptyText() { return "No users."; }

    @Override
    protected void bind(RowAdapter.Holder h, Models.User u) {
        h.title.setText(u.fullName);
        Ui.pill(h.pill, HomeActivity.roleLabel(u.role), roleColor(u.role));
        h.subtitle.setText(u.email);
        String meta = u.stationName != null ? u.stationName : "No station";
        if (u.badgeNumber != null) meta += "  ·  " + u.badgeNumber;
        h.meta.setText(meta);
        h.toggle.setVisibility(View.VISIBLE);
        h.toggle.setChecked(u.active);
        h.toggle.setText(u.active ? "Active" : "Off");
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

    @Override protected void open(Models.User u) {}

    @Override
    protected void load() {
        api().users().enqueue(new ApiCallback<List<Models.User>>(this) {
            @Override public void onSuccess(List<Models.User> body) { showItems(body); }
            @Override public void onFinally() { refresh.setRefreshing(false); }
        });
    }
}
