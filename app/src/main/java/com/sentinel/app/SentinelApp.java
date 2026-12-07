package com.sentinel.app;

import android.app.Application;

import org.osmdroid.config.Configuration;
import org.osmdroid.config.IConfigurationProvider;

import java.io.File;

public class SentinelApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        // OpenStreetMap tiles: identify the app (required by the tile usage policy) and cache tiles privately.
        IConfigurationProvider osm = Configuration.getInstance();
        osm.setUserAgentValue(BuildConfig.APPLICATION_ID);
        File base = new File(getCacheDir(), "osmdroid");
        osm.setOsmdroidBasePath(base);
        osm.setOsmdroidTileCache(new File(base, "tiles"));
    }
}
