package com.sentinel.backend.domain;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** An in-app message to one user: report reviewed, case assigned, SOS nearby, and so on. */
@Entity
@Table(name = "notifications", indexes = @Index(columnList = "user_id, is_read"))
public class Notification {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(optional = false)
    public AppUser user;

    @Column(nullable = false, length = 20)
    public String type;            // REPORT, CASE, SOS, ACCOUNT

    @Column(nullable = false)
    public String title;

    @Column(length = 1000)
    public String body;

    @Column(length = 20)
    public String refType;         // REPORT or CASE: what tapping it opens
    public Long refId;

    public Double latitude;        // SOS: where help is needed
    public Double longitude;

    @Column(name = "is_read", nullable = false)
    public boolean read;

    public LocalDateTime createdAt = LocalDateTime.now();
}
