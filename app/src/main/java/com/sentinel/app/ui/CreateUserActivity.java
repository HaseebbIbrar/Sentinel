package com.sentinel.app.ui;

import android.os.Bundle;
import android.widget.Toast;

import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.sentinel.app.R;
import com.sentinel.app.data.ApiCallback;
import com.sentinel.app.data.Models;

import java.util.ArrayList;
import java.util.List;

/** Admin: create officer, supervisor, department head or admin accounts. */
public class CreateUserActivity extends BaseActivity {
    private static final String[] ROLES = {"OFFICER", "SUPERVISOR", "HEAD", "ADMIN", "CITIZEN"};
    private final List<Models.Station> stations = new ArrayList<>();
    private String role = "OFFICER";
    private Long stationId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (isFinishing()) return;
        setContentView(R.layout.activity_create_user);
        setupToolbar(findViewById(R.id.toolbar), getString(R.string.new_account), true);

        MaterialAutoCompleteTextView roleInput = findViewById(R.id.input_role);
        String[] labels = new String[ROLES.length];
        for (int i = 0; i < ROLES.length; i++) labels[i] = HomeActivity.roleLabel(ROLES[i]);
        roleInput.setSimpleItems(labels);
        roleInput.setText(labels[0], false);
        roleInput.setOnItemClickListener((p, v, pos, id) -> {
            role = ROLES[pos];
            show(findViewById(R.id.station_layout), "OFFICER".equals(role) || "SUPERVISOR".equals(role));
        });

        MaterialAutoCompleteTextView stationInput = findViewById(R.id.input_station);
        api().stations().enqueue(new ApiCallback<List<Models.Station>>(this) {
            @Override public void onSuccess(List<Models.Station> body) {
                stations.clear();
                stations.addAll(body);
                String[] names = new String[body.size()];
                for (int i = 0; i < body.size(); i++) names[i] = body.get(i).name;
                stationInput.setSimpleItems(names);
            }
        });
        stationInput.setOnItemClickListener((p, v, pos, id) -> stationId = stations.get(pos).id);

        findViewById(R.id.button_create).setOnClickListener(v -> {
            Models.CreateUser u = new Models.CreateUser();
            u.fullName = LoginActivity.text(findViewById(R.id.input_name));
            u.email = LoginActivity.text(findViewById(R.id.input_email));
            u.password = LoginActivity.text(findViewById(R.id.input_password));
            String badge = LoginActivity.text(findViewById(R.id.input_badge));
            u.badgeNumber = badge.isEmpty() ? null : badge;
            u.role = role;
            u.stationId = stationId;
            if (u.fullName.isEmpty() || u.email.isEmpty() || u.password.length() < 8) {
                Toast.makeText(this, R.string.create_user_required, Toast.LENGTH_LONG).show();
                return;
            }
            api().createUser(u).enqueue(new ApiCallback<Models.User>(this) {
                @Override public void onSuccess(Models.User body) {
                    Toast.makeText(CreateUserActivity.this, getString(R.string.created_user, body.fullName), Toast.LENGTH_SHORT).show();
                    finish();
                }
            });
        });
    }
}
