package com.sentinel.backend.repo;

import com.sentinel.backend.domain.Hotspot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HotspotRepository extends JpaRepository<Hotspot, Long> {
    List<Hotspot> findByModelRunIdOrderByZoneIndex(Long modelRunId);
}
