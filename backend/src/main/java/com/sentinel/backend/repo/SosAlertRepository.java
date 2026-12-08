package com.sentinel.backend.repo;

import com.sentinel.backend.domain.SosAlert;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SosAlertRepository extends JpaRepository<SosAlert, Long> {
    long countByUserIdAndCreatedAtAfter(Long userId, java.time.LocalDateTime after);
}
