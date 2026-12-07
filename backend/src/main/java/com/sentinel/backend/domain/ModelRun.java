package com.sentinel.backend.domain;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** One training run of the models: which k was chosen, how well it did, and the learned parameters. */
@Entity
@Table(name = "model_runs")
public class ModelRun {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    public int version;
    public int k;
    public double silhouette;
    public double inertia;
    public int trainedRecords;
    public double weeksOfData;
    public LocalDateTime dataFrom;
    public LocalDateTime dataTo;
    public LocalDateTime trainedAt = LocalDateTime.now();
    public String trainedBy;
    public long trainingMillis;

    // forecaster evaluation on the held-out last weeks
    public double forecastMae;
    public double baselineMae;
    public double improvementPct;
    public int testCrimes;

    public double refLat;          // projection origin used for clustering
    public double refLon;

    @Column(columnDefinition = "text")
    public String kScoresJson;     // {"8":0.41,"10":0.39,...} silhouette per candidate k

    @Column(columnDefinition = "text")
    public String kInertiaJson;    // {"8":28427.0,...} K-means inertia per candidate k (elbow curve)

    @Column(columnDefinition = "text")
    public String ratesJson;       // forecaster rates[k][168]

    public boolean active;
}
