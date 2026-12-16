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
            try (var repo = new gymsyncapp.DataRepository("", url);
                 var conn = DriverManager.getConnection(url);
                 var sql = conn.createStatement()) {
                repo.initializeDatabase(() -> "FixtureOnly123!");
                var member = new gymsyncapp.User();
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
                repo.checkIn(member.userId, "Monday");
            }
            try (var repo = new gymsyncapp.DataRepository("", url)) {
                repo.initializeDatabase();
                var member = repo.getMembers().get(0);
                assert member.firstName.equals("Changed");
                assert repo.getAllExercises().stream().anyMatch(e -> e.name.equals("Changed"));
                assert repo.getMembershipsByUser(member.userId).size() == 2;
                assert repo.getAllWorkoutPlans().size() == 1;
                assert repo.getMemberCheckIns().size() == 1;
                assert !repo.getMemberCheckIns().get(0).reservations.isEmpty();
            }
            System.out.println("SQLite rollback, retry and restart passed");
        } finally {
            Files.deleteIfExists(file);
        }
    }
}
