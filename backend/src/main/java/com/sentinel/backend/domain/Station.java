package com.sentinel.backend.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "stations")
public class Station {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false, unique = true)
    public String name;

    @Column(nullable = false, unique = true, length = 20)
    public String code;

    public String address;
    public double latitude;
    public double longitude;

    public Station() {}

    public Station(String name, String code, String address, double latitude, double longitude) {
        this.name = name;
        this.code = code;
        this.address = address;
        this.latitude = latitude;
        this.longitude = longitude;
    }
}
