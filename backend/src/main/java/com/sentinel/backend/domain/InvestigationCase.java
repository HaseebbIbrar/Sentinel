package com.sentinel.backend.domain;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "cases")
public class InvestigationCase {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(unique = true, length = 30)
    public String caseNumber;      // e.g. SN-2026-000042

    @OneToOne
    public CrimeReport report;

    @Column(nullable = false)
    public String title;
    @Column(nullable = false, length = 60)
    public String category;
    @Column(length = 2000)
    public String description;

    public double latitude;
    public double longitude;
    public LocalDateTime occurredAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    public Priority priority = Priority.MEDIUM;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    public CaseStatus status = CaseStatus.OPEN;

    @ManyToOne
    public Station station;
    @ManyToOne
    public AppUser assignedOfficer;

    public Integer zoneIndex;      // hotspot zone the model put it in
    public Double riskPercentile;  // forecast risk at that place and hour when the case was opened

    public LocalDateTime createdAt = LocalDateTime.now();
    public LocalDateTime updatedAt = LocalDateTime.now();
    public LocalDateTime closedAt;
}
