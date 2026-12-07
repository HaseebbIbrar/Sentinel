package com.sentinel.backend.ml;

/** Small geographic helpers shared by the models. */
public final class GeoUtil {
    private static final double EARTH_RADIUS_KM = 6371.0088;
    private static final double KM_PER_DEG_LAT = 110.574;
    private static final double KM_PER_DEG_LON_AT_EQUATOR = 111.320;

    private GeoUtil() {}

    /** Great-circle distance in kilometres. */
    public static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * EARTH_RADIUS_KM * Math.asin(Math.min(1.0, Math.sqrt(a)));
    }

    /**
     * Projects lat/lon onto a flat plane in kilometres around a reference point.
     * Over a single city this distortion is negligible, and it lets K-means use
     * ordinary Euclidean distance in real units (km) instead of degrees.
     */
    public static double[] toKm(double lat, double lon, double refLat, double refLon) {
        double x = (lon - refLon) * KM_PER_DEG_LON_AT_EQUATOR * Math.cos(Math.toRadians(refLat));
        double y = (lat - refLat) * KM_PER_DEG_LAT;
        return new double[]{x, y};
    }

    /** Inverse of {@link #toKm}. Returns {lat, lon}. */
    public static double[] toLatLon(double x, double y, double refLat, double refLon) {
        double lat = refLat + y / KM_PER_DEG_LAT;
        double lon = refLon + x / (KM_PER_DEG_LON_AT_EQUATOR * Math.cos(Math.toRadians(refLat)));
        return new double[]{lat, lon};
    }
}
