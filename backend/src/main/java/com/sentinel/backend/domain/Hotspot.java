package com.sentinel.backend.domain;

import jakarta.persistence.*;

/** One K-means zone of a model run, with the statistics shown on the map. */
@Entity
@Table(name = "hotspots")
public class Hotspot {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(optional = false)
    public ModelRun modelRun;

    public int zoneIndex;
    public double centroidLat;
    public double centroidLon;
    public double radiusMeters;    // 75th percentile distance of its crimes from the centre
    public int crimeCount;
    public double densityPerKm2;
    public double densityPercentile; // 0..100 among this run's zones
    public String riskLevel;         // overall level from density
    public String topCategory;
    public int peakHour;             // 0..23
    public int peakDay;              // 1 = Monday ... 7 = Sunday
    public double arrestRate;

    @Column(columnDefinition = "text")
    public String categoriesJson;    // [{"name":"THEFT","count":812},...] top 6
}
