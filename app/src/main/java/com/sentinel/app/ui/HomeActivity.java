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
        setupToolbar(findViewById(R.id.toolbar), "Sentinel", false);

        Models.User u = me();
        int h = LocalTime.now().getHour();
        ((TextView) findViewById(R.id.greeting)).setText(h < 12 ? "Good morning" : h < 17 ? "Good afternoon" : "Good evening");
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
        switch (role) {
            case "OFFICER": return "Investigating Officer";
            case "SUPERVISOR": return "Station Supervisor";
            case "HEAD": return "Department Head";
            case "ADMIN": return "Administrator";
            default: return "Citizen";
        }
    }

    private List<Tile> tilesFor(String role) {
        List<Tile> t = new ArrayList<>();
        Tile radar = new Tile(R.drawable.ic_radar, "Safety radar", "Live risk where you are", SafetyRadarActivity.class, null);
        Tile map = new Tile(R.drawable.ic_map, "Hotspot map", "Zones found by K-means", HotspotMapActivity.class, null);
        Tile chat = new Tile(R.drawable.ic_chat, "Support chat", "Ask Sentinel's assistant", ChatActivity.class, null);
        switch (role) {
            case "CITIZEN":
                t.add(new Tile(R.drawable.ic_report, "Report a crime", "Send it to the nearest station", ReportCrimeActivity.class, null));
                t.add(new Tile(R.drawable.ic_list, "My reports", "Follow what happened", MyReportsActivity.class, null));
                t.add(radar);
                t.add(map);
                break;
            case "OFFICER":
                t.add(new Tile(R.drawable.ic_folder, "My cases", "Cases assigned to you", CasesActivity.class, null));
                t.add(new Tile(R.drawable.ic_navigation, "Patrol route", "Forecast-driven plan", PatrolPlanActivity.class, null));
                t.add(map);
                t.add(radar);
                break;
            case "SUPERVISOR":
                t.add(new Tile(R.drawable.ic_inbox, "Review reports", "Verify or reject", ReviewQueueActivity.class, null));
                t.add(new Tile(R.drawable.ic_folder, "Station cases", "Assign and track", CasesActivity.class, null));
                t.add(new Tile(R.drawable.ic_navigation, "Patrol planner", "Route for the next shift", PatrolPlanActivity.class, null));
                t.add(map);
                t.add(radar);
                break;
            case "HEAD":
                t.add(new Tile(R.drawable.ic_chart, "Analytics & models", "Trends, retrain models", AnalyticsActivity.class, null));
                t.add(new Tile(R.drawable.ic_folder, "All cases", "Every station", CasesActivity.class, null));
                t.add(new Tile(R.drawable.ic_inbox, "Review reports", "All stations", ReviewQueueActivity.class, null));
                t.add(new Tile(R.drawable.ic_navigation, "Patrol planner", "Any station", PatrolPlanActivity.class, null));
                t.add(map);
                t.add(radar);
                break;
            case "ADMIN":
                t.add(new Tile(R.drawable.ic_group, "Users", "Create officers, deactivate", AdminUsersActivity.class, null));
                t.add(new Tile(R.drawable.ic_chart, "Analytics", "System overview", AnalyticsActivity.class, null));
                t.add(new Tile(R.drawable.ic_folder, "All cases", "Read-only overview", CasesActivity.class, null));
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

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_home, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_sign_out) {
            session.clear();
            goToLogin();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
