import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;

final class JdbcWrites {
    private JdbcWrites() {}

    interface Write {
        void run(Connection conn) throws SQLException;
    }

    // The caller owns the fresh connection and closes it after this operation.
    static void transaction(Connection conn, Write write) throws SQLException {
        conn.setAutoCommit(false);
        try {
            write.run(conn);
            conn.commit();
        } catch (SQLException | RuntimeException failure) {
            try {
                conn.rollback();
            } catch (SQLException rollback) {
                failure.addSuppressed(rollback);
            }
            throw failure;
        }
    }

    static int update(Connection conn, String sql, Object... values) throws SQLException {
        try (var statement = conn.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) statement.setObject(i + 1, values[i]);
            return statement.executeUpdate();
        }
    }

    static void insertUser(Connection conn, User u) throws SQLException {
        update(conn, "INSERT INTO User (user_id, username, password_hash, role, first_name, last_name, " +
                "contact_no, birthdate, gender, address, emergency_contact_name, emergency_contact_no, " +
                "fitness_level, discount_type, discount_id_no, fitness_goal, date_registered) " +
                "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                u.userId, u.username, u.passwordHash, u.role, u.firstName, u.lastName, u.contactNo,
                Objects.toString(u.birthdate, null), u.gender, u.address, u.emergencyContactName,
                u.emergencyContactNo, u.fitnessLevel, Objects.toString(u.discountType, "Regular"),
                u.discountIdNo, Objects.toString(u.fitnessGoal, "Bulk"), u.dateRegistered.toString());
    }

    static void insertExercise(Connection conn, Exercise ex) throws SQLException {
        update(conn, "INSERT INTO Exercise (exercise_id, name, muscle_group, difficulty, equipment, description) " +
                "VALUES (?,?,?,?,?,?)", ex.exerciseId, ex.name, ex.muscleGroup, ex.difficulty, ex.equipment, ex.description);
    }

    static void insertMembership(Connection conn, Membership m) throws SQLException {
        update(conn, "INSERT INTO Membership (membership_id, user_id, discount_type, discount_id_no, " +
                "fee_paid, start_date, end_date) VALUES (?,?,?,?,?,?,?)", m.membershipId, m.userId,
                m.discountType, m.discountIdNo, m.feePaid, m.startDate.toString(), m.endDate.toString());
    }

    static void upgrade(Connection conn, int userId, int walkInId) throws SQLException {
        update(conn, "UPDATE WalkInVisit SET upgraded_user_id=? WHERE walkin_id=?", userId, walkInId);
    }

    static void save(Connection conn, WorkoutPlan plan, MemberCheckIn visit) throws SQLException {
        transaction(conn, db -> {
            if (plan != null) insertPlan(db, plan);
            if (visit != null) insertVisit(db, visit);
        });
    }

    private static void insertPlan(Connection conn, WorkoutPlan plan) throws SQLException {
        update(conn, "INSERT INTO WorkoutPlan (workout_plan_id, user_id, plan_type, goal, date_created) VALUES (?,?,?,?,?)",
                plan.workoutPlanId, plan.userId, plan.planType, plan.goal, plan.dateCreated.toString());
        for (var wpe : plan.exercises) {
            update(conn, "INSERT INTO WorkoutPlanExercise (id, workout_plan_id, exercise_id, day_of_week, sets, reps) VALUES (?,?,?,?,?,?)",
                    wpe.id, wpe.workoutPlanId, wpe.exerciseId, wpe.dayOfWeek, wpe.sets, wpe.reps);
        }
    }

    private static void insertVisit(Connection conn, MemberCheckIn ci) throws SQLException {
        update(conn, "INSERT INTO MemberCheckIn (checkin_id, user_id, visit_date, time_in, time_out, " +
                "workout_plan_id, plan_goal, split_day_label) VALUES (?,?,?,?,?,?,?,?)",
                ci.checkinId, ci.userId, ci.visitDate.toString(), ci.timeIn, null, ci.workoutPlanId,
                ci.planGoal, ci.splitDayLabel);
        for (var sr : ci.reservations) {
            update(conn, "INSERT INTO StationReservation (reservation_id, checkin_id, user_id, exercise_id, station_name, " +
                    "sets, reps, visit_date, start_minute, end_minute, slot_order, rotated) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)",
                    sr.reservationId, sr.checkinId, sr.userId, sr.exerciseId, sr.stationName, sr.sets,
                    sr.reps, sr.visitDate.toString(), sr.startMinute, sr.endMinute, sr.slotOrder, sr.rotated ? 1 : 0);
        }
    }
}
