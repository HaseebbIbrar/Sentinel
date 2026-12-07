package com.sentinel.backend.domain;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** One historical crime. This table is the models' training data. */
@Entity
@Table(name = "crime_records", indexes = {
        @Index(name = "idx_crime_time", columnList = "occurredAt"),
        @Index(name = "idx_crime_type", columnList = "primaryType"),
        @Index(name = "idx_crime_lat", columnList = "latitude")
})
public class CrimeRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "crime_seq")
    @SequenceGenerator(name = "crime_seq", sequenceName = "crime_record_seq", allocationSize = 500)
    public Long id;

    @Column(unique = true, length = 40)
    public String externalId;      // id in the source dataset, so a re-import never duplicates

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    public RecordSource source;

    @Column(nullable = false, length = 60)
    public String primaryType;
    public String description;
    public String locationDescription;

    @Column(nullable = false)
    public LocalDateTime occurredAt;
    public double latitude;
    public double longitude;
    public boolean arrest;
}
