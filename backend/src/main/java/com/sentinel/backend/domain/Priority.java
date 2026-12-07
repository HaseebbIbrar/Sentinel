package com.sentinel.backend.domain;

public enum Priority { LOW, MEDIUM, HIGH, CRITICAL;

    public Priority bump() { return this == CRITICAL ? CRITICAL : values()[ordinal() + 1]; }
}
