package com.sentinel.app.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.Gson;
import com.sentinel.app.BuildConfig;

/** Token, signed-in user and server address, kept in private SharedPreferences. */
public class SessionManager {
    private static final String PREFS = "sentinel_session";
    private static final Gson GSON = new Gson();

    private final SharedPreferences prefs;

    public SessionManager(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public void save(String token, Models.User user) {
        prefs.edit().putString("token", token).putString("user", GSON.toJson(user)).apply();
    }

    public String token() { return prefs.getString("token", null); }

    public boolean isLoggedIn() { return token() != null && user() != null; }

    public Models.User user() {
        String json = prefs.getString("user", null);
        return json == null ? null : GSON.fromJson(json, Models.User.class);
    }

    public String role() {
        Models.User u = user();
        return u == null ? "" : u.role;
    }

    public void clear() { prefs.edit().remove("token").remove("user").apply(); }

    public String serverUrl() { return prefs.getString("server", BuildConfig.API_BASE_URL); }

    /** True when the server is on this Wi-Fi / the emulator host (needs Android 17 local network access). */
    public boolean isLocalServer() {
        String host = android.net.Uri.parse(serverUrl()).getHost();
        if (host == null) return false;
        if (host.equals("localhost") || host.endsWith(".local") || host.startsWith("10.")
                || host.startsWith("192.168.") || host.startsWith("127.")) return true;
        if (host.startsWith("172.")) {
            String[] p = host.split("\\.");
            try {
                int second = Integer.parseInt(p[1]);
                return second >= 16 && second <= 31;
            } catch (RuntimeException e) {
                return false;
            }
        }
        return false;
    }

    public void setServerUrl(String url) {
        String u = url.trim();
        if (!u.startsWith("http://") && !u.startsWith("https://")) u = "http://" + u;
        if (!u.endsWith("/")) u = u + "/";
        prefs.edit().putString("server", u).apply();
        ApiClient.reset();
    }

    /** Last place used on the radar / report screen, so the app reopens where the user was looking. */
    public double[] lastPoint() {
        return new double[]{Double.longBitsToDouble(prefs.getLong("lastLat", Double.doubleToLongBits(41.8819))),
                Double.longBitsToDouble(prefs.getLong("lastLon", Double.doubleToLongBits(-87.6278)))};
    }

    public void setLastPoint(double lat, double lon) {
        prefs.edit().putLong("lastLat", Double.doubleToLongBits(lat)).putLong("lastLon", Double.doubleToLongBits(lon)).apply();
    }
}
