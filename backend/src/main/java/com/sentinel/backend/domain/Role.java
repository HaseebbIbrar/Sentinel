package com.sentinel.backend.domain;

/** The five kinds of account. Officers are created by an admin; only citizens can sign up. */
public enum Role {
    CITIZEN,     // reports crimes, sees the public hotspot map and the safety radar
    OFFICER,     // investigating officer: works the cases assigned to them
    SUPERVISOR,  // station supervisor (SHO): verifies reports, assigns cases, plans patrols
    HEAD,        // department head (SP): all stations, analytics, retrains the models
    ADMIN        // manages accounts and stations
}
