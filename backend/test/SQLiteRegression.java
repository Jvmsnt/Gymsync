import java.nio.file.Files;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;

public final class SQLiteRegression {
    private static void expectRollback(Runnable operation) {
        try {
            operation.run();
            throw new AssertionError("Expected a rejected write");
        } catch (IllegalStateException error) {
            if (!(error.getCause() instanceof SQLException) || !error.getMessage().contains("fixture rejection")) {
                throw error;
            }
        }
    }

    public static void main(String[] args) throws Exception {
        var file = Files.createTempFile("gymsync-regression", ".db");
        String url = "jdbc:sqlite:" + file;
        try {
            try (var repo = new DataRepository("", url);
                 var conn = DriverManager.getConnection(url);
                 var sql = conn.createStatement()) {
                repo.openForSetup();
                sql.execute("CREATE TRIGGER reject_seed BEFORE INSERT ON Exercise BEGIN SELECT RAISE(ABORT, 'fixture rejection'); END");
                expectRollback(() -> repo.completeSetup("FixtureOnly123!"));
                assert repo.needsSetup() && repo.users.isEmpty() && repo.exercises.isEmpty();
                sql.execute("DROP TRIGGER reject_seed");
                repo.completeSetup("FixtureOnly123!");
                var member = new User();
                member.username = "fixture";
                member.role = "Member";
                member.firstName = "Original";
                member.lastName = "Member";
                member.contactNo = "09175550001";
                member.emergencyContactName = "Contact";
                member.emergencyContactNo = "09175550002";
                member.fitnessLevel = "Beginner";
                var today = LocalDate.now();
                repo.registerMemberWithPass(member, "FixtureOnly456!", today, today.plusMonths(1), null);
                var exercise = repo.getAllExercises().get(0);
                sql.execute("CREATE TRIGGER reject_slot BEFORE INSERT ON StationReservation BEGIN SELECT RAISE(ABORT, 'fixture rejection'); END");
                sql.execute("CREATE TRIGGER reject_user BEFORE UPDATE ON User BEGIN SELECT RAISE(ABORT, 'fixture rejection'); END");
                sql.execute("CREATE TRIGGER reject_exercise BEFORE UPDATE ON Exercise BEGIN SELECT RAISE(ABORT, 'fixture rejection'); END");
                expectRollback(() -> repo.checkIn(member.userId, "Monday"));
                assert repo.getAllWorkoutPlans().isEmpty() && repo.getMemberCheckIns().isEmpty();
                for (String table : new String[]{"WorkoutPlan", "WorkoutPlanExercise", "MemberCheckIn", "StationReservation"}) {
                    try (var rows = sql.executeQuery("SELECT COUNT(*) FROM " + table)) {
                        assert rows.next() && rows.getInt(1) == 0 : table;
                    }
                }
                var profile = member.draft();
                profile.firstName = "Changed";
                var edit = exercise.draft();
                edit.name = "Changed";
                expectRollback(() -> repo.saveUser(profile, null));
                expectRollback(() -> repo.saveExercise(edit));
                assert repo.getMembers().get(0).firstName.equals("Original");
                assert !repo.getExerciseById(edit.exerciseId).name.equals("Changed");
                sql.execute("DROP TRIGGER reject_slot");
                sql.execute("DROP TRIGGER reject_user");
                sql.execute("DROP TRIGGER reject_exercise");
                repo.saveUser(profile, null);
                repo.saveExercise(edit);
                repo.renew(member.userId, today, Renewal.preview(profile, repo.getLatestMembership(member.userId), today).revision());
                var visit = repo.checkIn(member.userId, "Monday").visit();
                sql.execute("UPDATE StationReservation SET end_minute=1440");
                sql.execute("CREATE TRIGGER reject_checkout BEFORE UPDATE ON StationReservation " +
                        "BEGIN SELECT RAISE(ABORT, 'fixture rejection'); END");
                expectRollback(() -> repo.checkOutMember(visit.checkinId));
                assert visit.isCheckedIn();
                try (var row = sql.executeQuery("SELECT time_out FROM MemberCheckIn")) {
                    assert row.next() && row.getString(1) == null;
                }
                sql.execute("DROP TRIGGER reject_checkout");
                assert !repo.checkOutMember(visit.checkinId).isCheckedIn();
            }
            try (var repo = new DataRepository("", url)) {
                repo.initializeDatabase();
                var member = repo.getMembers().get(0);
                assert member.firstName.equals("Changed");
                assert repo.getAllExercises().stream().anyMatch(e -> e.name.equals("Changed"));
                assert repo.getMembershipsByUser(member.userId).size() == 2;
                assert repo.getAllWorkoutPlans().size() == 1;
                assert repo.getMemberCheckIns().size() == 1;
                assert !repo.getMemberCheckIns().get(0).isCheckedIn();
                assert !repo.getMemberCheckIns().get(0).reservations.isEmpty();
            }
            try (var conn = DriverManager.getConnection(url);
                 var update = conn.prepareStatement("UPDATE User SET password_hash=? WHERE username='admin'")) {
                update.setString(1, SecurityUtil.sha256("admin123"));
                update.executeUpdate();
            }
            try (var repo = new DataRepository("", url)) {
                repo.openForSetup();
                assert repo.needsSetup();
                repo.completeSetup("UpgradedFixture123!");
            }
            try (var repo = new DataRepository("", url)) {
                repo.openForSetup();
                assert !repo.needsSetup() && repo.authenticate("admin", "UpgradedFixture123!") != null;
                assert repo.getMembers().size() == 1 && repo.getMemberCheckIns().size() == 1;
            }
            System.out.println("SQLite rollback, retry and restart passed");
        } finally {
            Files.deleteIfExists(file);
        }
    }
}
