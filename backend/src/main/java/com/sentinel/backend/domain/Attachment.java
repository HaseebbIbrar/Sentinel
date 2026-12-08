package com.sentinel.backend.domain;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * A photo attached to a citizen report or to a case. Stored in the database itself (the free hosting
 * plan has no lasting disk); the app shrinks photos before uploading, so each is a few hundred kB.
 */
@Entity
@Table(name = "attachments")
public class Attachment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne
    public CrimeReport report;                 // set for report photos

    @ManyToOne
    public InvestigationCase investigationCase; // set for case photos

    @ManyToOne(optional = false)
    public AppUser uploadedBy;
    public String uploaderName;    // copied so photo lists don't need to load the image data
    @Column(length = 20)
    public String uploaderRole;

    @Column(length = 255)
    public String caption;

    @Column(nullable = false, length = 50)
    public String contentType;
    public long sizeBytes;

    @Column(nullable = false)
    public byte[] data;

    public LocalDateTime createdAt = LocalDateTime.now();
}
