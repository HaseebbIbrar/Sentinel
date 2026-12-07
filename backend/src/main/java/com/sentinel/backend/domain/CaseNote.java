package com.sentinel.backend.domain;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "case_notes")
public class CaseNote {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(optional = false)
    public InvestigationCase investigationCase;

    @ManyToOne(optional = false)
    public AppUser author;

    @Column(nullable = false, length = 2000)
    public String text;

    public LocalDateTime createdAt = LocalDateTime.now();
}
