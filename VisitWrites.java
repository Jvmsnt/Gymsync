import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

final class VisitWrites {
    private VisitWrites() {}

    static void save(Connection conn, gymsyncapp.WorkoutPlan plan, gymsyncapp.MemberCheckIn visit) throws SQLException {
        conn.setAutoCommit(false);
        try {
            if (plan != null) insertPlan(conn, plan);
            if (visit != null) insertVisit(conn, visit);
            conn.commit();
        } catch (SQLException failure) {
            try {
                conn.rollback();
            } catch (SQLException rollback) {
                failure.addSuppressed(rollback);
            }
            throw failure;
        }
    }

    private static void insertPlan(Connection conn, gymsyncapp.WorkoutPlan plan) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO WorkoutPlan (workout_plan_id, user_id, plan_type, goal, date_created) VALUES (?,?,?,?,?)")) {
            ps.setInt(1, plan.workoutPlanId);
            ps.setInt(2, plan.userId);
            ps.setString(3, plan.planType);
            ps.setString(4, plan.goal);
            ps.setString(5, plan.dateCreated.toString());
            ps.executeUpdate();
        }
        for (var wpe : plan.exercises) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO WorkoutPlanExercise (id, workout_plan_id, exercise_id, day_of_week, sets, reps) VALUES (?,?,?,?,?,?)")) {
                ps.setInt(1, wpe.id);
                ps.setInt(2, wpe.workoutPlanId);
                ps.setInt(3, wpe.exerciseId);
                ps.setString(4, wpe.dayOfWeek);
                ps.setInt(5, wpe.sets);
                ps.setString(6, wpe.reps);
                ps.executeUpdate();
            }
        }
    }

    private static void insertVisit(Connection conn, gymsyncapp.MemberCheckIn ci) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO MemberCheckIn (checkin_id, user_id, visit_date, time_in, time_out, workout_plan_id, plan_goal, split_day_label) VALUES (?,?,?,?,?,?,?,?)")) {
            ps.setInt(1, ci.checkinId);
            ps.setInt(2, ci.userId);
            ps.setString(3, ci.visitDate.toString());
            ps.setString(4, ci.timeIn);
            ps.setString(5, null);
            ps.setInt(6, ci.workoutPlanId);
            ps.setString(7, ci.planGoal);
            ps.setString(8, ci.splitDayLabel);
            ps.executeUpdate();
        }
        for (var sr : ci.reservations) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO StationReservation (reservation_id, checkin_id, user_id, exercise_id, station_name, sets, reps, visit_date, start_minute, end_minute, slot_order, rotated) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)")) {
                ps.setInt(1, sr.reservationId);
                ps.setInt(2, sr.checkinId);
                ps.setInt(3, sr.userId);
                ps.setInt(4, sr.exerciseId);
                ps.setString(5, sr.stationName);
                ps.setInt(6, sr.sets);
                ps.setString(7, sr.reps);
                ps.setString(8, sr.visitDate.toString());
                ps.setInt(9, sr.startMinute);
                ps.setInt(10, sr.endMinute);
                ps.setInt(11, sr.slotOrder);
                ps.setInt(12, sr.rotated ? 1 : 0);
                ps.executeUpdate();
            }
        }
    }
}
