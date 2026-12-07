package com.sentinel.backend.service;

import com.sentinel.backend.domain.CaseStatus;
import com.sentinel.backend.domain.ReportStatus;
import com.sentinel.backend.domain.Role;
import com.sentinel.backend.domain.Station;
import com.sentinel.backend.repo.*;
import com.sentinel.backend.web.Dtos.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.*;

@Service
public class AnalyticsService {
    private static final EnumSet<CaseStatus> CLOSED = EnumSet.of(CaseStatus.CLOSED_SOLVED, CaseStatus.CLOSED_UNSOLVED);

    private final CrimeRecordRepository records;
    private final CrimeReportRepository reports;
    private final CaseRepository cases;
    private final UserRepository users;
    private final StationRepository stations;
    private final ModelService models;

    public AnalyticsService(CrimeRecordRepository records, CrimeReportRepository reports, CaseRepository cases,
                            UserRepository users, StationRepository stations, ModelService models) {
        this.records = records;
        this.reports = reports;
        this.cases = cases;
        this.users = users;
        this.stations = stations;
        this.models = models;
    }

    @Transactional(readOnly = true)
    public Overview overview() {
        List<NameCount> byCategory = new ArrayList<>();
        for (Object[] row : records.countByType()) {
            if (byCategory.size() == 10) break;
            byCategory.add(new NameCount((String) row[0], ((Number) row[1]).longValue()));
        }

        long[] byHour = new long[24];
        long[] byDay = new long[7];
        TreeMap<YearMonth, Long> byMonth = new TreeMap<>();
        for (LocalDateTime t : records.findAllTimes()) {
            byHour[t.getHour()]++;
            byDay[t.getDayOfWeek().getValue() - 1]++;
            byMonth.merge(YearMonth.from(t), 1L, Long::sum);
        }
        List<NameCount> months = new ArrayList<>();
        byMonth.descendingMap().entrySet().stream().limit(12)
                .forEach(e -> months.add(0, new NameCount(e.getKey().toString(), e.getValue())));

        List<StationStat> st = new ArrayList<>();
        for (Station s : stations.findAll()) {
            st.add(new StationStat(s.id, s.name,
                    cases.countByStationIdAndStatusIn(s.id, CaseService.openStatuses()),
                    cases.countByStationIdAndStatusIn(s.id, CLOSED),
                    users.countByRoleAndStationId(Role.OFFICER, s.id),
                    reports.findByStatusAndStationIdOrderByCreatedAtAsc(ReportStatus.SUBMITTED, s.id).size()));
        }

        ModelSummary model = models.snapshot().map(sn -> models.summary(sn.run())).orElse(null);
        return new Overview(records.count(), reports.count(), reports.countByStatus(ReportStatus.SUBMITTED),
                cases.countByStatusIn(CaseService.openStatuses()), cases.countByStatusIn(CLOSED),
                users.countByRole(Role.OFFICER), users.countByRole(Role.CITIZEN),
                byCategory, byHour, byDay, months, st, model);
    }
}
