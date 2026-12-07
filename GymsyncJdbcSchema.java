import java.sql.*;
import java.time.LocalDate;
import java.util.*;

/**
 * JDBC schema bootstrap, column migrations, initial database sync, and hydration
 * for gymsyncapp.DataRepository.
 */
final class GymsyncJdbcSchema {
    private GymsyncJdbcSchema() {}

    static void ensureColumn(Connection conn, String table, String colDef) {
        try (Statement st = conn.createStatement()) {
            st.execute("ALTER TABLE " + table + " ADD COLUMN " + colDef);
        } catch (SQLException ignored) {
            // Column already exists
        }
    }

    static void createTablesIfNotExist(Connection conn, boolean isMySql) throws SQLException {
        String pkAuto = isMySql ? "INTEGER PRIMARY KEY AUTO_INCREMENT" : "INTEGER PRIMARY KEY AUTOINCREMENT";
        String tableSuffix = isMySql ? " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci" : "";
        try (Statement st = conn.createStatement()) {
            if (!isMySql) {
                st.execute("PRAGMA foreign_keys = ON;");
            }
            st.execute("CREATE TABLE IF NOT EXISTS User (" +
                    "user_id " + pkAuto + "," +
                    "username VARCHAR(50) NOT NULL UNIQUE," +
                    "password_hash VARCHAR(255) NOT NULL," +
                    "role VARCHAR(15) NOT NULL," +
                    "first_name VARCHAR(60) NOT NULL," +
                    "last_name VARCHAR(60) NOT NULL," +
                    "contact_no VARCHAR(25) NOT NULL," +
                    "birthdate DATE NULL," +
                    "gender VARCHAR(20) NULL," +
                    "address VARCHAR(255) NULL," +
                    "emergency_contact_name VARCHAR(100) NULL," +
                    "emergency_contact_no VARCHAR(25) NULL," +
                    "fitness_level VARCHAR(20) NULL," +
                    "discount_type VARCHAR(20) NOT NULL DEFAULT 'Regular'," +
                    "discount_id_no VARCHAR(60) NULL," +
                    "fitness_goal VARCHAR(30) NULL DEFAULT 'Bulk'," +
                    "date_registered DATE NOT NULL)" + tableSuffix);
            st.execute("CREATE TABLE IF NOT EXISTS Membership (" +
                    "membership_id " + pkAuto + "," +
                    "user_id INTEGER NOT NULL," +
                    "discount_type VARCHAR(20) NOT NULL DEFAULT 'Regular'," +
                    "discount_id_no VARCHAR(60) NULL," +
                    "fee_paid DECIMAL(10,2) NOT NULL DEFAULT 1000.00," +
                    "start_date DATE NOT NULL," +
                    "end_date DATE NOT NULL," +
                    "FOREIGN KEY (user_id) REFERENCES User(user_id) ON DELETE CASCADE)" + tableSuffix);
            st.execute("CREATE TABLE IF NOT EXISTS Exercise (" +
                    "exercise_id " + pkAuto + "," +
                    "name VARCHAR(100) NOT NULL UNIQUE," +
                    "muscle_group VARCHAR(40) NOT NULL," +
                    "difficulty VARCHAR(20) NOT NULL," +
                    "equipment VARCHAR(80) NOT NULL," +
                    "description TEXT NOT NULL)" + tableSuffix);
            st.execute("CREATE TABLE IF NOT EXISTS WorkoutPlan (" +
                    "workout_plan_id " + pkAuto + "," +
                    "user_id INTEGER NOT NULL," +
                    "plan_type VARCHAR(20) NOT NULL," +
                    "goal VARCHAR(120) NOT NULL," +
                    "date_created DATE NOT NULL," +
                    "FOREIGN KEY (user_id) REFERENCES User(user_id) ON DELETE CASCADE)" + tableSuffix);
            st.execute("CREATE TABLE IF NOT EXISTS WorkoutPlanExercise (" +
                    "id " + pkAuto + "," +
                    "workout_plan_id INTEGER NOT NULL," +
                    "exercise_id INTEGER NOT NULL," +
                    "day_of_week VARCHAR(20) NOT NULL," +
                    "sets INTEGER NOT NULL," +
                    "reps VARCHAR(25) NOT NULL," +
                    "FOREIGN KEY (workout_plan_id) REFERENCES WorkoutPlan(workout_plan_id) ON DELETE CASCADE," +
                    "FOREIGN KEY (exercise_id) REFERENCES Exercise(exercise_id) ON DELETE RESTRICT)" + tableSuffix);
            st.execute("CREATE TABLE IF NOT EXISTS WalkInVisit (" +
                    "walkin_id " + pkAuto + "," +
                    "full_name VARCHAR(120) NOT NULL," +
                    "contact_no VARCHAR(25) NULL," +
                    "discount_type VARCHAR(20) NOT NULL DEFAULT 'Regular'," +
                    "discount_id_no VARCHAR(60) NULL," +
                    "fee_paid DECIMAL(10,2) NOT NULL DEFAULT 100.00," +
                    "visit_date DATE NOT NULL," +
                    "time_in VARCHAR(20) NOT NULL," +
                    "time_out VARCHAR(20) NULL," +
                    "notes VARCHAR(255) NULL," +
                    "upgraded_user_id INTEGER NULL," +
                    "FOREIGN KEY (upgraded_user_id) REFERENCES User(user_id) ON DELETE SET NULL)" + tableSuffix);
            st.execute("CREATE TABLE IF NOT EXISTS MemberCheckIn (" +
                    "checkin_id " + pkAuto + "," +
                    "user_id INTEGER NOT NULL," +
                    "visit_date DATE NOT NULL," +
                    "time_in VARCHAR(20) NOT NULL," +
                    "time_out VARCHAR(20) NULL," +
                    "workout_plan_id INTEGER NOT NULL DEFAULT 0," +
                    "plan_goal VARCHAR(120) NULL," +
                    "split_day_label VARCHAR(20) NOT NULL," +
                    "FOREIGN KEY (user_id) REFERENCES User(user_id) ON DELETE CASCADE)" + tableSuffix);
            st.execute("CREATE TABLE IF NOT EXISTS StationReservation (" +
                    "reservation_id " + pkAuto + "," +
                    "checkin_id INTEGER NOT NULL," +
                    "user_id INTEGER NOT NULL," +
                    "exercise_id INTEGER NOT NULL," +
                    "station_name VARCHAR(100) NOT NULL," +
                    "sets INTEGER NOT NULL," +
                    "reps VARCHAR(25) NOT NULL," +
                    "visit_date DATE NOT NULL," +
                    "start_minute INTEGER NOT NULL," +
                    "end_minute INTEGER NOT NULL," +
                    "slot_order INTEGER NOT NULL," +
                    "rotated INTEGER NOT NULL DEFAULT 0," +
                    "FOREIGN KEY (checkin_id) REFERENCES MemberCheckIn(checkin_id) ON DELETE CASCADE," +
                    "FOREIGN KEY (user_id) REFERENCES User(user_id) ON DELETE CASCADE)" + tableSuffix);
        }
        ensureColumn(conn, "User", "discount_type VARCHAR(20) NOT NULL DEFAULT 'Regular'");
        ensureColumn(conn, "User", "discount_id_no VARCHAR(60) NULL");
        ensureColumn(conn, "User", "fitness_goal VARCHAR(30) NULL DEFAULT 'Bulk'");
        ensureColumn(conn, "Membership", "discount_type VARCHAR(20) NOT NULL DEFAULT 'Regular'");
        ensureColumn(conn, "Membership", "discount_id_no VARCHAR(60) NULL");
        ensureColumn(conn, "Membership", "fee_paid DECIMAL(10,2) NOT NULL DEFAULT 1000.00");
        ensureColumn(conn, "WalkInVisit", "discount_type VARCHAR(20) NOT NULL DEFAULT 'Regular'");
        ensureColumn(conn, "WalkInVisit", "discount_id_no VARCHAR(60) NULL");
        ensureColumn(conn, "MemberCheckIn", "workout_plan_id INTEGER NOT NULL DEFAULT 0");
        ensureColumn(conn, "StationReservation", "rotated INTEGER NOT NULL DEFAULT 0");
    }

