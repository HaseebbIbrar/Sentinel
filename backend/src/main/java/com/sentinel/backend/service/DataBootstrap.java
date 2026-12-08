package com.sentinel.backend.service;

import com.sentinel.backend.domain.AppUser;
import com.sentinel.backend.domain.RecordSource;
import com.sentinel.backend.domain.Role;
import com.sentinel.backend.domain.Station;
import com.sentinel.backend.repo.CrimeRecordRepository;
import com.sentinel.backend.repo.StationRepository;
import com.sentinel.backend.repo.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * First start: creates the stations and starter accounts, imports the crime records,
 * and trains the first model. Later starts just load the active model.
 */
@Component
public class DataBootstrap implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DataBootstrap.class);

    private final StationRepository stations;
    private final UserRepository users;
    private final CrimeRecordRepository records;
    private final PasswordEncoder encoder;
    private final OpenDataImporter importer;
    private final ModelService models;
    private final SampleDataService sampleData;
    private final NotificationService notifications;
    private final boolean importEnabled;
    private final boolean seedSampleActivity;
    private final boolean seedDemoUsers;
    private final int refreshDays;

    public DataBootstrap(StationRepository stations, UserRepository users, CrimeRecordRepository records,
                         PasswordEncoder encoder, OpenDataImporter importer, ModelService models,
                         SampleDataService sampleData, NotificationService notifications,
                         @Value("${sentinel.import.enabled:true}") boolean importEnabled,
                         @Value("${sentinel.seed-sample-activity:true}") boolean seedSampleActivity,
                         @Value("${sentinel.seed-demo-users:true}") boolean seedDemoUsers,
                         @Value("${sentinel.import.refresh-days:7}") int refreshDays) {
        this.stations = stations;
        this.users = users;
        this.records = records;
        this.encoder = encoder;
        this.importer = importer;
        this.models = models;
        this.sampleData = sampleData;
        this.notifications = notifications;
        this.importEnabled = importEnabled;
        this.seedSampleActivity = seedSampleActivity;
        this.seedDemoUsers = seedDemoUsers;
        this.refreshDays = refreshDays;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (stations.count() == 0) seedStations();
        if (seedDemoUsers && users.count() == 0) seedUsers();

        // Import the historical records on first start, and refresh them (new crimes only)
        // when the active model is more than a week old, so the hotspots stay current.
        // With no trained model yet, an earlier first import may have been cut off (a hosted server
        // restarted mid-way), so it is topped up; already stored records are skipped.
        boolean loaded = models.loadActive();
        boolean stale = loaded && models.snapshot().get().run().trainedAt
                .isBefore(java.time.LocalDateTime.now().minusDays(refreshDays));
        int added = 0;
        if (importEnabled && (records.countBySource(RecordSource.OPEN_DATA) == 0 || stale || !loaded)) {
            added = importer.importRecent();
        }

        if (added > 0 || !loaded) {
            long n = records.count();
            if (n >= 300) {
                models.train(loaded ? "system (weekly data refresh)" : "system (first start)");
            } else {
                log.warn("Only {} crime records: the model will be trained once there is enough data.", n);
            }
        }
        // Sample reports and cases (added once) so every screen has something to show.
        sampleData.renameLegacyCitizen();
        if (seedSampleActivity && models.snapshot().isPresent()) sampleData.seed();
        notifications.backfillIfEmpty();
        log.info("Sentinel backend ready.");
    }

    private void seedStations() {
        // Fictional stations placed inside the imported data area (central Chicago).
        stations.saveAll(List.of(
                new Station("Central Station", "CEN", "The Loop", 41.8789, -87.6359),
                new Station("Near North Station", "NNO", "Near North Side", 41.9030, -87.6350),
                new Station("Near West Station", "NWE", "Near West Side", 41.8745, -87.6680),
                new Station("South Lakeshore Station", "SLK", "South Loop / Near South", 41.8460, -87.6250)));
        log.info("Created 4 stations");
    }

    private void seedUsers() {
        List<Station> all = stations.findAll();
        user("System Admin", "admin@sentinel.test", "Admin@123", Role.ADMIN, null, null);
        user("Superintendent Ayesha Khan", "head@sentinel.test", "Head@123", Role.HEAD, null, "SP-001");
        String[] supervisors = {"Insp. Bilal Ahmed", "Insp. Sara Malik", "Insp. Omar Farooq", "Insp. Hina Raza"};
        String[][] officers = {
                {"Det. Usman Tariq", "Det. Zainab Ali"},
                {"Det. Hamza Iqbal", "Det. Maryam Shah"},
                {"Det. Fahad Butt", "Det. Noor Fatima"},
                {"Det. Ali Hassan", "Det. Sana Javed"}};
        for (int i = 0; i < all.size() && i < 4; i++) {
            Station s = all.get(i);
            user(supervisors[i], "supervisor" + (i + 1) + "@sentinel.test", "Super@123", Role.SUPERVISOR, s,
                    "SHO-" + s.code);
            for (int j = 0; j < 2; j++) {
                int no = i * 2 + j + 1;
                user(officers[i][j], "officer" + no + "@sentinel.test", "Officer@123", Role.OFFICER, s,
                        "IO-" + s.code + "-" + (j + 1));
            }
        }
        user(SampleDataService.MAIN_CITIZEN_NAME, "citizen@sentinel.test", "Citizen@123", Role.CITIZEN, null, null);
        log.info("Created the starter accounts (see README for the sign-in list)");
    }

    private void user(String name, String email, String password, Role role, Station station, String badge) {
        AppUser u = new AppUser();
        u.fullName = name;
        u.email = email;
        u.passwordHash = encoder.encode(password);
        u.role = role;
        u.station = station;
        u.badgeNumber = badge;
        users.save(u);
    }
}
