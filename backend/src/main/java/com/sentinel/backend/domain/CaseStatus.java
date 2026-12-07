package com.sentinel.backend.domain;

public enum CaseStatus { OPEN, ASSIGNED, IN_PROGRESS, CLOSED_SOLVED, CLOSED_UNSOLVED;

    public boolean isClosed() { return this == CLOSED_SOLVED || this == CLOSED_UNSOLVED; }
}
