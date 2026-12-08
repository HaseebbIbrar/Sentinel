package com.sentinel.app.ui;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.sentinel.app.R;
import com.sentinel.app.data.Models;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/** Role-based dashboard: each role sees only the tools for its job. */
public class HomeActivity extends BaseActivity {

    private static class Tile {
        final int icon;
        final String title, subtitle;
        final Class<? extends Activity> target;
        final String extra;
        Tile(int icon, String title, String subtitle, Class<? extends Activity> target, String extra) {
            this.icon = icon;
            this.title = title;
            this.subtitle = subtitle;
            this.target = target;
            this.extra = extra;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (isFinishing()) return;
        setContentView(R.layout.activity_home);
        ensureLocalNetworkAccess();
        setupToolbar(findViewById(R.id.toolbar), getString(R.string.app_name), false);

        Models.User u = me();
        if (u.mustChangePassword) {
            startActivity(new Intent(this, ChangePasswordActivity.class).putExtra(ChangePasswordActivity.FORCED, true));
            finish();
            return;
        }
        int h = LocalTime.now().getHour();
        ((TextView) findViewById(R.id.greeting)).setText(getString(h < 12 ? R.string.good_morning : h < 17 ? R.string.good_afternoon : R.string.good_evening));
        ((TextView) findViewById(R.id.name)).setText(u.fullName);
        Ui.pill(findViewById(R.id.role), roleLabel(u.role), getColor(R.color.cyan_400));
        TextView station = findViewById(R.id.station);
        String extra = u.stationName != null ? u.stationName : "";
        if (u.badgeNumber != null) extra = extra.isEmpty() ? u.badgeNumber : extra + "  ·  " + u.badgeNumber;
        station.setText(extra);

        RecyclerView grid = findViewById(R.id.tiles);
        grid.setLayoutManager(new GridLayoutManager(this, 2));
        grid.setAdapter(new TileAdapter(tilesFor(u.role)));
    }

    @Override
    protected boolean introduceChatButton() { return true; }

    static String roleLabel(String role) {
        return Ui.pretty("ROLE_" + (role == null ? "CITIZEN" : role));
    }

    private List<Tile> tilesFor(String role) {
        List<Tile> t = new ArrayList<>();
        Tile radar = new Tile(R.drawable.ic_radar, getString(R.string.tile_radar), getString(R.string.tile_radar_sub), SafetyRadarActivity.class, null);
        Tile map = new Tile(R.drawable.ic_map, getString(R.string.tile_map), getString(R.string.tile_map_sub), HotspotMapActivity.class, null);
        Tile chat = new Tile(R.drawable.ic_chat, getString(R.string.tile_chat), getString(R.string.tile_chat_sub), ChatActivity.class, null);
        switch (role) {
            case "CITIZEN":
                t.add(new Tile(R.drawable.ic_report, getString(R.string.tile_report), getString(R.string.tile_report_sub), ReportCrimeActivity.class, null));
                t.add(new Tile(R.drawable.ic_list, getString(R.string.tile_my_reports), getString(R.string.tile_my_reports_sub), MyReportsActivity.class, null));
                t.add(radar);
                t.add(map);
                break;
            case "OFFICER":
                t.add(new Tile(R.drawable.ic_folder, getString(R.string.tile_my_cases), getString(R.string.tile_my_cases_sub), CasesActivity.class, null));
                t.add(new Tile(R.drawable.ic_navigation, getString(R.string.tile_patrol_route), getString(R.string.tile_patrol_route_sub), PatrolPlanActivity.class, null));
                t.add(map);
                t.add(radar);
                break;
            case "SUPERVISOR":
                t.add(new Tile(R.drawable.ic_inbox, getString(R.string.tile_review), getString(R.string.tile_review_sub), ReviewQueueActivity.class, null));
                t.add(new Tile(R.drawable.ic_folder, getString(R.string.tile_station_cases), getString(R.string.tile_station_cases_sub), CasesActivity.class, null));
                t.add(new Tile(R.drawable.ic_navigation, getString(R.string.tile_planner), getString(R.string.tile_planner_sub), PatrolPlanActivity.class, null));
                t.add(map);
                t.add(radar);
                break;
            case "HEAD":
                t.add(new Tile(R.drawable.ic_chart, getString(R.string.tile_analytics_models), getString(R.string.tile_analytics_models_sub), AnalyticsActivity.class, null));
                t.add(new Tile(R.drawable.ic_folder, getString(R.string.tile_all_cases), getString(R.string.tile_all_cases_sub), CasesActivity.class, null));
                t.add(new Tile(R.drawable.ic_inbox, getString(R.string.tile_review_all), getString(R.string.tile_review_all_sub), ReviewQueueActivity.class, null));
                t.add(new Tile(R.drawable.ic_navigation, getString(R.string.tile_planner_any), getString(R.string.tile_planner_any_sub), PatrolPlanActivity.class, null));
                t.add(map);
                t.add(radar);
                break;
            case "ADMIN":
                t.add(new Tile(R.drawable.ic_group, getString(R.string.tile_users), getString(R.string.tile_users_sub), AdminUsersActivity.class, null));
                t.add(new Tile(R.drawable.ic_chart, getString(R.string.tile_analytics), getString(R.string.tile_analytics_sub), AnalyticsActivity.class, null));
                t.add(new Tile(R.drawable.ic_folder, getString(R.string.tile_all_cases_ro), getString(R.string.tile_all_cases_ro_sub), CasesActivity.class, null));
                t.add(map);
                break;
            default:
                t.add(map);
        }
        t.add(chat);
        return t;
    }

