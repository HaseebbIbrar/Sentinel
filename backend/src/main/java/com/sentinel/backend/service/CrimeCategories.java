package com.sentinel.backend.service;

import java.util.List;
import java.util.Set;

/**
 * Categories a citizen can report. They match the open dataset's "primary type" values, so a
 * verified report becomes a training record in exactly the same vocabulary as the imported data.
 */
public final class CrimeCategories {
    private CrimeCategories() {}

    public static final List<String> REPORTABLE = List.of(
            "THEFT", "BATTERY", "ASSAULT", "ROBBERY", "BURGLARY", "MOTOR VEHICLE THEFT",
            "CRIMINAL DAMAGE", "DECEPTIVE PRACTICE", "NARCOTICS", "WEAPONS VIOLATION",
            "CRIMINAL TRESPASS", "PUBLIC PEACE VIOLATION", "OTHER OFFENSE");

    /** Violent or weapon-related: raises a new case's priority by one level. */
    public static final Set<String> SEVERE = Set.of(
            "ROBBERY", "ASSAULT", "BATTERY", "WEAPONS VIOLATION", "HOMICIDE",
            "CRIMINAL SEXUAL ASSAULT", "KIDNAPPING", "ARSON");
}
