package com.sentinel.backend.service;

import com.sentinel.backend.domain.*;
import com.sentinel.backend.ml.GeoUtil;
import com.sentinel.backend.repo.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Fills a new installation with believable activity so every screen has something to show: citizen
 * reports from several people (waiting, verified and rejected), and the cases opened from them at every
 * stage (unassigned, assigned, in progress, solved, unsolved) with officers' notes. All people, reports
 * and notes are fictional; the places are real street corners in the data area.
 */
@Service
public class SampleDataService {
    private static final Logger log = LoggerFactory.getLogger(SampleDataService.class);
    private static final int REPORTS = 40;
    private static final int PENDING = 9;
    private static final int REJECTED = 6;

    private record Place(String name, double lat, double lon) {}

    private static final List<Place> PLACES = List.of(
            new Place("State St & Madison St", 41.8820, -87.6278),
            new Place("Michigan Ave & Chicago Ave", 41.8968, -87.6243),
            new Place("Clark St & Division St", 41.9036, -87.6313),
            new Place("Halsted St & Madison St", 41.8818, -87.6473),
            new Place("State St & Roosevelt Rd", 41.8674, -87.6270),
            new Place("Wabash Ave & Congress Pkwy", 41.8757, -87.6261),
            new Place("Grand Ave & Halsted St", 41.8913, -87.6477),
            new Place("Cermak Rd & Wentworth Ave", 41.8527, -87.6320),
            new Place("Ashland Ave & Madison St", 41.8817, -87.6666),
            new Place("Damen Ave & Division St", 41.9031, -87.6767),
            new Place("Racine Ave & Taylor St", 41.8693, -87.6568),
            new Place("LaSalle St & Jackson Blvd", 41.8781, -87.6319),
            new Place("Milwaukee Ave & Chicago Ave", 41.8966, -87.6555),
            new Place("Michigan Ave & Roosevelt Rd", 41.8676, -87.6244),
            new Place("Halsted St & Division St", 41.9035, -87.6487),
            new Place("18th St & Halsted St", 41.8579, -87.6463),
            new Place("Canal St & Roosevelt Rd", 41.8670, -87.6393),
            new Place("Wells St & Kinzie St", 41.8893, -87.6340),
            new Place("Morgan St & Fulton Market", 41.8866, -87.6524),
            new Place("King Dr & 31st St", 41.8383, -87.6170),
            new Place("Ashland Ave & Cermak Rd", 41.8526, -87.6660),
            new Place("Western Ave & Chicago Ave", 41.8957, -87.6868));

    /** Category mix of the sample reports (roughly like the real data: theft most common). */
    private static final String[] MIX = {
            "THEFT", "THEFT", "THEFT", "THEFT", "THEFT", "THEFT", "THEFT", "THEFT", "THEFT",
            "BATTERY", "BATTERY", "BATTERY", "BATTERY", "ASSAULT", "ASSAULT", "ASSAULT",
            "ROBBERY", "ROBBERY", "ROBBERY", "ROBBERY", "BURGLARY", "BURGLARY", "BURGLARY", "BURGLARY",
            "MOTOR VEHICLE THEFT", "MOTOR VEHICLE THEFT", "MOTOR VEHICLE THEFT", "MOTOR VEHICLE THEFT",
            "CRIMINAL DAMAGE", "CRIMINAL DAMAGE", "CRIMINAL DAMAGE", "CRIMINAL DAMAGE",
            "DECEPTIVE PRACTICE", "DECEPTIVE PRACTICE", "DECEPTIVE PRACTICE",
            "NARCOTICS", "WEAPONS VIOLATION", "CRIMINAL TRESPASS", "CRIMINAL TRESPASS", "PUBLIC PEACE VIOLATION"};

