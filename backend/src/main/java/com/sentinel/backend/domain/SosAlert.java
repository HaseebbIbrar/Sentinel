package com.sentinel.backend.domain;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** A one-tap SOS: who, where, and which station was alerted. */
@Entity
@Table(name = "sos_alerts")
public class SosAlert {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(optional = false)
    public AppUser user;

    public double latitude;
    public double longitude;
    public Double accuracyMeters;

    @ManyToOne
    public Station nearestStation;
    public double distanceKm;

    public LocalDateTime createdAt = LocalDateTime.now();
}
