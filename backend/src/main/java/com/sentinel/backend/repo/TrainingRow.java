package com.sentinel.backend.repo;

import java.time.LocalDateTime;

/** Only the columns the models need, so training doesn't load whole entities. */
public record TrainingRow(double latitude, double longitude, LocalDateTime occurredAt, String primaryType, boolean arrest) {}