    private static final Map<String, String[]> DESCRIPTIONS = Map.ofEntries(
            Map.entry("THEFT", new String[]{
                    "My phone was taken from the table while I was paying at a café near {p}. I only looked away for a moment.",
                    "Someone took my backpack from under my seat on the bus around {p}. It had my laptop and ID card in it.",
                    "My bicycle was stolen from the rack outside my building at {p}. The cable lock was cut.",
                    "A man grabbed my phone out of my hand near {p} and ran off toward the train station."}),
            Map.entry("BATTERY", new String[]{
                    "A man pushed me to the ground after an argument outside a bar near {p}. My arm is bruised.",
                    "Two people were fighting near {p} and one of them punched a bystander who tried to stop them."}),
            Map.entry("ASSAULT", new String[]{
                    "A man threatened me with a broken bottle near {p} and shouted that he would hurt me.",
                    "A group of teenagers surrounded me at the bus stop at {p} and threatened me until the bus came."}),
            Map.entry("ROBBERY", new String[]{
                    "Two men demanded my wallet and phone near {p} and then ran toward the train station.",
                    "I was robbed at knifepoint while walking home near {p}. They took my phone and about $150 in cash."}),
            Map.entry("BURGLARY", new String[]{
                    "I came home and found the back door forced open near {p}. My laptop and jewellery are missing.",
                    "Our shop near {p} was broken into overnight and the cash register was emptied."}),
            Map.entry("MOTOR VEHICLE THEFT", new String[]{
                    "My car (grey Honda Civic) was stolen from street parking near {p} overnight.",
                    "My motorcycle was stolen from the parking lot near {p} between 9 PM and 7 AM."}),
            Map.entry("CRIMINAL DAMAGE", new String[]{
                    "Someone smashed my car window near {p}. Nothing was taken but there is glass everywhere.",
                    "Our shop front near {p} was covered in graffiti and the glass door was cracked this morning."}),
            Map.entry("DECEPTIVE PRACTICE", new String[]{
                    "I paid online for a phone that was never delivered. The seller has stopped answering my messages.",
                    "Someone called pretending to be my bank. I shared a code and $800 was taken from my account."}),
            Map.entry("NARCOTICS", new String[]{
                    "People are openly selling drugs in the alley behind the store near {p} most evenings."}),
            Map.entry("WEAPONS VIOLATION", new String[]{
                    "I saw a man showing a handgun to others outside the convenience store near {p}."}),
            Map.entry("CRIMINAL TRESPASS", new String[]{
                    "A stranger keeps getting into our building's lobby near {p} and sleeping in the stairwell.",
                    "Someone climbed the fence into the closed school yard near {p} late at night."}),
            Map.entry("PUBLIC PEACE VIOLATION", new String[]{
                    "A loud fight with people throwing bottles in the street near {p} after midnight."}));

    private static final Map<String, String[]> LEADS = Map.ofEntries(
            Map.entry("THEFT", new String[]{
                    "Complainant shared the phone's IMEI; it has been flagged with the carriers.",
                    "Café manager shared CCTV: a man in a red cap takes the phone at 18:42. Stills circulated."}),
            Map.entry("ROBBERY", new String[]{
                    "Victim's description: two men, early 20s, one in a grey hoodie, fled toward the station.",
                    "A witness gave a partial plate of a dark sedan seen leaving; running it now."}),
            Map.entry("BURGLARY", new String[]{
                    "Forced entry through the rear door. Prints lifted from the frame and sent to the lab.",
                    "Received the list of stolen items with serial numbers; checking pawn shops nearby."}),
            Map.entry("MOTOR VEHICLE THEFT", new String[]{
                    "Plate and VIN entered in the stolen-vehicle list.",
                    "Traffic camera shows the car heading west at 02:10."}),
            Map.entry("BATTERY", new String[]{
                    "Victim was treated and released; medical report added to the file.",
                    "Bar staff identified the suspect as a regular; interview scheduled."}),
            Map.entry("ASSAULT", new String[]{
                    "Two witnesses at the bus stop confirmed the threats; statements recorded."}),
            Map.entry("CRIMINAL DAMAGE", new String[]{
                    "Photos of the damage added; repair estimate is about $1,200.",
                    "A neighbour's doorbell camera shows two people at the shop front at 23:40."}),
            Map.entry("DECEPTIVE PRACTICE", new String[]{
                    "Bank confirmed the transfer; requested the details of the receiving account.",
                    "Victim forwarded the messages and the number used; it is linked to two other complaints."}),
            Map.entry("NARCOTICS", new String[]{"Plain-clothes observation planned for Friday evening."}),
            Map.entry("WEAPONS VIOLATION", new String[]{"Store CCTV requested; the clerk recognised the man."}),
            Map.entry("CRIMINAL TRESPASS", new String[]{"Building manager agreed to fix the lobby door lock."}),
            Map.entry("PUBLIC PEACE VIOLATION", new String[]{"Spoke to residents; extra patrol requested after midnight."}));

