package com.sentinel.backend.repo;

import com.sentinel.backend.domain.CaseStatus;
import com.sentinel.backend.domain.InvestigationCase;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface CaseRepository extends JpaRepository<InvestigationCase, Long> {
    List<InvestigationCase> findAllByOrderByUpdatedAtDesc();

    List<InvestigationCase> findByStationIdOrderByUpdatedAtDesc(Long stationId);

    List<InvestigationCase> findByAssignedOfficerIdOrderByUpdatedAtDesc(Long officerId);

    List<InvestigationCase> findByZoneIndexAndStatusIn(Integer zoneIndex, Collection<CaseStatus> statuses);

    long countByStatusIn(Collection<CaseStatus> statuses);

    long countByStationIdAndStatusIn(Long stationId, Collection<CaseStatus> statuses);

    long countByAssignedOfficerIdAndStatusIn(Long officerId, Collection<CaseStatus> statuses);
}
