package com.sentinel.backend.domain;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "app_users")
public class AppUser {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false)
    public String fullName;

    @Column(nullable = false, unique = true)
    public String email;           // stored lower-case; the login name

    @Column(nullable = false)
    public String passwordHash;    // BCrypt, never the raw password

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    public Role role;

    public String badgeNumber;     // officers only
    public String phone;

    @ManyToOne
    public Station station;        // officers, supervisors; null for citizens, head, admin

    public boolean active = true;

    /** Set when the administrator resets the password: the user must choose a new one at next sign-in. */
    @Column(nullable = false, columnDefinition = "boolean default false")
    public boolean mustChangePassword;
    public LocalDateTime createdAt = LocalDateTime.now();
}