    private static final String[] GENERIC_NOTES = {
            "Visited the scene and spoke to the complainant. Statement recorded.",
            "Requested CCTV footage from the businesses on the block.",
            "Canvassed the block; no further witnesses so far.",
            "Ran the crime-series check: similar incidents nearby are being reviewed together."};

    private static final String[] SOLVED = {
            "Suspect identified from CCTV and arrested. Property recovered and returned to the owner.",
            "Suspect arrested and charged. Victim informed.",
            "Recovered the property at a pawn shop; seller identified and charged."};

    private static final String[] UNSOLVED = {
            "No further leads after the CCTV review and canvass. Closed until new information comes in.",
            "Victim no longer wishes to proceed and there are no other leads."};

    private static final String[] REJECT_REASONS = {
            "This looks like a duplicate of an earlier report from the same place and time, which we are already handling.",
            "There isn't enough detail to act on. Please send a new report with the exact place and time.",
            "This is a civil dispute between neighbours, not a crime. Please contact the community mediation office.",
            "This sounds like lost property rather than theft. Please file a lost-item report at the station.",
            "The pin on the map is far from where you describe. Please send a new report with the correct location.",
            "We couldn't reach you to confirm the details. Please send a new report with a phone number we can call."};

    private static final String[][] CITIZENS = {
            {"Fatima Noor", "fatima@sentinel.test", "0300-1112233"},
            {"Hassan Mirza", "hassan@sentinel.test", "0301-2223344"},
            {"Mehwish Akhtar", "mehwish@sentinel.test", "0302-3334455"},
            {"Danish Qureshi", "danish@sentinel.test", "0303-4445566"},
            {"Rabia Anwar", "rabia@sentinel.test", "0304-5556677"}};

    static final String MAIN_CITIZEN_NAME = "Ahmed Raza";

    private final UserRepository users;
    private final StationRepository stations;
    private final CrimeReportRepository reports;
    private final CaseRepository cases;
    private final CaseNoteRepository notes;
    private final CrimeRecordRepository records;
    private final CaseService caseService;
    private final ModelService models;
    private final PasswordEncoder encoder;

    public SampleDataService(UserRepository users, StationRepository stations, CrimeReportRepository reports,
                             CaseRepository cases, CaseNoteRepository notes, CrimeRecordRepository records,
                             CaseService caseService, ModelService models, PasswordEncoder encoder) {
        this.users = users;
        this.stations = stations;
        this.reports = reports;
        this.cases = cases;
        this.notes = notes;
        this.records = records;
        this.caseService = caseService;
        this.models = models;
        this.encoder = encoder;
    }

    /** Older installations called the citizen account "Demo Citizen": give it a real-looking name. */
    @Transactional
    public void renameLegacyCitizen() {
        users.findByEmailIgnoreCase("citizen@sentinel.test")
                .filter(u -> "Demo Citizen".equals(u.fullName))
                .ifPresent(u -> {
                    u.fullName = MAIN_CITIZEN_NAME;
                    if (u.phone == null) u.phone = "0300-1234567";
                    users.save(u);
                    log.info("Renamed the citizen account to {}", MAIN_CITIZEN_NAME);
                });
    }

