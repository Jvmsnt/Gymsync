import java.io.IOException;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.ArrayList;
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
        assertEquals("Regular", gymsyncapp.BusinessRules.normalizeRateType("regular"), "Regular normalization");
        assertEquals("Regular", gymsyncapp.BusinessRules.normalizeRateType(""), "Blank defaults to Regular");
        assertEquals("Student", gymsyncapp.BusinessRules.normalizeRateType("Student"), "Student normalization");
        assertEquals("Senior", gymsyncapp.BusinessRules.normalizeRateType("Senior Citizen"), "Senior alias normalization");
        assertEquals("PWD", gymsyncapp.BusinessRules.normalizeRateType("pwd"), "PWD normalization");
        assertEquals(null, gymsyncapp.BusinessRules.normalizeRateType("VIP"), "Invalid rate returns null");

        assertTrue(!gymsyncapp.BusinessRules.requiresDiscountId("Regular"), "Regular should not require discount ID");
        assertTrue(gymsyncapp.BusinessRules.requiresDiscountId("Student"), "Student requires discount ID");
        assertTrue(gymsyncapp.BusinessRules.requiresDiscountId("Senior"), "Senior requires discount ID");
        assertTrue(gymsyncapp.BusinessRules.requiresDiscountId("PWD"), "PWD requires discount ID");

        assertNear(100.0, gymsyncapp.BusinessRules.walkInFeeForRate("Regular"), "Regular walk-in fee");
        assertNear(85.0, gymsyncapp.BusinessRules.walkInFeeForRate("Student"), "Student walk-in fee");
        assertNear(80.0, gymsyncapp.BusinessRules.walkInFeeForRate("Senior"), "Senior walk-in fee");
        assertNear(80.0, gymsyncapp.BusinessRules.walkInFeeForRate("PWD"), "PWD walk-in fee");

        assertNear(1000.0, gymsyncapp.BusinessRules.monthlyFeeForRate("Regular"), "Regular monthly fee");
        assertNear(850.0, gymsyncapp.BusinessRules.monthlyFeeForRate("Student"), "Student monthly fee");
        assertNear(800.0, gymsyncapp.BusinessRules.monthlyFeeForRate("Senior"), "Senior monthly fee");
        assertNear(800.0, gymsyncapp.BusinessRules.monthlyFeeForRate("PWD"), "PWD monthly fee");
    }

    private static void testRenewalDateCalculation() {
        LocalDate today = LocalDate.of(2026, 12, 7);
        LocalDate activeEnd = LocalDate.of(2026, 12, 20);
        LocalDate[] activeRenew = gymsyncapp.BusinessRules.calculateRenewalDates(activeEnd, today);
        assertEquals(activeEnd, activeRenew[0], "Active renewal starts on current end date");
        assertEquals(activeEnd.plusMonths(1), activeRenew[1], "Active renewal ends 1 month later");

        LocalDate expiredEnd = LocalDate.of(2026, 11, 15);
        LocalDate[] expiredRenew = gymsyncapp.BusinessRules.calculateRenewalDates(expiredEnd, today);
        assertEquals(today, expiredRenew[0], "Expired renewal starts today");
        assertEquals(today.plusMonths(1), expiredRenew[1], "Expired renewal ends 1 month from today");

        LocalDate[] firstPass = gymsyncapp.BusinessRules.calculateRenewalDates(null, today);
        assertEquals(today, firstPass[0], "Null previous pass starts today");
        assertEquals(today.plusMonths(1), firstPass[1], "Null previous pass ends 1 month from today");
    }

    private static void testRuleBasedWorkoutGeneration() {
        gymsyncapp.DataRepository repo = new gymsyncapp.DataRepository();
        repo.initializeDatabase();
        List<gymsyncapp.Exercise> all = repo.getAllExercises();

        gymsyncapp.WorkoutPlan bulk = gymsyncapp.BusinessRules.generateRuleBasedPlan(
                10, "Bulk", "Beginner", 3, "Full Gym", true, all);
        assertTrue(!bulk.exercises.isEmpty(), "Bulk plan should contain exercises");
        assertEquals(4, bulk.exercises.get(0).sets, "Bulk plan strength sets should be 4");

        gymsyncapp.WorkoutPlan cutting = gymsyncapp.BusinessRules.generateRuleBasedPlan(
                11, "Cutting", "Beginner", 3, "Full Gym", true, all);
        assertTrue(cutting.exercises.stream().anyMatch(e -> e.sets == 3), "Cutting plan uses 3 sets for strength");
        assertTrue(cutting.exercises.stream().anyMatch(e ->
                "Full Body".equalsIgnoreCase(e.muscleGroup)
                        || e.exerciseName.toLowerCase(Locale.ROOT).contains("lunge")
                        || e.exerciseName.toLowerCase(Locale.ROOT).contains("plank")),
                "Cutting plan includes cardio/conditioning finisher");

        gymsyncapp.WorkoutPlan noMachines = gymsyncapp.BusinessRules.generateRuleBasedPlan(
                12, "General Fitness", "Intermediate", 3, "Full Gym", false, all);
        assertTrue(!noMachines.exercises.isEmpty(), "No-machines plan should not be empty");
        assertTrue(noMachines.exercises.stream().noneMatch(e -> gymsyncapp.Exercise.isMachineEquipment(e.equipment)),
                "includeMachines=false must exclude all machine equipment");
    }

    // -------------------------------------------------------------------------
    // Journey 2: Repository & Floor Scheduling (Integration)
    // -------------------------------------------------------------------------

    private static void testAtomicRegistrationAndWalkInUpgrade() {
        gymsyncapp.DataRepository repo = new gymsyncapp.DataRepository();
        repo.initializeDatabase();

        gymsyncapp.WalkInVisit walkIn = repo.addWalkIn("Test Guest", "0917-555-0900", "Student", "STU-99", 85.0, "Trial");
        assertTrue(walkIn.walkinId > 0, "Walk-in ID assigned");
        assertTrue(!walkIn.isUpgraded(), "New walk-in is not upgraded yet");

        gymsyncapp.User member = new gymsyncapp.User();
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
        gymsyncapp.Membership pass = repo.registerMemberWithPass(member, "pass1234", today, today.plusMonths(1), walkIn.walkinId);
        assertTrue(member.userId > 0, "Member ID assigned");
        assertEquals("Active", pass.getComputedStatus(today), "Issued pass is active");
        assertNear(850.0, pass.feePaid, "Student discounted fee recorded");
        assertEquals(Integer.valueOf(member.userId), repo.getWalkInById(walkIn.walkinId).upgradedUserId,
                "Walk-in linked to upgraded user");

        boolean duplicateThrew = false;
        try {
            gymsyncapp.User second = new gymsyncapp.User();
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
        gymsyncapp.DataRepository repo = new gymsyncapp.DataRepository();
        repo.initializeDatabase();
        repo.addWalkIn("Newest WalkIn", "", "Regular", "", 100.0, "");

        List<gymsyncapp.WalkInVisit> walkIns = repo.getWalkIns();
        for (int i = 1; i < walkIns.size(); i++) {
            gymsyncapp.WalkInVisit prev = walkIns.get(i - 1);
            gymsyncapp.WalkInVisit curr = walkIns.get(i);
            int cmp = prev.visitDate.compareTo(curr.visitDate);
            assertTrue(cmp >= 0, "Walk-ins must be descending by visitDate");
            if (cmp == 0) {
                assertTrue(prev.walkinId > curr.walkinId, "Same-day walk-ins must be descending by ID");
            }
        }

        List<gymsyncapp.MemberCheckIn> checkIns = repo.getMemberCheckIns();
        for (int i = 1; i < checkIns.size(); i++) {
            gymsyncapp.MemberCheckIn prev = checkIns.get(i - 1);
            gymsyncapp.MemberCheckIn curr = checkIns.get(i);
            int cmp = prev.visitDate.compareTo(curr.visitDate);
            assertTrue(cmp >= 0, "Check-ins must be descending by visitDate");
            if (cmp == 0) {
                assertTrue(prev.checkinId > curr.checkinId, "Same-day check-ins must be descending by ID");
            }
        }
    }

    private static void testConflictFreeStationReservation() {
        gymsyncapp.DataRepository repo = new gymsyncapp.DataRepository();
        repo.initializeDatabase();

        LocalDate today = LocalDate.now();
        String todayDay = today.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.US);

        gymsyncapp.User m1 = makeMember("sched_one", "Alice", "One");
        gymsyncapp.User m2 = makeMember("sched_two", "Bob", "Two");
        repo.registerMemberWithPass(m1, "pass1234", today, today.plusMonths(1), null);
        repo.registerMemberWithPass(m2, "pass1234", today, today.plusMonths(1), null);

        gymsyncapp.Exercise mach1 = repo.getExerciseById(3); // Assisted Pull-Up Machine (not in seed plans)
        gymsyncapp.Exercise mach2 = repo.getExerciseById(5); // Pec Deck Butterfly Machine (not in seed plans)

        gymsyncapp.WorkoutPlan p1 = new gymsyncapp.WorkoutPlan();
        p1.userId = m1.userId;
        p1.planType = "custom";
        p1.goal = "Test Split 1";
        p1.dateCreated = today;
        p1.exercises.add(makePlanEx(mach1, todayDay, 3, "10-12"));
        p1.exercises.add(makePlanEx(mach2, todayDay, 3, "10-12"));
        repo.saveWorkoutPlan(p1);

        gymsyncapp.WorkoutPlan p2 = new gymsyncapp.WorkoutPlan();
        p2.userId = m2.userId;
        p2.planType = "custom";
        p2.goal = "Test Split 2";
        p2.dateCreated = today;
        p2.exercises.add(makePlanEx(mach1, todayDay, 3, "10-12"));
        p2.exercises.add(makePlanEx(mach2, todayDay, 3, "10-12"));
        repo.saveWorkoutPlan(p2);

        gymsyncapp.MemberCheckIn ci1 = repo.checkInMemberAndReserveStations(m1.userId);
        gymsyncapp.MemberCheckIn ci2 = repo.checkInMemberAndReserveStations(m2.userId);

        assertTrue(ci1.reservations.size() == 2 && ci2.reservations.size() == 2,
                "Both members should receive 2 station slots");

        boolean anyRotated = ci2.reservations.stream().anyMatch(sr -> sr.rotated);
        assertTrue(anyRotated, "Second member should auto-rotate away from occupied machine");

        for (gymsyncapp.StationReservation s1 : ci1.reservations) {
            for (gymsyncapp.StationReservation s2 : ci2.reservations) {
                if (s1.stationName.equalsIgnoreCase(s2.stationName)) {
                    boolean overlaps = s1.startMinute < s2.endMinute && s1.endMinute > s2.startMinute;
                    assertTrue(!overlaps, "Single-user machine " + s1.stationName + " must not overlap");
                }
            }
        }

        gymsyncapp.MemberCheckIn afterOut = repo.checkOutMember(ci1.checkinId);
        assertTrue(!afterOut.isCheckedIn(), "Check-out marks member no longer checked in");
    }

    private static gymsyncapp.User makeMember(String username, String first, String last) {
        gymsyncapp.User u = new gymsyncapp.User();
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

    private static gymsyncapp.WorkoutPlanExercise makePlanEx(gymsyncapp.Exercise ex, String day, int sets, String reps) {
        gymsyncapp.WorkoutPlanExercise wpe = new gymsyncapp.WorkoutPlanExercise();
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
        gymsyncapp.DataRepository repo = new gymsyncapp.DataRepository();
        repo.initializeDatabase();

        gymsyncapp.User u1 = makeMember("pbkdf2_u1", "Salt", "One");
        gymsyncapp.User u2 = makeMember("pbkdf2_u2", "Salt", "Two");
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

        u1.passwordHash = gymsyncapp.SecurityUtil.sha256("Legacy123!");
        gymsyncapp.User upgraded = repo.authenticate("pbkdf2_u1", "Legacy123!");
        assertTrue(upgraded != null, "Legacy SHA-256 user must still authenticate");
        assertTrue(upgraded.passwordHash.startsWith("pbkdf2$"),
                "Successful legacy login must transparently upgrade hash to pbkdf2$");
    }

    // -------------------------------------------------------------------------
    // Journey 3 & 4 (HTTP API Integration)
    // -------------------------------------------------------------------------

    private static int findFreePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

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
        } else if ("POST".equals(method) || "PUT".equals(method)) {
            b.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            b.method(method, HttpRequest.BodyPublishers.noBody());
        }
        return client.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static void runHttpSuite() throws Exception {
        int port = findFreePort();
        System.setProperty("gymsync.port", String.valueOf(port));
        GymsyncServer.main(new String[]{"--headless"});
        String baseUrl = "http://127.0.0.1:" + port;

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
            assertEquals(200, req(admin, baseUrl, "GET", "/api/reports/csv", null).statusCode(), "Admin CSV 200");
            assertEquals(404, req(admin, baseUrl, "DELETE", "/api/exercises/99999", null).statusCode(), "Missing exercise 404");
            assertEquals(404, req(admin, baseUrl, "DELETE", "/api/workout-plans/99999", null).statusCode(), "Missing plan 404");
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

        runTest("testPasswordRotationRevokesOperatorSessions", () -> {
            HttpClient staff = newCookieClient();
            assertEquals(200, req(staff, baseUrl, "POST", "/api/login",
                    "{\"username\":\"staff\",\"password\":\"staff123\"}").statusCode(), "Staff login succeeds");
            assertEquals(200, req(staff, baseUrl, "GET", "/api/me", null).statusCode(), "Staff session active before rotation");

            HttpClient admin = newCookieClient();
            assertEquals(200, req(admin, baseUrl, "POST", "/api/login",
                    "{\"username\":\"admin\",\"password\":\"admin123\"}").statusCode(), "Admin login succeeds");

            HttpResponse<String> rotate = req(admin, baseUrl, "PUT", "/api/staff/2",
                    "{\"username\":\"staff\",\"role\":\"Staff\",\"firstName\":\"Christian\",\"lastName\":\"Teston\",\"contactNo\":\"0918-555-0102\",\"password\":\"staffNew456\"}");
            assertEquals(200, rotate.statusCode(), "Admin password update succeeds");

            HttpResponse<String> staleCheck = req(staff, baseUrl, "GET", "/api/me", null);
            assertEquals(401, staleCheck.statusCode(),
                    "Old operator session cookie must be revoked (401) immediately after password change");

            HttpClient staffNew = newCookieClient();
            assertEquals(200, req(staffNew, baseUrl, "POST", "/api/login",
                    "{\"username\":\"staff\",\"password\":\"staffNew456\"}").statusCode(), "New password login succeeds");
        });
    }

    public static void main(String[] args) throws Exception {
        runTest("testRateNormalizationAndFees", GymsyncTest::testRateNormalizationAndFees);
        runTest("testRenewalDateCalculation", GymsyncTest::testRenewalDateCalculation);
        runTest("testRuleBasedWorkoutGeneration", GymsyncTest::testRuleBasedWorkoutGeneration);
        runTest("testAtomicRegistrationAndWalkInUpgrade", GymsyncTest::testAtomicRegistrationAndWalkInUpgrade);
        runTest("testNewestFirstSorting", GymsyncTest::testNewestFirstSorting);
        runTest("testConflictFreeStationReservation", GymsyncTest::testConflictFreeStationReservation);
        runTest("testPasswordsUseUniqueSaltedPbkdf2AndUpgradeLegacySha256", GymsyncTest::testPasswordsUseUniqueSaltedPbkdf2AndUpgradeLegacySha256);

        runHttpSuite();

        System.out.println("----------------------------------------------------");
        System.out.println("GymsyncTest summary: " + passed + " passed, " + failed + " failed");
        System.exit(failed == 0 ? 0 : 1);
    }
}
