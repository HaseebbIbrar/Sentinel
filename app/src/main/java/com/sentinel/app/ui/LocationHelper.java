package com.sentinel.app.ui;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Looper;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

/** Asks for location permission if needed, then delivers one location fix. Uses only the Android framework. */
public class LocationHelper {
    public interface Callback {
        void onLocation(double lat, double lon);

        void onUnavailable(String reason);
    }

    private final ComponentActivity activity;
    private final ActivityResultLauncher<String[]> permission;
    private Callback pending;

    /** Must be created in onCreate (registers a permission request). */
    public LocationHelper(ComponentActivity activity) {
        this.activity = activity;
        this.permission = activity.registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), r -> {
            if (granted()) fetch();
            else if (pending != null) pending.onUnavailable("Location permission was not granted");
        });
    }

    public void request(Callback cb) {
        pending = cb;
        if (granted()) fetch();
        else permission.launch(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION});
    }

    private boolean granted() {
        return ContextCompat.checkSelfPermission(activity, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(activity, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    @SuppressLint("MissingPermission")
    private void fetch() {
        LocationManager lm = (LocationManager) activity.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) {
            pending.onUnavailable("No location service on this device");
            return;
        }
        Location best = null;
        for (String p : lm.getProviders(true)) {
            Location l = lm.getLastKnownLocation(p);
            if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
        }
        if (best != null) {
            pending.onLocation(best.getLatitude(), best.getLongitude());
            return;
        }
        String provider = lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ? LocationManager.GPS_PROVIDER
                : lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ? LocationManager.NETWORK_PROVIDER : null;
        if (provider == null) {
            pending.onUnavailable("Turn on location (GPS) and try again");
            return;
        }
        if (Build.VERSION.SDK_INT >= 30) {
            lm.getCurrentLocation(provider, null, activity.getMainExecutor(), l -> {
                if (l != null) pending.onLocation(l.getLatitude(), l.getLongitude());
                else pending.onUnavailable("Couldn't get a location fix yet");
            });
        } else {
            lm.requestSingleUpdate(provider, new LocationListener() {
                @Override public void onLocationChanged(@NonNull Location l) { pending.onLocation(l.getLatitude(), l.getLongitude()); }
                @Override public void onProviderEnabled(@NonNull String p) {}
                @Override public void onProviderDisabled(@NonNull String p) {}
                @Override public void onStatusChanged(String p, int s, Bundle b) {}
            }, Looper.getMainLooper());
        }
    }
}
