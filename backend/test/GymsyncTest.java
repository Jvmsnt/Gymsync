import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Zero-dependency unit and HTTP API integration test suite for GymSync.
 */
public final class GymsyncTest {
    private static int passed = 0;
    private static int failed = 0;

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    private static void runTest(String name, ThrowingRunnable test) {
        try {
            test.run();
            passed++;
            System.out.println("[PASS] " + name);
        } catch (Throwable t) {
            failed++;
            System.out.println("[FAIL] " + name + " -> " + t.getClass().getSimpleName() + ": " + t.getMessage());
        }
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    private static void assertEquals(Object expected, Object actual, String msg) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(msg + " (expected=" + expected + ", actual=" + actual + ")");
        }
    }

    private static void assertNear(double expected, double actual, String msg) {
        if (Math.abs(expected - actual) > 0.001) {
            throw new AssertionError(msg + " (expected=" + expected + ", actual=" + actual + ")");
        }
    }

    // -------------------------------------------------------------------------
    // Journey 1: Business Rules (Unit)
    // -------------------------------------------------------------------------

    private static void testRateNormalizationAndFees() {
        assertEquals("Regular", RateTier.normalize("regular"), "Regular normalization");
        assertEquals("Regular", RateTier.normalize(""), "Blank defaults to Regular");
        assertEquals("Student", RateTier.normalize("Student"), "Student normalization");
        assertEquals("Senior", RateTier.normalize("Senior Citizen"), "Senior alias normalization");
        assertEquals("PWD", RateTier.normalize("pwd"), "PWD normalization");
        assertEquals(null, RateTier.normalize("VIP"), "Invalid rate returns null");

        assertTrue(!RateTier.forRecord("Regular").needsId(), "Regular should not require discount ID");
        assertTrue(RateTier.forRecord("Student").needsId(), "Student requires discount ID");
        assertTrue(RateTier.forRecord("Senior").needsId(), "Senior requires discount ID");
        assertTrue(RateTier.forRecord("PWD").needsId(), "PWD requires discount ID");

        assertNear(100.0, RateTier.forRecord("Regular").walkIn, "Regular walk-in fee");
        assertNear(85.0, RateTier.forRecord("Student").walkIn, "Student walk-in fee");
        assertNear(80.0, RateTier.forRecord("Senior").walkIn, "Senior walk-in fee");
        assertNear(80.0, RateTier.forRecord("PWD").walkIn, "PWD walk-in fee");

        assertNear(1000.0, RateTier.forRecord("Regular").monthly, "Regular monthly fee");
        assertNear(850.0, RateTier.forRecord("Student").monthly, "Student monthly fee");
        assertNear(800.0, RateTier.forRecord("Senior").monthly, "Senior monthly fee");
        assertNear(800.0, RateTier.forRecord("PWD").monthly, "PWD monthly fee");
    }

    private static void testMembershipReport() {
        LocalDate today = LocalDate.of(2026, 12, 16);
        var empty = MembershipReport.summarize(List.of(), List.of(), today);
        assertEquals("0%", empty.share(0), "Empty report has no shares");

        List<User> members = new java.util.ArrayList<>();
        List<Membership> passes = new java.util.ArrayList<>();
        for (int id = 1; id <= 5; id++) {
            var member = new User();
            member.userId = id;
            member.role = "Member";
            member.firstName = "Member";
            member.lastName = String.valueOf(id);
            members.add(member);
        }
        int[] endOffsets = {0, 7, 8, -1, -30};
        for (int i = 0; i < endOffsets.length; i++) {
            var pass = new Membership();
            pass.userId = i == 4 ? 1 : i + 1;
            pass.endDate = today.plusDays(endOffsets[i]);
            pass.startDate = pass.endDate.minusMonths(1);
            pass.feePaid = 800 + i;
            passes.add(pass);
        }
        var report = MembershipReport.summarize(members, passes, today);
        assertEquals(3, report.active(), "Latest pass wins regardless of insertion order");
        assertEquals(2, report.expired(), "Expired and missing passes");
        assertEquals("60.0%", report.share(report.active()), "Active share");
        assertEquals(List.of(0L, 7L), report.expiring().stream().map(MembershipReport.Expiry::days).toList(),
                "Expiry window includes today and day seven only");
        assertEquals(List.of("2026-11", "2026-10"),
                report.months().keySet().stream().map(Object::toString).toList(), "Newest month first");
        var november = report.months().get(java.time.YearMonth.of(2026, 11));
        assertEquals(4, november.count(), "Monthly cycles");
        assertNear(3206, november.revenue(), "Monthly payments");
        assertNear(4010, report.revenue(), "All payments including older passes");

        try (var repo = new DataRepository("memory", "")) {
            repo.users.addAll(members);
            repo.memberships.addAll(passes);
            var alerts = MembershipAlert.from(repo, today);
            assertEquals(List.of("0 days remaining", "7 days remaining", "1 days overdue", "No pass"),
                    alerts.stream().map(MembershipAlert::timeline).toList(), "Alert order and expiry window");
            assertEquals(List.of("Expiring Soon", "Expiring Soon", "Expired", "Expired"),
                    alerts.stream().map(MembershipAlert::status).toList(), "Alert labels");
            var tie = new Membership();
            tie.userId = 1;
            tie.membershipId = 99;
            tie.endDate = today;
            repo.memberships.add(0, tie);
            assertEquals(tie, Membership.latestByMember(repo.getAllMemberships()).get(1),
                    "Higher pass ID wins when dates match");
            assertEquals(tie, repo.getLatestMembership(1), "Single and batch lookups agree");
        }
    }

    private static void testRenewalDateCalculation() {
        LocalDate today = LocalDate.of(2028, 1, 31);
        var member = makeMember("preview", "Test", "Preview");
        member.discountType = "Student";
        member.discountIdNo = "ST-1";
        try (var repo = new DataRepository("memory", "")) {
            var preview = Renewal.preview(member, null, today);
            assertEquals(today, preview.start(), "First pass starts today");
            var latest = repo.registerMemberWithPass(member, null, today.minusMonths(1), today, null);
            var due = Renewal.preview(member, latest, today);
            var saved = repo.renew(member.userId, today, due.revision());
            assertEquals(due.start(), saved.startDate, "Renew on expiry date");
            assertEquals(LocalDate.of(2028, 2, 29), saved.endDate, "Leap year month end");
            assertNear(850, saved.feePaid, "Student renewal");
            assertEquals("ST-1", saved.discountIdNo, "Proof retained");
            assertEquals(saved.endDate, Renewal.preview(member, saved, today).start(), "Active days retained");
            var later = saved.endDate.plusDays(2);
            assertEquals(later, Renewal.preview(member, saved, later).start(), "Lapsed pass starts today");
            try {
                repo.renew(member.userId, today, due.revision());
                throw new AssertionError("Stale renewal accepted");
            } catch (java.util.ConcurrentModificationException expected) {
                assertEquals(2, repo.getMembershipsByUser(member.userId).size(), "No extra charge");
            }
        }
    }

    private static void testCheckInDraft() {
        try (var repo = new DataRepository("memory", "")) {
            GymsyncDemoSeeds.seedExercises(repo);
            var member = makeMember("draft", "Test", "Draft");
            var today = LocalDate.now();
            repo.registerMemberWithPass(member, null, today, today.plusMonths(1), null);
            try {
                repo.checkIn(member.userId, "Sunday");
                throw new AssertionError("Unscheduled day accepted");
            } catch (IllegalArgumentException expected) {
                assertTrue(expected.getMessage().contains("Monday"), "Expected available days");
                assertTrue(repo.getAllWorkoutPlans().isEmpty(), "No orphan plan");
                assertTrue(repo.getMemberCheckIns().isEmpty(), "No rejected visit");
            }
            var first = repo.checkIn(member.userId, "Monday");
            assertTrue(!first.alreadyCheckedIn() && !first.visit().reservations.isEmpty(), "New slots");
            var retry = repo.checkIn(member.userId, "Monday");
            assertTrue(retry.alreadyCheckedIn() && retry.visit() == first.visit(), "Reuse open visit");
            assertEquals(1, repo.getAllWorkoutPlans().size(), "One plan");
            repo.checkOutMember(first.visit().checkinId);
            assertTrue(repo.checkIn(member.userId, "Monday").visit().checkinId != first.visit().checkinId,
                    "New visit after checkout");
        }
    }

    private static void testRuleBasedWorkoutGeneration() {
        DataRepository repo = new DataRepository();
        repo.initializeDatabase();
        List<Exercise> all = repo.getAllExercises();

        WorkoutPlan bulk = WorkoutPlanner.generateRuleBasedPlan(
                10, "Bulk", "Beginner", 3, "Full Gym", true, all);
        assertTrue(!bulk.exercises.isEmpty(), "Bulk plan should contain exercises");
        assertEquals(4, bulk.exercises.get(0).sets, "Bulk plan strength sets should be 4");

        WorkoutPlan cutting = WorkoutPlanner.generateRuleBasedPlan(
                11, "Cutting", "Beginner", 3, "Full Gym", true, all);
        assertTrue(cutting.exercises.stream().anyMatch(e -> e.sets == 3), "Cutting plan uses 3 sets for strength");
        assertTrue(cutting.exercises.stream().anyMatch(e ->
                "Full Body".equalsIgnoreCase(e.muscleGroup)
                        || e.exerciseName.toLowerCase(Locale.ROOT).contains("lunge")
                        || e.exerciseName.toLowerCase(Locale.ROOT).contains("plank")),
                "Cutting plan includes cardio/conditioning finisher");

        WorkoutPlan noMachines = WorkoutPlanner.generateRuleBasedPlan(
                12, "General Fitness", "Intermediate", 3, "Full Gym", false, all);
        assertTrue(!noMachines.exercises.isEmpty(), "No-machines plan should not be empty");
        assertTrue(noMachines.exercises.stream().noneMatch(e -> Exercise.isMachineEquipment(e.equipment)),
                "includeMachines=false must exclude all machine equipment");
    }

    // -------------------------------------------------------------------------
    // Journey 2: Repository & Floor Scheduling (Integration)
    // -------------------------------------------------------------------------

    private static void testAtomicRegistrationAndWalkInUpgrade() {
        DataRepository repo = new DataRepository();
        repo.initializeDatabase();

        WalkInVisit walkIn = repo.addWalkIn("Test Guest", "0917-555-0900", "Student", "STU-99", 85.0, "Trial");
        assertTrue(walkIn.walkinId > 0, "Walk-in ID assigned");
        assertTrue(!walkIn.isUpgraded(), "New walk-in is not upgraded yet");

        User member = new User();
        member.username = "test_upgrade_user";
        member.role = "Member";
        member.firstName = "Test";
        member.lastName = "Guest";
        member.contactNo = "0917-555-0900";
        member.emergencyContactName = "Emergency Contact";
        member.emergencyContactNo = "0917-555-0901";
        member.fitnessLevel = "Beginner";
        member.discountType = "Student";
        member.discountIdNo = "STU-99";
        member.fitnessGoal = "Bulk";

        LocalDate today = LocalDate.now();
        Membership pass = repo.registerMemberWithPass(member, "pass1234", today, today.plusMonths(1), walkIn.walkinId);
        assertTrue(member.userId > 0, "Member ID assigned");
        assertEquals("Active", pass.getComputedStatus(today), "Issued pass is active");
        assertNear(850.0, pass.feePaid, "Student discounted fee recorded");
        assertEquals(Integer.valueOf(member.userId), repo.getWalkInById(walkIn.walkinId).upgradedUserId,
                "Walk-in linked to upgraded user");

        boolean duplicateThrew = false;
        try {
            User second = new User();
            second.username = "test_upgrade_dup";
            second.role = "Member";
            second.firstName = "Dup";
            second.lastName = "User";
            second.contactNo = "0917-555-0902";
            repo.registerMemberWithPass(second, "pass1234", today, today.plusMonths(1), walkIn.walkinId);
        } catch (IllegalArgumentException expected) {
            duplicateThrew = true;
        }
        assertTrue(duplicateThrew, "Duplicate walk-in upgrade must throw IllegalArgumentException");
    }

    private static void testNewestFirstSorting() {
        DataRepository repo = new DataRepository();
        repo.initializeDatabase();
        repo.addWalkIn("Newest WalkIn", "", "Regular", "", 100.0, "");

        List<WalkInVisit> walkIns = repo.getWalkIns();
        for (int i = 1; i < walkIns.size(); i++) {
            WalkInVisit prev = walkIns.get(i - 1);
            WalkInVisit curr = walkIns.get(i);
            int cmp = prev.visitDate.compareTo(curr.visitDate);
            assertTrue(cmp >= 0, "Walk-ins must be descending by visitDate");
            if (cmp == 0) {
                assertTrue(prev.walkinId > curr.walkinId, "Same-day walk-ins must be descending by ID");
            }
        }

        List<MemberCheckIn> checkIns = repo.getMemberCheckIns();
        for (int i = 1; i < checkIns.size(); i++) {
            MemberCheckIn prev = checkIns.get(i - 1);
            MemberCheckIn curr = checkIns.get(i);
            int cmp = prev.visitDate.compareTo(curr.visitDate);
            assertTrue(cmp >= 0, "Check-ins must be descending by visitDate");
            if (cmp == 0) {
                assertTrue(prev.checkinId > curr.checkinId, "Same-day check-ins must be descending by ID");
            }
        }
    }

    private static StationReservation slot(String station, String holder, int start, int end) {
        var slot = new StationReservation();
        slot.stationName = station;
        slot.memberName = holder;
        slot.startMinute = start;
        slot.endMinute = end;
        return slot;
    }

    private static void testStationOccupancy() {
        try (var repo = new DataRepository()) {
            var exercise = new Exercise();
            exercise.equipment = "Dumbbell";
            repo.exercises.add(exercise);
            var slots = List.of(slot("Bench", "Later", 80, 92), slot("Bench", "First", 70, 82),
                    slot("Press", "Current", 60, 72), slot("Rack", "Finished", 48, 60),
                    slot("Dumbbell", "A", 55, 67), slot("Dumbbell", "B", 52, 64));
            var rows = new ApiResponses(repo).buildStationOccupancyList(slots, 60).stream()
                    .map(row -> GymsyncCodec.parseFlatJson(row.json)).toList();
            assertEquals(List.of("Occupied", "In Use", "Scheduled", "Open"),
                    rows.stream().map(row -> row.get("status")).toList(), "Availability and priority at slot boundaries");
            assertEquals("A +1", rows.get(1).get("currentHolder"), "Shared floor holder count");
            assertEquals(StationReservation.formatMinute(55) + " - " +
                    StationReservation.formatMinute(64), rows.get(1).get("timeWindow"), "Earliest release");
            assertEquals("Next: First", rows.get(2).get("currentHolder"), "Earliest future slot");
            assertEquals("2", rows.get(2).get("queuedSlots"), "Upcoming count");
        }
    }

    private static void testConflictFreeStationReservation() {
        DataRepository repo = new DataRepository();
        repo.initializeDatabase();

        LocalDate today = LocalDate.now();
        String todayDay = today.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.US);

        User m1 = makeMember("sched_one", "Alice", "One");
        User m2 = makeMember("sched_two", "Bob", "Two");
        repo.registerMemberWithPass(m1, "pass1234", today, today.plusMonths(1), null);
        repo.registerMemberWithPass(m2, "pass1234", today, today.plusMonths(1), null);

        Exercise mach1 = repo.getExerciseById(3); // Assisted Pull-Up Machine (not in seed plans)
        Exercise mach2 = repo.getExerciseById(5); // Pec Deck Butterfly Machine (not in seed plans)

        WorkoutPlan p1 = new WorkoutPlan();
        p1.userId = m1.userId;
        p1.planType = "custom";
        p1.goal = "Test Split 1";
        p1.dateCreated = today;
        p1.exercises.add(makePlanEx(mach1, todayDay, 3, "10-12"));
        p1.exercises.add(makePlanEx(mach2, todayDay, 3, "10-12"));
        repo.saveWorkoutPlan(p1);

        WorkoutPlan p2 = new WorkoutPlan();
        p2.userId = m2.userId;
        p2.planType = "custom";
        p2.goal = "Test Split 2";
        p2.dateCreated = today;
        p2.exercises.add(makePlanEx(mach1, todayDay, 3, "10-12"));
        p2.exercises.add(makePlanEx(mach2, todayDay, 3, "10-12"));
        repo.saveWorkoutPlan(p2);

        MemberCheckIn ci1 = repo.checkInMemberAndReserveStations(m1.userId);
        MemberCheckIn ci2 = repo.checkInMemberAndReserveStations(m2.userId);

        assertTrue(ci1.reservations.size() == 2 && ci2.reservations.size() == 2,
                "Both members should receive 2 station slots");

        boolean anyRotated = ci2.reservations.stream().anyMatch(sr -> sr.rotated);
        assertTrue(anyRotated, "Second member should auto-rotate away from occupied machine");

        for (StationReservation s1 : ci1.reservations) {
            for (StationReservation s2 : ci2.reservations) {
                if (s1.stationName.equalsIgnoreCase(s2.stationName)) {
                    boolean overlaps = s1.startMinute < s2.endMinute && s1.endMinute > s2.startMinute;
                    assertTrue(!overlaps, "Single-user machine " + s1.stationName + " must not overlap");
                }
            }
        }

        MemberCheckIn afterOut = repo.checkOutMember(ci1.checkinId);
        assertTrue(!afterOut.isCheckedIn(), "Check-out marks member no longer checked in");
    }

    private static User makeMember(String username, String first, String last) {
        User u = new User();
        u.username = username;
        u.role = "Member";
        u.firstName = first;
        u.lastName = last;
        u.contactNo = "0917-555-0001";
        u.emergencyContactName = "Emergency";
        u.emergencyContactNo = "0917-555-0002";
        u.fitnessLevel = "Beginner";
        u.fitnessGoal = "Bulk";
        return u;
    }

    private static WorkoutPlanExercise makePlanEx(Exercise ex, String day, int sets, String reps) {
        WorkoutPlanExercise wpe = new WorkoutPlanExercise();
        wpe.exerciseId = ex.exerciseId;
        wpe.exerciseName = ex.name;
        wpe.muscleGroup = ex.muscleGroup;
        wpe.equipment = ex.equipment;
        wpe.dayOfWeek = day;
        wpe.sets = sets;
        wpe.reps = reps;
        return wpe;
    }

    // -------------------------------------------------------------------------
    // Journey 4 (Unit part): Salted PBKDF2 & Transparent Legacy Upgrade
    // -------------------------------------------------------------------------

    private static void testPasswordsUseUniqueSaltedPbkdf2AndUpgradeLegacySha256() {
        DataRepository repo = new DataRepository();
        repo.initializeDatabase();

        User u1 = makeMember("pbkdf2_u1", "Salt", "One");
        User u2 = makeMember("pbkdf2_u2", "Salt", "Two");
        repo.saveUser(u1, "SamePass123!");
        repo.saveUser(u2, "SamePass123!");

        assertTrue(u1.passwordHash != null && u1.passwordHash.startsWith("pbkdf2$"),
                "New password hash must use pbkdf2$ format, got: " + u1.passwordHash);
        assertTrue(u2.passwordHash != null && u2.passwordHash.startsWith("pbkdf2$"),
                "Second user hash must use pbkdf2$ format");
        assertTrue(!u1.passwordHash.equals(u2.passwordHash),
                "Identical passwords must produce distinct salted hashes");

        assertTrue(repo.authenticate("pbkdf2_u1", "SamePass123!") != null,
                "Valid PBKDF2 password must authenticate");
        assertTrue(repo.authenticate("pbkdf2_u1", "WrongPass") == null,
                "Invalid password must be rejected");

        u1.passwordHash = SecurityUtil.sha256("Legacy123!");
        User upgraded = repo.authenticate("pbkdf2_u1", "Legacy123!");
        assertTrue(upgraded != null, "Legacy SHA-256 user must still authenticate");
        assertTrue(upgraded.passwordHash.startsWith("pbkdf2$"),
                "Successful legacy login must transparently upgrade hash to pbkdf2$");

        assertEquals("https://example.com/demo.gif",
                SecurityUtil.validateExternalMediaUri("https://example.com/demo.gif").toString(),
                "Valid https URL passes validation");
        boolean rejectedFile = false;
        try {
            SecurityUtil.validateExternalMediaUri("file:///etc/passwd");
        } catch (IllegalArgumentException expected) {
            rejectedFile = true;
        }
        assertTrue(rejectedFile, "Non-HTTP(S) URI like file:// must be rejected");
    }

    // -------------------------------------------------------------------------
    // Journey 3 & 4 (HTTP API Integration)
    // -------------------------------------------------------------------------

    private static HttpClient newCookieClient() {
        CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        return HttpClient.newBuilder().cookieHandler(cookies).build();
    }

    private static HttpResponse<String> req(HttpClient client, String baseUrl, String method, String path, String jsonBody)
            throws IOException, InterruptedException {
        HttpRequest.Builder b = HttpRequest.newBuilder().uri(URI.create(baseUrl + path));
        if (jsonBody != null) {
            b.header("Content-Type", "application/json");
            b.method(method, HttpRequest.BodyPublishers.ofString(jsonBody));
        } else {
            b.method(method, HttpRequest.BodyPublishers.noBody());
        }
        return client.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static int rawHttpStatus(int port, String method, String path, String headers, String body)
            throws IOException {
        byte[] bodyBytes = body != null ? body.getBytes(StandardCharsets.UTF_8) : new byte[0];
        StringBuilder raw = new StringBuilder();
        raw.append(method).append(' ').append(path).append(" HTTP/1.1\r\n");
        raw.append("Host: 127.0.0.1:").append(port).append("\r\n");
        raw.append("Connection: close\r\n");
        if (headers != null && !headers.isEmpty()) {
            raw.append(headers);
            if (!headers.endsWith("\r\n")) raw.append("\r\n");
        }
        if (body != null) {
            raw.append("Content-Length: ").append(bodyBytes.length).append("\r\n");
        }
        raw.append("\r\n");
        try (Socket sock = new Socket("127.0.0.1", port)) {
            OutputStream out = sock.getOutputStream();
            out.write(raw.toString().getBytes(StandardCharsets.US_ASCII));
            if (bodyBytes.length > 0) out.write(bodyBytes);
            out.flush();
            BufferedReader reader = new BufferedReader(new InputStreamReader(sock.getInputStream(), StandardCharsets.US_ASCII));
            String statusLine = reader.readLine();
            if (statusLine == null) return -1;
            String[] parts = statusLine.split(" ");
            return parts.length >= 2 ? Integer.parseInt(parts[1]) : -1;
        }
    }

    private static String extractSessionCookieValue(HttpResponse<?> resp) {
        String sc = resp.headers().firstValue("Set-Cookie").orElse("");
        int semi = sc.indexOf(';');
        return semi > 0 ? sc.substring(0, semi).trim() : sc.trim();
    }

    private static void testLocalDiskPersistenceAcrossRestarts() throws Exception {
        Path tempDir = Files.createTempDirectory("gymsync-persist-test");
        Path storeFile = tempDir.resolve("gymsync.dat");
        try {
            DataRepository repo1 = new DataRepository(storeFile.toString(), "");
            repo1.initializeDatabase(() -> "FirstPass123!");

            LocalDate today = LocalDate.now();
            String todayDay = today.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.US);

            User member = makeMember("persist_member", "Persist", "User");
            repo1.registerMemberWithPass(member, "Pass1234!", today, today.plusMonths(1), null);
            repo1.addWalkIn("Persist Guest", "0917-555-8888", "Regular", "", 100.0, "Carry over");

            WorkoutPlan plan = new WorkoutPlan();
            plan.userId = member.userId;
            plan.planType = "custom";
            plan.goal = "Persistence Custom Split";
            plan.dateCreated = today;
            plan.exercises.add(makePlanEx(repo1.getExerciseById(3), todayDay, 3, "10-12"));
            repo1.saveWorkoutPlan(plan);

            MemberCheckIn ci1 = repo1.checkInMemberAndReserveStations(member.userId);
            assertTrue(Files.isRegularFile(storeFile), "Local persistence file must be created at " + storeFile);

            repo1.close();
            DataRepository repo2 = new DataRepository(storeFile.toString(), "");
            repo2.initializeDatabase();

            User reloaded = repo2.authenticate("persist_member", "Pass1234!");
            assertTrue(reloaded != null, "Persisted member must authenticate after reload");
            Membership reloadedPass = repo2.getLatestMembership(reloaded.userId);
            assertTrue(reloadedPass != null && "Active".equals(reloadedPass.getComputedStatus(today)),
                    "Persisted active membership must survive reload");
            assertTrue(repo2.getWalkIns().stream().anyMatch(w -> "Persist Guest".equals(w.fullName)),
                    "Persisted walk-in must survive reload");
            assertTrue(repo2.getWorkoutPlansByUser(reloaded.userId).stream()
                            .anyMatch(p -> "Persistence Custom Split".equals(p.goal)),
                    "Persisted custom workout plan must survive reload");
            MemberCheckIn reloadedCi = repo2.getMemberCheckInById(ci1.checkinId);
            assertTrue(reloadedCi != null && !reloadedCi.reservations.isEmpty(),
                    "Persisted floor check-in and station reservations must survive reload");
            repo2.close();
        } finally {
            try (var walk = Files.walk(tempDir)) {
                walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                    try { Files.deleteIfExists(p); } catch (IOException ignored) {}
                });
            }
        }
    }

    private static void testStorageFailureAndIsolation() throws Exception {
        Path dir = Files.createTempDirectory("gymsync-store");
        Path file = dir.resolve("test.dat");
        String path = file.toString();
        try {
            try (var repo = new DataRepository(path, "")) {
                repo.initializeDatabase(() -> "NewOperator123!");
                assertTrue(repo.getMembers().isEmpty(), "Persistent setup excludes demo members");
                assertTrue(repo.authenticate("admin", "NewOperator123!") != null, "Initial admin sign-in");
                assertTrue(repo.authenticate("admin", "admin123") == null, "Demo login disabled");
                try (var other = new DataRepository(path, "")) {
                    other.initializeDatabase();
                    throw new AssertionError("Second writer was allowed");
                } catch (IllegalStateException expected) {
                    assertTrue(expected.getCause() instanceof IOException, "Expected local lock conflict");
                }
            }
            byte[] original = Files.readAllBytes(file);
            try (var repo = new DataRepository(path, "") {
                @Override void writeSnapshot(Path target) throws IOException {
                    throw new IOException("Simulated disk failure");
                }
            }) {
                repo.initializeDatabase();
                var originalUser = repo.getAllUsers().get(0);
                var userDraft = originalUser.draft();
                userDraft.firstName = "Unsaved";
                try {
                    repo.saveUser(userDraft, null);
                    throw new AssertionError("Unsaved profile accepted");
                } catch (UncheckedIOException expected) {
                    assertEquals(originalUser.firstName, repo.getAllUsers().get(0).firstName, "Profile restored");
                }
                var originalExercise = repo.getAllExercises().get(0);
                var edit = originalExercise.draft();
                edit.name = "Uncommitted";
                try {
                    repo.saveExercise(edit);
                    throw new AssertionError("Unsaved exercise accepted");
                } catch (UncheckedIOException expected) {
                    assertEquals(originalExercise.name, repo.getExerciseById(edit.exerciseId).name, "Exercise restored");
                }
                try {
                    repo.addWalkIn("Unsaved Guest", "", "Regular", "", 100, "");
                    throw new AssertionError("Failed write reported success");
                } catch (UncheckedIOException expected) {
                    assertTrue(repo.getWalkIns().isEmpty(), "Failed write must be rolled back");
                }
            }
            assertTrue(java.util.Arrays.equals(original, Files.readAllBytes(file)), "Original snapshot preserved");
            Files.writeString(file, "corrupt");
            try (var broken = new DataRepository(path, "")) {
                broken.initializeDatabase();
                throw new AssertionError("Corrupt snapshot accepted");
            } catch (IllegalStateException expected) {
                assertEquals("corrupt", Files.readString(file), "Corrupt snapshot preserved");
            }
            try (var unavailable = new DataRepository(path, "jdbc:unavailable:demo")) {
                unavailable.initializeDatabase();
                throw new AssertionError("Unavailable JDBC connection silently fell back");
            } catch (IllegalStateException expected) {
                assertTrue(expected.getCause() instanceof java.sql.SQLException, "Expected a JDBC failure");
            }
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(dir.resolve("test.dat.lock"));
            Files.deleteIfExists(dir);
        }
    }

    private static void testFirstLaunch() throws Exception {
        Path dir = Files.createTempDirectory("desk-setup");
        Path store = dir.resolve("first.dat");
        HttpClient browser = newCookieClient();
        String password = "NewOperator123!";
        String login = "{\"username\":\"admin\",\"password\":\"" + password + "\"}";
        try {
            try (GymsyncServer.RunningServer server = GymsyncServer.startServer(0, false,
                    () -> new GymsyncServer(new DataRepository(store.toString(), ""), true))) {
                String url = server.baseUrl();
                String token = server.launchUrl().split("#setup=")[1];
                String setup = "{\"token\":\"" + token + "\",\"password\":\"" + password + "\"}";
                String health = req(browser, url, "GET", "/api/health", null).body();
                assertTrue(health.contains("\"setupRequired\":true") && !health.contains(token), "Setup flag only");
                assertEquals(403, req(browser, url, "POST", "/api/login", login).statusCode(), "Login waits for setup");
                assertEquals(403, req(browser, url, "POST", "/api/setup", login).statusCode(), "Require launch token");
                assertEquals(400, req(browser, url, "POST", "/api/setup", setup.replace(password, "short")).statusCode(), "Validate before writing");
                assertTrue(Files.notExists(store), "No partial roster");
                assertEquals(200, req(browser, url, "POST", "/api/setup", setup).statusCode(), "First launch");
                assertEquals(200, req(browser, url, "GET", "/api/me", null).statusCode(), "Signed in");
                assertEquals(409, req(browser, url, "POST", "/api/setup", setup).statusCode(), "No replay");
            }
            try (GymsyncServer.RunningServer server = GymsyncServer.startServer(0, false,
                    () -> new GymsyncServer(new DataRepository(store.toString(), ""), true))) {
                assertEquals(server.baseUrl(), server.launchUrl(), "Normal launch");
                assertEquals(200, req(browser, server.baseUrl(), "POST", "/api/login", login).statusCode(), "Saved password");
            }
        } finally {
            Files.deleteIfExists(store);
            Files.deleteIfExists(dir.resolve("first.dat.lock"));
            Files.deleteIfExists(dir);
        }
    }

    private static void runHttpSuite() throws Exception {
        try (GymsyncServer.RunningServer server = GymsyncServer.startServer(0, false)) {
            String baseUrl = server.baseUrl();
            int port = server.port();

            runTest("testPublicHealthAndUnauthenticatedGuard", () -> {
                HttpClient anon = HttpClient.newHttpClient();
                HttpResponse<String> health = req(anon, baseUrl, "GET", "/api/health", null);
                assertEquals(200, health.statusCode(), "Health check should be 200");

                HttpResponse<String> unauth = req(anon, baseUrl, "GET", "/api/members", null);
                assertEquals(401, unauth.statusCode(), "Unauthenticated /api/members must return 401");
            });

            runTest("testStaffVsAdminRbac", () -> {
                HttpClient staff = newCookieClient();
                HttpResponse<String> login = req(staff, baseUrl, "POST", "/api/login",
                        "{\"username\":\"staff\",\"password\":\"staff123\"}");
                assertEquals(200, login.statusCode(), "Staff login succeeds");
                String setCookie = login.headers().firstValue("Set-Cookie").orElse("");
                assertTrue(setCookie.contains("HttpOnly"), "Session cookie must be HttpOnly");

                assertEquals(200, req(staff, baseUrl, "GET", "/api/me", null).statusCode(), "Staff /api/me 200");
                assertEquals(200, req(staff, baseUrl, "GET", "/api/members", null).statusCode(), "Staff /api/members 200");
                assertEquals(403, req(staff, baseUrl, "GET", "/api/staff", null).statusCode(), "Staff /api/staff 403");
                assertEquals(403, req(staff, baseUrl, "DELETE", "/api/members/3", null).statusCode(), "Staff DELETE member 403");
                assertEquals(403, req(staff, baseUrl, "POST", "/api/exercises", "{\"name\":\"X\"}").statusCode(), "Staff POST exercise 403");
                assertEquals(403, req(staff, baseUrl, "GET", "/api/reports/csv", null).statusCode(), "Staff CSV 403");

                HttpClient admin = newCookieClient();
                assertEquals(200, req(admin, baseUrl, "POST", "/api/login",
                        "{\"username\":\"admin\",\"password\":\"admin123\"}").statusCode(), "Admin login succeeds");
                assertEquals(200, req(admin, baseUrl, "GET", "/api/staff", null).statusCode(), "Admin /api/staff 200");
                var missingRole = req(admin, baseUrl, "PUT", "/api/staff/1", """
                        {"username":"admin","firstName":"Test","lastName":"Admin","contactNo":"09175550101"}
                        """);
                assertEquals(400, missingRole.statusCode(), "An omitted role cannot demote the only admin");
                assertTrue(missingRole.body().contains("last Admin"), "Expected last admin protection");
                assertEquals(200, req(admin, baseUrl, "GET", "/api/reports/csv", null).statusCode(), "Admin CSV 200");
                assertEquals(404, req(admin, baseUrl, "DELETE", "/api/exercises/99999", null).statusCode(), "Missing exercise 404");
                assertEquals(404, req(admin, baseUrl, "DELETE", "/api/workout-plans/99999", null).statusCode(), "Missing plan 404");
            });

            runTest("testDeskConsistency", () -> {
                var client = newCookieClient();
                assertEquals(200, req(client, baseUrl, "POST", "/api/login",
                        "{\"username\":\"staff\",\"password\":\"staff123\"}").statusCode(), "Staff login");
                var rates = req(client, baseUrl, "GET", "/api/rates", null);
                assertEquals(200, rates.statusCode(), "Catalog available");
                var catalog = (List<?>) GymsyncCodec.parseJsonObject("{\"tiers\":" + rates.body() + "}").get("tiers");
                for (var tier : RateTier.values()) {
                    var row = (java.util.Map<?, ?>) catalog.get(tier.ordinal());
                    assertEquals(tier.id, row.get("id"), "Catalog tier");
                    assertEquals(tier.needsId(), row.get("needsId"), "Proof requirement");
                    assertNear(tier.monthly, Double.parseDouble(row.get("monthly").toString()), "Monthly amount");
                    assertNear(tier.walkIn, Double.parseDouble(row.get("fee").toString()), "Visit amount");
                    var payload = GymsyncCodec.obj("fullName", "Test Guest", "discountType", tier.id);
                    if (tier.needsId()) {
                        assertEquals(400, req(client, baseUrl, "POST", "/api/walkins", payload.json).statusCode(),
                                "Missing discount ID rejected");
                    }
                    var paid = req(client, baseUrl, "POST", "/api/walkins",
                            GymsyncCodec.obj("fullName", "Test Guest", "discountType", tier.id, "discountIdNo", "ID-1").json);
                    assertEquals(201, paid.statusCode(), "Walk-in accepted");
                    assertTrue(paid.body().contains("\"feePaid\":" + tier.walkIn), "Catalog fee applied");
                }
                var member = GymsyncCodec.parseJsonObject(req(client, baseUrl, "GET", "/api/members/6", null).body());
                var preview = (java.util.Map<?, ?>) member.get("member");
                var body = GymsyncCodec.obj("revision", preview.get("renewalRevision")).json;
                var saved = req(client, baseUrl, "POST", "/api/members/6/renew", body);
                assertEquals(200, saved.statusCode(), "Confirmed renewal");
                var pass = GymsyncCodec.parseJsonObject(saved.body());
                assertEquals(preview.get("nextRenewalEnd"), pass.get("endDate"), "Preview equals saved date");
                assertEquals(pass.get("endDate"), ((java.util.Map<?, ?>) pass.get("member")).get("endDate"), "Fresh drawer");
                assertEquals(409, req(client, baseUrl, "POST", "/api/members/6/renew", body).statusCode(), "Reject stale preview");
                var visit = GymsyncCodec.obj("userId", "4").json;
                var first = req(client, baseUrl, "POST", "/api/checkins", visit);
                var again = req(client, baseUrl, "POST", "/api/checkins", visit);
                assertEquals(201, first.statusCode(), "Created visit");
                assertEquals(200, again.statusCode(), "Reused visit");
                assertEquals(GymsyncCodec.parseJsonObject(first.body()).get("checkIn"),
                        GymsyncCodec.parseJsonObject(again.body()).get("checkIn"), "Same visit and slots");
            });

            runTest("testJsonEscapingAndCsvFormulaSafety", () -> {
                HttpClient admin = newCookieClient();
                assertEquals(200, req(admin, baseUrl, "POST", "/api/login",
                        "{\"username\":\"admin\",\"password\":\"admin123\"}").statusCode(), "Admin login");

                HttpResponse<String> created = req(admin, baseUrl, "POST", "/api/walkins",
                        "{\"fullName\":\"=2+2\",\"notes\":\"[VIP]\\t{Room 1}\",\"discountType\":\"Regular\",\"feePaid\":\"100\"}");
                assertEquals(201, created.statusCode(), "Walk-in creation succeeds");

                String walkInsBody = req(admin, baseUrl, "GET", "/api/walkins", null).body();
                assertTrue(walkInsBody.contains("\"fullName\":\"=2+2\""), "fullName preserved in JSON");
                assertTrue(walkInsBody.contains("\"notes\":\"[VIP]\\t{Room 1}\""), "Control char and brackets properly escaped as JSON string");

                String csv = req(admin, baseUrl, "GET", "/api/reports/csv", null).body();
                assertTrue(csv.contains("\"'=2+2\""), "CSV must neutralize leading '=' formula with apostrophe");
            });

            runTest("testSecurityHeadersAndGeneric500", () -> {
                HttpClient anon = HttpClient.newHttpClient();
                HttpResponse<String> health = req(anon, baseUrl, "GET", "/api/health", null);
                assertEquals(200, health.statusCode(), "Health 200");
                assertEquals("nosniff", health.headers().firstValue("X-Content-Type-Options").orElse(""),
                        "API must set X-Content-Type-Options: nosniff");
                assertEquals("DENY", health.headers().firstValue("X-Frame-Options").orElse(""),
                        "API must set X-Frame-Options: DENY");
                assertEquals("no-referrer", health.headers().firstValue("Referrer-Policy").orElse(""),
                        "API must set Referrer-Policy: no-referrer");
                assertEquals("no-store", health.headers().firstValue("Cache-Control").orElse(""),
                        "API must set Cache-Control: no-store");

                HttpResponse<String> rootResp = req(anon, baseUrl, "GET", "/", null);
                assertEquals("nosniff", rootResp.headers().firstValue("X-Content-Type-Options").orElse(""),
                        "Static handler must set X-Content-Type-Options: nosniff");
                assertEquals("DENY", rootResp.headers().firstValue("X-Frame-Options").orElse(""),
                        "Static handler must set X-Frame-Options: DENY");
            });

            runTest("testCrossOriginCsrfBlockedOnMutatingEndpoints", () -> {
                HttpClient admin = newCookieClient();
                HttpResponse<String> loginResp = req(admin, baseUrl, "POST", "/api/login",
                        "{\"username\":\"admin\",\"password\":\"admin123\"}");
                assertEquals(200, loginResp.statusCode(), "Admin login");
                String cookie = extractSessionCookieValue(loginResp);

                String badOriginHeaders = "Cookie: " + cookie + "\r\nOrigin: http://127.0.0.1:9999\r\nContent-Type: application/json\r\n";
                assertEquals(403, rawHttpStatus(port, "POST", "/api/walkins", badOriginHeaders,
                        "{\"fullName\":\"Evil\",\"discountType\":\"Regular\",\"feePaid\":\"100\"}"),
                        "Different localhost port Origin must be blocked (403)");

                String nullOriginHeaders = "Cookie: " + cookie + "\r\nOrigin: null\r\nContent-Type: application/json\r\n";
                assertEquals(403, rawHttpStatus(port, "POST", "/api/walkins", nullOriginHeaders,
                        "{\"fullName\":\"Evil\",\"discountType\":\"Regular\",\"feePaid\":\"100\"}"),
                        "Null Origin must be blocked (403)");

                String crossSiteHeaders = "Cookie: " + cookie + "\r\nSec-Fetch-Site: cross-site\r\nContent-Type: application/json\r\n";
                assertEquals(403, rawHttpStatus(port, "POST", "/api/walkins", crossSiteHeaders,
                        "{\"fullName\":\"Evil\",\"discountType\":\"Regular\",\"feePaid\":\"100\"}"),
                        "Sec-Fetch-Site: cross-site must be blocked (403)");

                String sameOriginHeaders = "Cookie: " + cookie + "\r\nOrigin: " + baseUrl + "\r\nSec-Fetch-Site: same-origin\r\n";
                assertEquals(200, rawHttpStatus(port, "DELETE", "/api/walkins/1", sameOriginHeaders, null),
                        "Same-origin DELETE without Content-Type must succeed (200)");
            });

            runTest("testLoginRateLimitingLockout", () -> {
                HttpClient client = HttpClient.newHttpClient();
                for (int i = 0; i < 5; i++) {
                    HttpResponse<String> bad = req(client, baseUrl, "POST", "/api/login",
                            "{\"username\":\"ratelimit_target\",\"password\":\"wrong" + i + "\"}");
                    assertEquals(401, bad.statusCode(), "Failed attempt #" + (i + 1) + " returns 401");
                }
                HttpResponse<String> locked = req(client, baseUrl, "POST", "/api/login",
                        "{\"username\":\"ratelimit_target\",\"password\":\"wrong5\"}");
                assertEquals(429, locked.statusCode(), "6th failed login attempt must return 429 Too Many Requests");
                assertTrue(locked.headers().firstValue("Retry-After").isPresent(),
                        "429 lockout response must include Retry-After header");

                HttpResponse<String> otherUser = req(client, baseUrl, "POST", "/api/login",
                        "{\"username\":\"admin\",\"password\":\"admin123\"}");
                assertEquals(200, otherUser.statusCode(), "Lockout for one username must not block valid admin login");
            });

            runTest("testPasswordRotationRevokesOperatorSessions", () -> {
                HttpClient staff = newCookieClient();
                assertEquals(200, req(staff, baseUrl, "POST", "/api/login",
                        "{\"username\":\"staff\",\"password\":\"staff123\"}").statusCode(), "Staff login succeeds");
                assertEquals(200, req(staff, baseUrl, "GET", "/api/me", null).statusCode(), "Staff session active before rotation");

                HttpClient admin = newCookieClient();
                assertEquals(200, req(admin, baseUrl, "POST", "/api/login",
                        "{\"username\":\"admin\",\"password\":\"admin123\"}").statusCode(), "Admin login succeeds");

                HttpResponse<String> rotate = req(admin, baseUrl, "PUT", "/api/staff/2",
                        "{\"username\":\"staff\",\"role\":\"Staff\",\"firstName\":\"Christian\",\"lastName\":\"Teston\",\"contactNo\":\"0918-555-0102\",\"password\":\"staffNew456!\"}");
                assertEquals(200, rotate.statusCode(), "Admin password update succeeds");

                HttpResponse<String> staleCheck = req(staff, baseUrl, "GET", "/api/me", null);
                assertEquals(401, staleCheck.statusCode(),
                        "Old operator session cookie must be revoked (401) immediately after password change");

                HttpClient staffNew = newCookieClient();
                assertEquals(200, req(staffNew, baseUrl, "POST", "/api/login",
                        "{\"username\":\"staff\",\"password\":\"staffNew456!\"}").statusCode(), "New password login succeeds");
            });
        }
    }

    private static void testSwingTabs() throws Exception {
        try (var repo = new DataRepository("memory", "")) {
            repo.initializeDatabase();
            javax.swing.SwingUtilities.invokeAndWait(() -> {
                var desk = new FrontDeskTabs(null, repo);
                var admin = new AdminTabs(null, repo);
                var workouts = new WorkoutTabs(null, repo);
                for (boolean dark : new boolean[]{true, false}) {
                    swing.SwingUi.installLookAndFeel(dark);
                    var tabs = List.of(desk.buildFrontDeskMemberTab(true), desk.buildFrontDeskMemberTab(false),
                            desk.buildWalkInTab(true), desk.buildWalkInTab(false), desk.buildAlertListTab(),
                            admin.buildReportsTab(), admin.buildAdminUserManagementTab(repo.getAllUsers().get(0)),
                            workouts.buildExerciseLibraryTab(), workouts.buildStaffWorkoutHelperTab());
                    for (var tab : tabs) {
                        assertTrue(tab.getComponentCount() > 0, "Swing tab must contain controls");
                        if (tab.getClientProperty("onTabSelected") instanceof Runnable refresh) refresh.run();
                    }
                }
            });
        }
    }

    public static void main(String[] args) throws Exception {
        System.setProperty("gymsync.store.file", "memory");
        runTest("testSwingTabs", GymsyncTest::testSwingTabs);
        runTest("testCheckInDraft", GymsyncTest::testCheckInDraft);
        runTest("testRateNormalizationAndFees", GymsyncTest::testRateNormalizationAndFees);
        runTest("testMembershipReport", GymsyncTest::testMembershipReport);
        runTest("testRenewalDateCalculation", GymsyncTest::testRenewalDateCalculation);
        runTest("testRuleBasedWorkoutGeneration", GymsyncTest::testRuleBasedWorkoutGeneration);
        runTest("testAtomicRegistrationAndWalkInUpgrade", GymsyncTest::testAtomicRegistrationAndWalkInUpgrade);
        runTest("testNewestFirstSorting", GymsyncTest::testNewestFirstSorting);
        runTest("testStationOccupancy", GymsyncTest::testStationOccupancy);
        runTest("testConflictFreeStationReservation", GymsyncTest::testConflictFreeStationReservation);
        runTest("testPasswordsUseUniqueSaltedPbkdf2AndUpgradeLegacySha256", GymsyncTest::testPasswordsUseUniqueSaltedPbkdf2AndUpgradeLegacySha256);
        runTest("testLocalDiskPersistenceAcrossRestarts", GymsyncTest::testLocalDiskPersistenceAcrossRestarts);

        runTest("testStorageFailureAndIsolation", GymsyncTest::testStorageFailureAndIsolation);
        runTest("testFirstLaunch", GymsyncTest::testFirstLaunch);
        runHttpSuite();

        runTest("testSessionIdleExpiration", () -> {
            String prevIdle = System.getProperty("gymsync.session.idle.ms");
            System.setProperty("gymsync.session.idle.ms", "80");
            try (GymsyncServer.RunningServer shortServer = GymsyncServer.startServer(0, false)) {
                HttpClient staff = newCookieClient();
                assertEquals(200, req(staff, shortServer.baseUrl(), "POST", "/api/login",
                        "{\"username\":\"staff\",\"password\":\"staff123\"}").statusCode(), "Staff login");
                assertEquals(200, req(staff, shortServer.baseUrl(), "GET", "/api/me", null).statusCode(), "Session active immediately");
                Thread.sleep(140);
                assertEquals(401, req(staff, shortServer.baseUrl(), "GET", "/api/me", null).statusCode(),
                        "Session must expire (401) after idle timeout");
            } finally {
                if (prevIdle == null) System.clearProperty("gymsync.session.idle.ms");
                else System.setProperty("gymsync.session.idle.ms", prevIdle);
            }
        });

        System.out.println("----------------------------------------------------");
        System.out.println("GymsyncTest summary: " + passed + " passed, " + failed + " failed");
        if (failed > 0) {
            System.exit(1);
        }
    }
}
