package com.sentinel.backend.domain;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** A crime reported by a citizen, waiting for (or after) a supervisor's review. */
@Entity
@Table(name = "crime_reports")
public class CrimeReport {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(optional = false)
    public AppUser reporter;

    public boolean anonymous;      // hides the reporter from officers; still linked for "My reports"

    @Column(nullable = false, length = 60)
    public String category;

    @Column(length = 2000)
    public String description;

    public double latitude;
    public double longitude;
    public String address;
    public LocalDateTime occurredAt;
    public LocalDateTime createdAt = LocalDateTime.now();

    @ManyToOne
    public Station station;        // nearest station, which reviews it

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    public ReportStatus status = ReportStatus.SUBMITTED;

    @Column(length = 1000)
    public String reviewNote;
    @ManyToOne
    public AppUser reviewedBy;
    public LocalDateTime reviewedAt;
    public Long caseId;            // set when verified
}
