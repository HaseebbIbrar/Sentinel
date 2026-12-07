package com.sentinel.backend.repo;

import com.sentinel.backend.domain.CrimeRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;

public interface CrimeRecordRepository extends JpaRepository<CrimeRecord, Long> {

    @Query("select new com.sentinel.backend.repo.TrainingRow(" +
           "r.latitude, r.longitude, r.occurredAt, r.primaryType, r.arrest) from CrimeRecord r")
    List<TrainingRow> findTrainingRows();

    @Query("select r.primaryType, count(r) from CrimeRecord r group by r.primaryType order by count(r) desc")
    List<Object[]> countByType();

    @Query("select r.occurredAt from CrimeRecord r")
    List<LocalDateTime> findAllTimes();

    @Query("select r from CrimeRecord r where r.primaryType = :type " +
           "and r.latitude between :minLat and :maxLat and r.longitude between :minLon and :maxLon " +
           "and r.occurredAt between :from and :to")
    List<CrimeRecord> findNearby(String type, double minLat, double maxLat, double minLon, double maxLon,
                                 LocalDateTime from, LocalDateTime to);

    boolean existsByExternalId(String externalId);

    @Query("select r.externalId from CrimeRecord r where r.externalId is not null")
    List<String> findExternalIds();

    long countBySource(com.sentinel.backend.domain.RecordSource source);
}
