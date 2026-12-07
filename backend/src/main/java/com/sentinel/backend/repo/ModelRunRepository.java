package com.sentinel.backend.repo;

import com.sentinel.backend.domain.ModelRun;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ModelRunRepository extends JpaRepository<ModelRun, Long> {
    Optional<ModelRun> findFirstByActiveTrueOrderByVersionDesc();

    List<ModelRun> findAllByOrderByVersionDesc();

    @Query("select coalesce(max(m.version), 0) from ModelRun m")
    int maxVersion();

    @Modifying
    @Query("update ModelRun m set m.active = false where m.active = true")
    void deactivateAll();
}