    private class TileAdapter extends RecyclerView.Adapter<TileAdapter.Holder> {
        private final List<Tile> tiles;

        TileAdapter(List<Tile> tiles) { this.tiles = tiles; }

        @NonNull @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_tile, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder h, int position) {
            Tile t = tiles.get(position);
            h.icon.setImageResource(t.icon);
            h.title.setText(t.title);
            h.subtitle.setText(t.subtitle);
            h.itemView.setOnClickListener(v -> startActivity(new Intent(HomeActivity.this, t.target)));
        }

        @Override
        public int getItemCount() { return tiles.size(); }

        class Holder extends RecyclerView.ViewHolder {
            final ImageView icon;
            final TextView title, subtitle;
            Holder(View v) {
                super(v);
                icon = v.findViewById(R.id.icon);
                title = v.findViewById(R.id.title);
                subtitle = v.findViewById(R.id.subtitle);
            }
        }
    }

    private TextView badge;

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_home, menu);
        View bell = menu.findItem(R.id.action_notifications).getActionView();
        if (bell != null) {
            badge = bell.findViewById(R.id.badge);
            bell.setOnClickListener(v -> startActivity(new Intent(this, NotificationsActivity.class)));
            bell.setTooltipText(getString(R.string.notifications));
        }
        View sos = menu.findItem(R.id.action_sos).getActionView();
        if (sos != null) sos.findViewById(R.id.sos_button).setOnClickListener(v -> startActivity(new Intent(this, SosActivity.class)));
        refreshBadge();
        return true;
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshBadge();
    }

    /** Unread count on the bell (checked every time the home screen comes back). */
    private void refreshBadge() {
        if (badge == null || !session.isLoggedIn()) return;
        api().unreadCount().enqueue(new com.sentinel.app.data.ApiCallback<Models.UnreadCount>(this) {
            @Override public void onSuccess(Models.UnreadCount c) {
                if (badge == null) return;
                badge.setText(c.count > 99 ? "99+" : String.valueOf(c.count));
                show(badge, c.count > 0);
            }
            @Override public void onError(int code, String message) { /* the bell just shows no count */ }
        });
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_sign_out) {
            session.clear();
            goToLogin();
            return true;
        } else if (id == R.id.action_change_password) {
            startActivity(new Intent(this, ChangePasswordActivity.class));
            return true;
        } else if (id == R.id.action_language) {
            Lang.choose(this);
            return true;
        } else if (id == R.id.action_notifications) {
            startActivity(new Intent(this, NotificationsActivity.class));
            return true;
        } else if (id == R.id.action_sos) {
            startActivity(new Intent(this, SosActivity.class));
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