    static void bindUserInsert(PreparedStatement ps, gymsyncapp.User u) throws SQLException {
        ps.setInt(1, u.userId);
        ps.setString(2, u.username);
        ps.setString(3, u.passwordHash);
        ps.setString(4, u.role);
        ps.setString(5, u.firstName);
        ps.setString(6, u.lastName);
        ps.setString(7, u.contactNo);
        ps.setString(8, u.birthdate != null ? u.birthdate.toString() : null);
        ps.setString(9, u.gender);
        ps.setString(10, u.address);
        ps.setString(11, u.emergencyContactName);
        ps.setString(12, u.emergencyContactNo);
        ps.setString(13, u.fitnessLevel);
        ps.setString(14, u.discountType != null ? u.discountType : "Regular");
        ps.setString(15, u.discountIdNo);
        ps.setString(16, u.fitnessGoal != null ? u.fitnessGoal : "Bulk");
        ps.setString(17, u.dateRegistered.toString());
    }

    static void syncIfDatabaseEmpty(Connection conn, gymsyncapp.DataRepository repo) throws SQLException {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM User")) {
            if (rs.next() && rs.getInt(1) > 0) return;
        }
        boolean prevAutoCommit = conn.getAutoCommit();
        conn.setAutoCommit(false);
        try {
            for (gymsyncapp.User u : repo.users) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO User (user_id, username, password_hash, role, first_name, last_name, " +
                                "contact_no, birthdate, gender, address, emergency_contact_name, emergency_contact_no, " +
                                "fitness_level, discount_type, discount_id_no, fitness_goal, date_registered) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)")) {
                    bindUserInsert(ps, u);
                    ps.executeUpdate();
                }
            }
            for (gymsyncapp.Membership m : repo.memberships) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO Membership (membership_id, user_id, discount_type, discount_id_no, fee_paid, start_date, end_date) VALUES (?,?,?,?,?,?,?)")) {
                    ps.setInt(1, m.membershipId);
                    ps.setInt(2, m.userId);
                    ps.setString(3, m.discountType != null ? m.discountType : "Regular");
                    ps.setString(4, m.discountIdNo);
                    ps.setDouble(5, m.feePaid);
                    ps.setString(6, m.startDate.toString());
                    ps.setString(7, m.endDate.toString());
                    ps.executeUpdate();
                }
            }
            for (gymsyncapp.Exercise ex : repo.exercises) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO Exercise (exercise_id, name, muscle_group, difficulty, equipment, description) VALUES (?,?,?,?,?,?)")) {
                    ps.setInt(1, ex.exerciseId);
                    ps.setString(2, ex.name);
                    ps.setString(3, ex.muscleGroup);
                    ps.setString(4, ex.difficulty);
                    ps.setString(5, ex.equipment);
                    ps.setString(6, ex.description);
                    ps.executeUpdate();
                }
            }
            for (gymsyncapp.WorkoutPlan wp : repo.workoutPlans) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO WorkoutPlan (workout_plan_id, user_id, plan_type, goal, date_created) VALUES (?,?,?,?,?)")) {
                    ps.setInt(1, wp.workoutPlanId);
                    ps.setInt(2, wp.userId);
                    ps.setString(3, wp.planType);
                    ps.setString(4, wp.goal);
                    ps.setString(5, wp.dateCreated.toString());
                    ps.executeUpdate();
                }
                for (gymsyncapp.WorkoutPlanExercise wpe : wp.exercises) {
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
            for (gymsyncapp.WalkInVisit w : repo.walkIns) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO WalkInVisit (walkin_id, full_name, contact_no, discount_type, discount_id_no, fee_paid, visit_date, time_in, time_out, notes, upgraded_user_id) VALUES (?,?,?,?,?,?,?,?,?,?,?)")) {
                    ps.setInt(1, w.walkinId);
                    ps.setString(2, w.fullName);
                    ps.setString(3, w.contactNo);
                    ps.setString(4, w.discountType != null ? w.discountType : "Regular");
                    ps.setString(5, w.discountIdNo);
                    ps.setDouble(6, w.feePaid);
                    ps.setString(7, w.visitDate.toString());
                    ps.setString(8, w.timeIn);
                    ps.setString(9, w.timeOut);
                    ps.setString(10, w.notes);
                    if (w.upgradedUserId != null) ps.setInt(11, w.upgradedUserId);
                    else ps.setNull(11, Types.INTEGER);
                    ps.executeUpdate();
                }
            }
            for (gymsyncapp.MemberCheckIn ci : repo.memberCheckIns) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO MemberCheckIn (checkin_id, user_id, visit_date, time_in, time_out, workout_plan_id, plan_goal, split_day_label) VALUES (?,?,?,?,?,?,?,?)")) {
                    ps.setInt(1, ci.checkinId);
                    ps.setInt(2, ci.userId);
                    ps.setString(3, ci.visitDate.toString());
                    ps.setString(4, ci.timeIn);
                    ps.setString(5, ci.timeOut);
                    ps.setInt(6, ci.workoutPlanId);
                    ps.setString(7, ci.planGoal);
                    ps.setString(8, ci.splitDayLabel);
                    ps.executeUpdate();
                }
                for (gymsyncapp.StationReservation sr : ci.reservations) {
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
            conn.commit();
        } catch (SQLException ex) {
            try {
                conn.rollback();
            } catch (SQLException rollbackEx) {
                ex.addSuppressed(rollbackEx);
            }
            throw ex;
        } finally {
            conn.setAutoCommit(prevAutoCommit);
        }
    }

    static LocalDate parseSqlDate(String raw, LocalDate fallback) {
        if (raw == null) return fallback;
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) return fallback;
        if (trimmed.length() > 10) trimmed = trimmed.substring(0, 10);
        return LocalDate.parse(trimmed);
    }

    static void loadFromJdbc(Connection conn, gymsyncapp.DataRepository repo) throws SQLException {
        repo.users.clear();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM User ORDER BY user_id")) {
            while (rs.next()) {
                gymsyncapp.User u = new gymsyncapp.User();
                u.userId = rs.getInt("user_id");
                u.username = rs.getString("username");
                u.passwordHash = rs.getString("password_hash");
                u.role = rs.getString("role");
                u.firstName = rs.getString("first_name");
                u.lastName = rs.getString("last_name");
                u.contactNo = rs.getString("contact_no");
                u.birthdate = parseSqlDate(rs.getString("birthdate"), null);
                u.gender = rs.getString("gender");
                u.address = rs.getString("address");
                u.emergencyContactName = rs.getString("emergency_contact_name");
                u.emergencyContactNo = rs.getString("emergency_contact_no");
                u.fitnessLevel = rs.getString("fitness_level");
                String dType = rs.getString("discount_type");
                u.discountType = (dType != null && !dType.isEmpty()) ? dType : "Regular";
                u.discountIdNo = rs.getString("discount_id_no");
                String fGoal = rs.getString("fitness_goal");
                u.fitnessGoal = (fGoal != null && !fGoal.isEmpty()) ? fGoal : "Bulk";
                u.dateRegistered = parseSqlDate(rs.getString("date_registered"), LocalDate.now());
                repo.users.add(u);
                repo.nextUserId = Math.max(repo.nextUserId, u.userId + 1);
            }
        }

        repo.memberships.clear();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM Membership ORDER BY membership_id")) {
            while (rs.next()) {
                gymsyncapp.Membership m = new gymsyncapp.Membership();
                m.membershipId = rs.getInt("membership_id");
                m.userId = rs.getInt("user_id");
                String mRate = rs.getString("discount_type");
                m.discountType = (mRate != null && !mRate.isEmpty()) ? mRate : "Regular";
                m.discountIdNo = rs.getString("discount_id_no");
                double fPaid = rs.getDouble("fee_paid");
                m.feePaid = fPaid > 0 ? fPaid : gymsyncapp.BusinessRules.monthlyFeeForRate(m.discountType);
                m.startDate = parseSqlDate(rs.getString("start_date"), LocalDate.now());
                m.endDate = parseSqlDate(rs.getString("end_date"), LocalDate.now());
                repo.memberships.add(m);
                repo.nextMembershipId = Math.max(repo.nextMembershipId, m.membershipId + 1);
            }
        }

        repo.exercises.clear();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM Exercise ORDER BY exercise_id")) {
            while (rs.next()) {
                gymsyncapp.Exercise ex = new gymsyncapp.Exercise();
                ex.exerciseId = rs.getInt("exercise_id");
                ex.name = rs.getString("name");
                ex.muscleGroup = rs.getString("muscle_group");
                ex.difficulty = rs.getString("difficulty");
                ex.equipment = rs.getString("equipment");
                ex.description = rs.getString("description");
                repo.exercises.add(ex);
                repo.nextExerciseId = Math.max(repo.nextExerciseId, ex.exerciseId + 1);
            }
        }

        repo.workoutPlans.clear();
        Map<Integer, gymsyncapp.WorkoutPlan> planMap = new LinkedHashMap<>();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM WorkoutPlan ORDER BY workout_plan_id DESC")) {
            while (rs.next()) {
                gymsyncapp.WorkoutPlan wp = new gymsyncapp.WorkoutPlan();
                wp.workoutPlanId = rs.getInt("workout_plan_id");
                wp.userId = rs.getInt("user_id");
                wp.planType = rs.getString("plan_type");
                wp.goal = rs.getString("goal");
                wp.dateCreated = parseSqlDate(rs.getString("date_created"), LocalDate.now());
                repo.workoutPlans.add(wp);
                planMap.put(wp.workoutPlanId, wp);
                repo.nextPlanId = Math.max(repo.nextPlanId, wp.workoutPlanId + 1);
            }
        }
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(
                     "SELECT wpe.*, e.name AS ex_name, e.muscle_group, e.equipment " +
                     "FROM WorkoutPlanExercise wpe JOIN Exercise e ON wpe.exercise_id = e.exercise_id " +
                     "ORDER BY wpe.id")) {
            while (rs.next()) {
                gymsyncapp.WorkoutPlanExercise wpe = new gymsyncapp.WorkoutPlanExercise();
                wpe.id = rs.getInt("id");
                wpe.workoutPlanId = rs.getInt("workout_plan_id");
                wpe.exerciseId = rs.getInt("exercise_id");
                wpe.exerciseName = rs.getString("ex_name");
                wpe.muscleGroup = rs.getString("muscle_group");
                wpe.equipment = rs.getString("equipment");
                wpe.dayOfWeek = rs.getString("day_of_week");
                wpe.sets = rs.getInt("sets");
                wpe.reps = rs.getString("reps");
                gymsyncapp.WorkoutPlan parent = planMap.get(wpe.workoutPlanId);
                if (parent != null) parent.exercises.add(wpe);
                repo.nextPlanExId = Math.max(repo.nextPlanExId, wpe.id + 1);
            }
        }

        repo.walkIns.clear();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM WalkInVisit ORDER BY visit_date DESC, walkin_id DESC")) {
            while (rs.next()) {
                gymsyncapp.WalkInVisit w = new gymsyncapp.WalkInVisit();
                w.walkinId = rs.getInt("walkin_id");
                w.fullName = rs.getString("full_name");
                w.contactNo = rs.getString("contact_no");
                String wRate = rs.getString("discount_type");
                w.discountType = (wRate != null && !wRate.isEmpty()) ? wRate : "Regular";
                w.discountIdNo = rs.getString("discount_id_no");
                w.feePaid = rs.getDouble("fee_paid");
                w.visitDate = parseSqlDate(rs.getString("visit_date"), LocalDate.now());
                w.timeIn = rs.getString("time_in");
                w.timeOut = rs.getString("time_out");
                w.notes = rs.getString("notes");
                Object upgObj = rs.getObject("upgraded_user_id");
                w.upgradedUserId = (upgObj instanceof Number) ? ((Number) upgObj).intValue() : null;
                repo.walkIns.add(w);
                repo.nextWalkInId = Math.max(repo.nextWalkInId, w.walkinId + 1);
            }
        }

        repo.memberCheckIns.clear();
        Map<Integer, gymsyncapp.MemberCheckIn> ciMap = new LinkedHashMap<>();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM MemberCheckIn ORDER BY visit_date DESC, checkin_id DESC")) {
            while (rs.next()) {
                gymsyncapp.MemberCheckIn ci = new gymsyncapp.MemberCheckIn();
                ci.checkinId = rs.getInt("checkin_id");
                ci.userId = rs.getInt("user_id");
                gymsyncapp.User mem = repo.users.stream().filter(u -> u.userId == ci.userId).findFirst().orElse(null);
                ci.memberName = mem != null ? mem.getFullName() : ("Member #" + ci.userId);
                ci.visitDate = parseSqlDate(rs.getString("visit_date"), LocalDate.now());
                ci.timeIn = rs.getString("time_in");
                ci.timeOut = rs.getString("time_out");
                ci.workoutPlanId = rs.getInt("workout_plan_id");
                ci.planGoal = rs.getString("plan_goal");
                ci.splitDayLabel = rs.getString("split_day_label");
                repo.memberCheckIns.add(ci);
                ciMap.put(ci.checkinId, ci);
                repo.nextCheckInId = Math.max(repo.nextCheckInId, ci.checkinId + 1);
            }
        }
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM StationReservation ORDER BY reservation_id")) {
            while (rs.next()) {
                gymsyncapp.StationReservation sr = new gymsyncapp.StationReservation();
                sr.reservationId = rs.getInt("reservation_id");
                sr.checkinId = rs.getInt("checkin_id");
                sr.userId = rs.getInt("user_id");
                sr.exerciseId = rs.getInt("exercise_id");
                sr.stationName = rs.getString("station_name");
                sr.sets = rs.getInt("sets");
                sr.reps = rs.getString("reps");
                sr.visitDate = parseSqlDate(rs.getString("visit_date"), LocalDate.now());
                sr.startMinute = rs.getInt("start_minute");
                sr.endMinute = rs.getInt("end_minute");
                sr.slotOrder = rs.getInt("slot_order");
                sr.rotated = rs.getInt("rotated") == 1;
                gymsyncapp.Exercise ex = repo.getExerciseById(sr.exerciseId);
                if (ex != null) {
                    sr.exerciseName = ex.name;
                    sr.muscleGroup = ex.muscleGroup;
                    sr.primaryMuscles = ex.getPrimaryMuscles();
                    sr.secondaryMuscles = ex.getSecondaryMuscles();
                }
                gymsyncapp.MemberCheckIn parent = ciMap.get(sr.checkinId);
                if (parent != null) {
                    sr.memberName = parent.memberName;
                    parent.reservations.add(sr);
                }
                repo.nextReservationId = Math.max(repo.nextReservationId, sr.reservationId + 1);
            }
        }
    }
}
