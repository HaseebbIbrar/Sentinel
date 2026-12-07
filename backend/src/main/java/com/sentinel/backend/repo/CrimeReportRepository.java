package com.sentinel.backend.repo;

import com.sentinel.backend.domain.CrimeReport;
import com.sentinel.backend.domain.ReportStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CrimeReportRepository extends JpaRepository<CrimeReport, Long> {
    List<CrimeReport> findByReporterIdOrderByCreatedAtDesc(Long reporterId);

    List<CrimeReport> findByStatusOrderByCreatedAtAsc(ReportStatus status);

    List<CrimeReport> findByStatusAndStationIdOrderByCreatedAtAsc(ReportStatus status, Long stationId);

    long countByStatus(ReportStatus status);
}