    @Transactional
    public void seed() {
        // Added once: the sample citizens' accounts mark that it has been done (a few real reports don't block it).
        if (users.existsByEmailIgnoreCase(CITIZENS[0][1]) || models.snapshot().isEmpty()) return;
        List<AppUser> citizens = new ArrayList<>();
        users.findByEmailIgnoreCase("citizen@sentinel.test").ifPresent(citizens::add);
        for (String[] c : CITIZENS) {
            AppUser u = users.findByEmailIgnoreCase(c[1]).orElseGet(() -> {
                AppUser n = new AppUser();
                n.fullName = c[0];
                n.email = c[1];
                n.phone = c[2];
                n.passwordHash = encoder.encode("Citizen@123");
                n.role = Role.CITIZEN;
                return users.save(n);
            });
            citizens.add(u);
        }
        List<Station> allStations = stations.findAll();
        if (citizens.isEmpty() || allStations.isEmpty()) return;

        Random rnd = new Random(2026);
        LocalDateTime cityNow = models.cityNow();
        LocalDateTime serverNow = LocalDateTime.now();
        List<String> mix = new ArrayList<>(Arrays.asList(MIX));
        Collections.shuffle(mix, rnd);

        // 1. reports, oldest first, spread over the last 30 days (more in the evening, like real crime)
        List<CrimeReport> made = new ArrayList<>();
        for (int i = 0; i < REPORTS; i++) {
            String cat = mix.get(i % mix.size());
            Place place = PLACES.get(rnd.nextInt(PLACES.size()));
            double daysAgo = 30.0 * (REPORTS - i) / REPORTS - rnd.nextDouble() * 0.6;
            int[] hours = {8, 10, 12, 14, 16, 17, 18, 19, 20, 21, 22, 23, 0, 1};
            LocalDateTime occurred = cityNow.minusMinutes((long) (Math.max(0.15, daysAgo) * 1440))
                    .withHour(hours[rnd.nextInt(hours.length)]).withMinute(rnd.nextInt(60)).withSecond(0).withNano(0);
            if (occurred.isAfter(cityNow.minusMinutes(90))) occurred = cityNow.minusMinutes(90 + rnd.nextInt(120));

            CrimeReport r = new CrimeReport();
            r.reporter = i % 5 == 0 ? citizens.get(0) : citizens.get(1 + rnd.nextInt(citizens.size() - 1));
            r.anonymous = rnd.nextDouble() < 0.2;
            r.category = cat;
            String[] d = DESCRIPTIONS.get(cat);
            r.description = d[rnd.nextInt(d.length)].replace("{p}", place.name());
            r.latitude = place.lat() + (rnd.nextDouble() - 0.5) * 0.002;
            r.longitude = place.lon() + (rnd.nextDouble() - 0.5) * 0.002;
            r.address = place.name();
            r.occurredAt = occurred;
            r.createdAt = serverTime(serverNow, cityNow, occurred.plusMinutes(20 + rnd.nextInt(300)));
            r.station = allStations.stream()
                    .min(Comparator.comparingDouble(s -> GeoUtil.haversineKm(s.latitude, s.longitude, r.latitude, r.longitude)))
                    .orElse(null);
            made.add(reports.save(r));
        }

        // 2. the newest stay waiting for review; of the older ones some are rejected, the rest verified
        List<CrimeReport> older = new ArrayList<>(made.subList(0, REPORTS - PENDING));
        Collections.shuffle(older, rnd);
        Set<CrimeReport> rejected = new HashSet<>(older.subList(0, REJECTED));
        List<CrimeReport> verified = new ArrayList<>();
        for (CrimeReport r : made.subList(0, REPORTS - PENDING)) {
            AppUser sup = supervisor(r.station);
            if (sup == null) continue;
            r.reviewedBy = sup;
            r.reviewedAt = clamp(r.createdAt.plusMinutes(60 + rnd.nextInt(600)), serverNow);
            if (rejected.contains(r)) {
                r.status = ReportStatus.REJECTED;
                r.reviewNote = REJECT_REASONS[rnd.nextInt(REJECT_REASONS.length)];
            } else {
                r.status = ReportStatus.VERIFIED;
                r.reviewNote = "Details confirmed with the complainant by phone.";
                verified.add(r);
            }
            reports.save(r);
        }

        // 3. cases: the older the case, the further along it is
        int n = verified.size();
        int solved = 0;
        for (int i = 0; i < n; i++) {
            CrimeReport r = verified.get(i);
            AppUser sup = r.reviewedBy;

            CrimeRecord rec = new CrimeRecord();
            rec.externalId = "RPT-" + r.id;
            rec.source = RecordSource.VERIFIED_REPORT;
            rec.primaryType = r.category;
            rec.description = r.description.length() > 255 ? r.description.substring(0, 255) : r.description;
            rec.locationDescription = r.address;
            rec.occurredAt = r.occurredAt;
            rec.latitude = r.latitude;
            rec.longitude = r.longitude;
            records.save(rec);

            InvestigationCase c = caseService.openFromReport(r, sup);
            r.caseId = c.id;
            reports.save(r);
            LocalDateTime t = r.reviewedAt;
            c.createdAt = t;
            for (CaseNote first : notes.findByInvestigationCaseIdOrderByCreatedAtAsc(c.id)) {
                first.createdAt = t;
                notes.save(first);
            }

            // position from newest (0) to oldest (n-1) decides the stage
            int age = n - 1 - i;
            CaseStatus stage = age < 4 ? CaseStatus.OPEN
                    : age < 9 ? CaseStatus.ASSIGNED
                    : age < 18 ? CaseStatus.IN_PROGRESS
                    : (solved++ < 5 ? CaseStatus.CLOSED_SOLVED : CaseStatus.CLOSED_UNSOLVED);

            if (stage != CaseStatus.OPEN) {
                List<AppUser> officers = users.findByRoleAndStationIdAndActiveTrueOrderByFullName(Role.OFFICER, c.station.id);
                AppUser officer = officers.isEmpty() ? null : officers.get(rnd.nextInt(officers.size()));
                if (officer != null) {
                    t = clamp(t.plusMinutes(60 + rnd.nextInt(420)), serverNow);
                    c.assignedOfficer = officer;
                    c.status = CaseStatus.ASSIGNED;
                    note(c, sup, "Assigned to " + officer.fullName
                            + (officer.badgeNumber != null ? " (" + officer.badgeNumber + ")" : "") + ".", t);

                    if (stage != CaseStatus.ASSIGNED) {
                        t = clamp(t.plusMinutes(120 + rnd.nextInt(1200)), serverNow);
                        c.status = CaseStatus.IN_PROGRESS;
                        note(c, officer, "Status ASSIGNED → IN_PROGRESS: " + GENERIC_NOTES[0], t);
                        String[] leads = LEADS.getOrDefault(r.category, GENERIC_NOTES);
                        int k = 1 + rnd.nextInt(2);
                        for (int j = 0; j < k; j++) {
                            t = clamp(t.plusMinutes(360 + rnd.nextInt(2400)), serverNow);
                            note(c, officer, j == 0 ? leads[rnd.nextInt(leads.length)]
                                    : GENERIC_NOTES[1 + rnd.nextInt(GENERIC_NOTES.length - 1)], t);
                        }
                        if (stage.isClosed()) {
                            t = clamp(t.plusMinutes(1440 + rnd.nextInt(4320)), serverNow);
                            c.status = stage;
                            c.closedAt = t;
                            String[] closing = stage == CaseStatus.CLOSED_SOLVED ? SOLVED : UNSOLVED;
                            note(c, officer, "Status IN_PROGRESS → " + stage + ": " + closing[rnd.nextInt(closing.length)], t);
                        }
                    }
                }
            }
            c.updatedAt = t;
            cases.save(c);
        }
        log.info("Added sample activity: {} citizen reports ({} waiting, {} rejected) and {} cases",
                made.size(), PENDING, rejected.size(), verified.size());
    }

    private AppUser supervisor(Station s) {
        if (s == null) return null;
        List<AppUser> list = users.findByRoleAndStationIdAndActiveTrueOrderByFullName(Role.SUPERVISOR, s.id);
        return list.isEmpty() ? null : list.get(0);
    }

    private void note(InvestigationCase c, AppUser author, String text, LocalDateTime at) {
        CaseNote n = new CaseNote();
        n.investigationCase = c;
        n.author = author;
        n.text = text;
        n.createdAt = at;
        notes.save(n);
    }

    /** Converts a Chicago local time to the server's clock (they can be in different time zones). */
    private static LocalDateTime serverTime(LocalDateTime serverNow, LocalDateTime cityNow, LocalDateTime cityTime) {
        return clamp(serverNow.minus(Duration.between(cityTime, cityNow)), serverNow);
    }

    private static LocalDateTime clamp(LocalDateTime t, LocalDateTime now) {
        LocalDateTime limit = now.minusMinutes(5);
        return t.isAfter(limit) ? limit : t;
    }
}
