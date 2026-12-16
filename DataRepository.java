import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.ConcurrentModificationException;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import javax.swing.JOptionPane;
import javax.swing.JPasswordField;

public class DataRepository implements AutoCloseable {
    private static String getConfig(String propKey, String envKey, String defaultVal) {
        String val = System.getProperty(propKey);
        if (val != null && !val.trim().isEmpty()) return val.trim();
        val = System.getenv(envKey);
        if (val != null && !val.trim().isEmpty()) return val.trim();
        return defaultVal;
    }

    private final String jdbcUrl;
    private static final String JDBC_USER = getConfig("gymsync.db.user", "GYMSYNC_DB_USER", "");
    private static final String JDBC_PASS = getConfig("gymsync.db.password", "GYMSYNC_DB_PASSWORD", "");
    private final Path localStorePath;
    private boolean jdbcAvailable = false;

    private FileChannel storeLock;
    private final boolean demo;
    private boolean storageFailed;
    private boolean setupRequired;

    public DataRepository() {
        this(getConfig("gymsync.store.file", "GYMSYNC_STORE_FILE", ""),
                getConfig("gymsync.db.url", "GYMSYNC_DB_URL", ""));
    }

    DataRepository(String store, String url) {
        demo = "memory".equalsIgnoreCase(store) || "none".equalsIgnoreCase(store);
        // Keep pre-existing default SQLite deployments on their original backend.
        if (store.isEmpty() && url.isEmpty() && Files.exists(Paths.get("gymsync.db"))) {
            if (Files.exists(Paths.get("gymsync.dat"))) {
                throw new IllegalStateException("Both stores exist. Select GYMSYNC_DB_URL or GYMSYNC_STORE_FILE.");
            }
            url = "jdbc:sqlite:gymsync.db";
        }
        jdbcUrl = demo ? "" : url;
        localStorePath = demo || !jdbcUrl.isEmpty() ? null
                : Paths.get(store.isEmpty() ? "gymsync.dat" : store).toAbsolutePath().normalize();
    }

    public boolean isDemo() { return demo; }

    private boolean isMySqlUrl() {
        return jdbcUrl.toLowerCase(Locale.ROOT).startsWith("jdbc:mysql:");
    }

    public boolean isMySql() {
        return isMySqlUrl();
    }

    private Connection openConnection() throws SQLException {
        Connection conn = !JDBC_USER.isEmpty()
                ? DriverManager.getConnection(jdbcUrl, JDBC_USER, JDBC_PASS)
                : DriverManager.getConnection(jdbcUrl);
        if (!isMySqlUrl()) {
            try (Statement st = conn.createStatement()) {
                st.execute("PRAGMA foreign_keys = ON;");
            }
        }
        return conn;
    }

    static final DateTimeFormatter WALKIN_TIME_FMT =
            DateTimeFormatter.ofPattern("hh:mm a", Locale.US);

    final List<User> users = new ArrayList<>();
    final List<Membership> memberships = new ArrayList<>();
    final List<Exercise> exercises = new ArrayList<>();
    final List<WorkoutPlan> workoutPlans = new ArrayList<>();
    final List<WalkInVisit> walkIns = new ArrayList<>();
    final List<MemberCheckIn> memberCheckIns = new ArrayList<>();
    int nextUserId = 1;
    int nextMembershipId = 1;
    int nextExerciseId = 1;
    int nextPlanId = 1;
    int nextPlanExId = 1;
    int nextWalkInId = 1;
    int nextCheckInId = 1;
    int nextReservationId = 1;

    public void initializeDatabase() {
        initializeDatabase(DataRepository::promptAdminPassword);
    }

    void initializeDatabase(Supplier<String> initialPassword) {
        openForSetup();
        try {
            if (setupRequired) completeSetup(initialPassword.get());
        } catch (RuntimeException failure) {
            close();
            throw failure;
        }
    }

    void openForSetup() {
        if (demo) {
            GymsyncDemoSeeds.seedDefaults(this);
            return;
        }
        try {
            if (localStorePath != null) {
                storeLock = GymsyncLocalStore.lock(localStorePath);
                if (!Files.notExists(localStorePath)) GymsyncLocalStore.load(localStorePath, this);
            } else {
                try (Connection conn = openConnection()) {
                    GymsyncJdbcSchema.createTablesIfNotExist(conn, isMySqlUrl());
                    GymsyncJdbcSchema.loadFromJdbc(conn, this);
                    jdbcAvailable = true;
                }
            }
            setupRequired = users.isEmpty() || legacyAdmin() != null;
        } catch (IOException | SQLException failure) {
            close();
            throw new IllegalStateException("Could not open GymSync storage. Check the selected store and restore a backup if needed.", failure);
        } catch (RuntimeException failure) {
            close();
            throw failure;
        }
    }

    boolean needsSetup() {
        return setupRequired;
    }

    private User legacyAdmin() {
        for (User user : users) {
            if ("Admin".equalsIgnoreCase(user.role) && "admin".equalsIgnoreCase(user.username)
                    && SecurityUtil.verifyPassword("admin123", user.passwordHash)) return user;
        }
        return null;
    }

    synchronized User completeSetup(String password) {
        if (!setupRequired) throw new ConcurrentModificationException("Setup is already complete. Sign in instead.");
        validateSetupPassword(password);
        User admin;
        try {
            if (users.isEmpty()) {
                admin = createAdministrator(password);
            } else {
                User legacy = legacyAdmin();
                if (legacy == null) throw new IllegalStateException("Restart GymSync to reload the administrator.");
                if (jdbcAvailable) {
                    String hash = SecurityUtil.hashPassword(password);
                    try (Connection conn = openConnection();
                         PreparedStatement update = conn.prepareStatement(
                                 "UPDATE User SET password_hash=? WHERE user_id=? AND password_hash=?")) {
                        update.setString(1, hash);
                        update.setInt(2, legacy.userId);
                        update.setString(3, legacy.passwordHash);
                        if (update.executeUpdate() != 1) throw new ConcurrentModificationException("Account changed. Restart GymSync.");
                    }
                    legacy.passwordHash = hash;
                    admin = legacy;
                } else {
                    admin = saveUser(legacy.draft(), password);
                }
            }
        } catch (SQLException failure) {
            throw jdbcWriteError("admin setup", failure);
        }
        setupRequired = false;
        return admin;
    }

    private User createAdministrator(String password) throws SQLException {
        User admin = new User();
        admin.username = "admin";
        admin.role = "Admin";
        admin.firstName = "Gym";
        admin.lastName = "Administrator";
        admin.contactNo = "";
        boolean needsLibrary = exercises.isEmpty();
        if (needsLibrary) GymsyncDemoSeeds.seedExercises(this);
        if (!jdbcAvailable) return saveUser(admin, password);

        admin.userId = nextUserId;
        admin.dateRegistered = LocalDate.now();
        admin.passwordHash = SecurityUtil.hashPassword(password);
        try (Connection conn = openConnection()) {
            GymsyncJdbcSchema.initializeRoster(conn, admin, needsLibrary ? exercises : List.of());
        } catch (SQLException failure) {
            if (needsLibrary) {
                exercises.clear();
                nextExerciseId = 1;
            }
            throw failure;
        }
        users.add(admin);
        nextUserId++;
        return admin;
    }

    private static void validateSetupPassword(String password) {
        if (password == null || password.length() < 12 || !password.equals(password.strip())) {
            throw new IllegalArgumentException("Use at least 12 characters with no leading or trailing spaces.");
        }
    }

    private static String promptAdminPassword() {
        String configured = System.getenv("GYMSYNC_INITIAL_ADMIN_PASSWORD");
        if (configured != null) return configured;
        String prompt = "Set a new password for admin (at least 12 characters)";
        if (GraphicsEnvironment.isHeadless() || Boolean.getBoolean("gymsync.headless")) {
            throw new IllegalStateException("Set GYMSYNC_INITIAL_ADMIN_PASSWORD for initial setup.");
        }
        JPasswordField field = new JPasswordField(24);
        int result = JOptionPane.showConfirmDialog(null, new Object[]{prompt, field},
                "GymSync setup", JOptionPane.OK_CANCEL_OPTION);
        if (result != JOptionPane.OK_OPTION) throw new IllegalStateException("Setup cancelled.");
        return new String(field.getPassword());
    }

    @Override
    public synchronized void close() {
        if (storeLock != null) {
            try {
                storeLock.close();
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            } finally {
                storeLock = null;
            }
        }
    }

    private void logSqlError(String operation, SQLException ex) {
        System.err.println("[DataRepository] " + operation + " failed: " + ex.getMessage());
    }

    public boolean isJdbcConnected() {
        return jdbcAvailable;
    }

    public boolean isLocalDiskBacked() {
        return !jdbcAvailable && localStorePath != null;
    }

    public boolean isPersistent() {
        return jdbcAvailable || localStorePath != null;
    }

    public String getStorageModeLabel() {
        if (jdbcAvailable) {
            return isMySql() ? "MySQL Live" : "SQLite Live";
        }
        return localStorePath != null ? "Local Disk" : "Demo (memory)";
    }

    boolean storageFailed() { return storageFailed; }

    private synchronized void saveToLocalStore() {
        if (storageFailed || storeLock == null) throw new IllegalStateException("Local store unavailable");
        try {
            writeSnapshot(localStorePath);
        } catch (IOException failure) {
            // API calls are serialized and Swing mutations run on the event thread.
            // Restore the last committed state before another operation can run.
            try {
                GymsyncLocalStore.load(localStorePath, this);
            } catch (IOException | RuntimeException recoveryFailure) {
                storageFailed = true;
                failure.addSuppressed(recoveryFailure);
            }
            throw new UncheckedIOException("Local save failed. Check disk space and permissions.", failure);
        }
    }

    void writeSnapshot(Path file) throws IOException {
        GymsyncLocalStore.save(file, this);
    }

    public User authenticate(String username, String rawPassword) {
        if (username == null || rawPassword == null) return null;
        if (!demo && ("admin123".equals(rawPassword) || "staff123".equals(rawPassword))) return null;
        String cleanUser = username.trim();
        for (User u : users) {
            if (u.username.equalsIgnoreCase(cleanUser)
                    && SecurityUtil.verifyPassword(rawPassword, u.passwordHash)) {
                if (SecurityUtil.needsRehash(u.passwordHash)) {
                    String upgraded = SecurityUtil.hashPassword(rawPassword);
                    if (jdbcAvailable) {
                        try (Connection conn = openConnection();
                             PreparedStatement ps = conn.prepareStatement("UPDATE User SET password_hash=? WHERE user_id=?")) {
                            ps.setString(1, upgraded);
                            ps.setInt(2, u.userId);
                            if (ps.executeUpdate() != 1) return u;
                        } catch (SQLException sqlEx) {
                            logSqlError("authenticate(rehash)", sqlEx);
                            return u;
                        }
                    }
                    u.passwordHash = upgraded;
                    if (isLocalDiskBacked()) saveToLocalStore();
                }
                return u;
            }
        }
        return null;
    }

    public List<User> getAllUsers() { return new ArrayList<>(users); }

    public List<User> getMembers() {
        return users.stream().filter(u -> "Member".equalsIgnoreCase(u.role)).collect(Collectors.toList());
    }

    public List<Exercise> getAllExercises() { return new ArrayList<>(exercises); }

    public Exercise getExerciseById(int exerciseId) {
        return exercises.stream().filter(e -> e.exerciseId == exerciseId).findFirst().orElse(null);
    }

    public Membership getLatestMembership(int userId) {
        return memberships.stream()
                .filter(m -> m.userId == userId)
                .max(Membership.BY_END_DATE)
                .orElse(null);
    }

    public List<Membership> getMembershipsByUser(int userId) {
        return memberships.stream()
                .filter(m -> m.userId == userId)
                .sorted(Membership.BY_END_DATE.reversed())
                .collect(Collectors.toList());
    }

    public List<Membership> getAllMemberships() { return new ArrayList<>(memberships); }

    public boolean usernameExists(String username, int excludeUserId) {
        return users.stream().anyMatch(u -> u.userId != excludeUserId && u.username.equalsIgnoreCase(username.trim()));
    }

    private IllegalStateException jdbcWriteError(String operation, SQLException sqlEx) {
        logSqlError(operation, sqlEx);
        return new IllegalStateException("Database write failed during " + operation + ": " + sqlEx.getMessage(), sqlEx);
    }

    public User saveUser(User u, String rawPasswordIfNewOrChanged) {
        if (rawPasswordIfNewOrChanged != null && !rawPasswordIfNewOrChanged.isEmpty()) {
            u.passwordHash = SecurityUtil.hashPassword(rawPasswordIfNewOrChanged);
        }
        if (u.discountType == null || u.discountType.isEmpty()) u.discountType = "Regular";
        if (u.fitnessGoal == null || u.fitnessGoal.isEmpty()) u.fitnessGoal = "Bulk";
        if (u.userId == 0) {
            int assignedId = nextUserId++;
            u.userId = assignedId;
            if (u.dateRegistered == null) u.dateRegistered = LocalDate.now();
            if (jdbcAvailable) {
                try (Connection conn = openConnection();
                     PreparedStatement ps = conn.prepareStatement(
                             "INSERT INTO User (user_id, username, password_hash, role, first_name, last_name, " +
                             "contact_no, birthdate, gender, address, emergency_contact_name, emergency_contact_no, " +
                             "fitness_level, discount_type, discount_id_no, fitness_goal, date_registered) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)")) {
                    GymsyncJdbcSchema.bindUserInsert(ps, u);
                    ps.executeUpdate();
                } catch (SQLException sqlEx) {
                    u.userId = 0;
                    throw jdbcWriteError("saveUser(insert)", sqlEx);
                }
            }
            users.add(u);
        } else {
            if (jdbcAvailable) {
                try (Connection conn = openConnection();
                     PreparedStatement ps = conn.prepareStatement(
                             "UPDATE User SET username=?, password_hash=?, role=?, first_name=?, last_name=?, " +
                             "contact_no=?, birthdate=?, gender=?, address=?, emergency_contact_name=?, " +
                             "emergency_contact_no=?, fitness_level=?, discount_type=?, discount_id_no=?, fitness_goal=? WHERE user_id=?")) {
                    ps.setString(1, u.username);
                    ps.setString(2, u.passwordHash);
                    ps.setString(3, u.role);
                    ps.setString(4, u.firstName);
                    ps.setString(5, u.lastName);
                    ps.setString(6, u.contactNo);
                    ps.setString(7, u.birthdate != null ? u.birthdate.toString() : null);
                    ps.setString(8, u.gender);
                    ps.setString(9, u.address);
                    ps.setString(10, u.emergencyContactName);
                    ps.setString(11, u.emergencyContactNo);
                    ps.setString(12, u.fitnessLevel);
                    ps.setString(13, u.discountType);
                    ps.setString(14, u.discountIdNo);
                    ps.setString(15, u.fitnessGoal);
                    ps.setInt(16, u.userId);
                    if (ps.executeUpdate() != 1) throw new SQLException("Record no longer exists");
                } catch (SQLException sqlEx) {
                    throw jdbcWriteError("saveUser(update)", sqlEx);
                }
            }
            for (int i = 0; i < users.size(); i++) {
                if (users.get(i).userId == u.userId) {
                    users.set(i, u);
                    break;
                }
            }
            String fullName = u.getFullName();
            for (MemberCheckIn ci : memberCheckIns) {
                if (ci.userId == u.userId) {
                    ci.memberName = fullName;
                    for (StationReservation sr : ci.reservations) {
                        if (sr.userId == u.userId) {
                            sr.memberName = fullName;
                        }
                    }
                }
            }
        }
        if (isLocalDiskBacked()) {
            saveToLocalStore();
        }
        return u;
    }

    /**
     * Atomically registers a new member, issues their initial membership pass, and optionally
     * marks a walk-in visit as upgraded within a single JDBC transaction.
     */
    public Membership registerMemberWithPass(User u, String rawPassword, LocalDate startDate,
                                             LocalDate endDate, Integer upgradeWalkInId) {
        if (rawPassword != null && !rawPassword.isEmpty()) {
            u.passwordHash = SecurityUtil.hashPassword(rawPassword);
        }
        if (u.discountType == null || u.discountType.isEmpty()) u.discountType = "Regular";
        if (u.fitnessGoal == null || u.fitnessGoal.isEmpty()) u.fitnessGoal = "Bulk";
        WalkInVisit walkInTarget = null;
        if (upgradeWalkInId != null) {
            walkInTarget = getWalkInById(upgradeWalkInId);
            if (walkInTarget == null) {
                throw new IllegalArgumentException("Walk-in guest #" + upgradeWalkInId + " not found.");
            }
            if (walkInTarget.isUpgraded()) {
                throw new IllegalArgumentException("Walk-in guest #" + upgradeWalkInId + " has already been upgraded.");
            }
        }

        u.userId = nextUserId++;
        if (u.dateRegistered == null) u.dateRegistered = LocalDate.now();
        Membership m = new Membership();
        m.membershipId = nextMembershipId++;
        m.userId = u.userId;
        m.discountType = u.discountType;
        m.discountIdNo = u.discountIdNo;
        m.feePaid = RateTier.forRecord(u.discountType).monthly;
        m.startDate = startDate;
        m.endDate = endDate;

        if (jdbcAvailable) {
            try (Connection conn = openConnection()) {
                boolean prevAutoCommit = conn.getAutoCommit();
                conn.setAutoCommit(false);
                try {
                    try (PreparedStatement psUser = conn.prepareStatement(
                            "INSERT INTO User (user_id, username, password_hash, role, first_name, last_name, " +
                            "contact_no, birthdate, gender, address, emergency_contact_name, emergency_contact_no, " +
                            "fitness_level, discount_type, discount_id_no, fitness_goal, date_registered) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)")) {
                        GymsyncJdbcSchema.bindUserInsert(psUser, u);
                        psUser.executeUpdate();
                    }
                    try (PreparedStatement psMem = conn.prepareStatement(
                            "INSERT INTO Membership (membership_id, user_id, discount_type, discount_id_no, fee_paid, start_date, end_date) VALUES (?,?,?,?,?,?,?)")) {
                        psMem.setInt(1, m.membershipId);
                        psMem.setInt(2, m.userId);
                        psMem.setString(3, m.discountType);
                        psMem.setString(4, m.discountIdNo);
                        psMem.setDouble(5, m.feePaid);
                        psMem.setString(6, m.startDate.toString());
                        psMem.setString(7, m.endDate.toString());
                        psMem.executeUpdate();
                    }
                    if (walkInTarget != null) {
                        try (PreparedStatement psWalk = conn.prepareStatement(
                                "UPDATE WalkInVisit SET upgraded_user_id=? WHERE walkin_id=?")) {
                            psWalk.setInt(1, u.userId);
                            psWalk.setInt(2, walkInTarget.walkinId);
                            psWalk.executeUpdate();
                        }
                    }
                    conn.commit();
                } catch (SQLException sqlEx) {
                    try {
                        conn.rollback();
                    } catch (SQLException rollbackEx) {
                        sqlEx.addSuppressed(rollbackEx);
                    }
                    u.userId = 0;
                    throw jdbcWriteError("registerMemberWithPass", sqlEx);
                } finally {
                    conn.setAutoCommit(prevAutoCommit);
                }
            } catch (SQLException sqlEx) {
                u.userId = 0;
                throw jdbcWriteError("registerMemberWithPass", sqlEx);
            }
        }

        users.add(u);
        memberships.add(m);
        if (walkInTarget != null) {
            walkInTarget.upgradedUserId = u.userId;
        }
        if (isLocalDiskBacked()) {
            saveToLocalStore();
        }
        return m;
    }

    public void deleteUser(int userId) {
        if (jdbcAvailable) {
            try (Connection conn = openConnection();
                 PreparedStatement ps = conn.prepareStatement("DELETE FROM User WHERE user_id=?")) {
                ps.setInt(1, userId);
                ps.executeUpdate();
            } catch (SQLException sqlEx) {
                throw jdbcWriteError("deleteUser", sqlEx);
            }
        }
        users.removeIf(u -> u.userId == userId);
        memberships.removeIf(m -> m.userId == userId);
        workoutPlans.removeIf(wp -> wp.userId == userId);
        memberCheckIns.removeIf(ci -> ci.userId == userId);
        for (WalkInVisit w : walkIns) {
            if (w.upgradedUserId != null && w.upgradedUserId == userId) {
                w.upgradedUserId = null;
            }
        }
        if (isLocalDiskBacked()) {
            saveToLocalStore();
        }
    }

    synchronized Membership renew(int userId, LocalDate today, String expectedRevision) {
        var member = users.stream().filter(u -> u.userId == userId && "Member".equalsIgnoreCase(u.role))
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Member not found."));
        var renewal = Renewal.preview(member, getLatestMembership(userId), today);
        if (expectedRevision != null && !expectedRevision.equals(renewal.revision())) {
            throw new ConcurrentModificationException("Pass changed. Refresh and review the new renewal dates.");
        }
        Membership m = new Membership();
        m.membershipId = nextMembershipId++;
        m.userId = userId;
        m.discountType = renewal.tier().id;
        m.discountIdNo = Objects.toString(member.discountIdNo, "");
        m.feePaid = renewal.tier().monthly;
        m.startDate = renewal.start();
        m.endDate = renewal.end();
        if (jdbcAvailable) {
            try (Connection conn = openConnection();
                 PreparedStatement ps = conn.prepareStatement(
                         "INSERT INTO Membership (membership_id, user_id, discount_type, discount_id_no, fee_paid, start_date, end_date) VALUES (?,?,?,?,?,?,?)")) {
                ps.setInt(1, m.membershipId);
                ps.setInt(2, m.userId);
                ps.setString(3, m.discountType);
                ps.setString(4, m.discountIdNo);
                ps.setDouble(5, m.feePaid);
                ps.setString(6, m.startDate.toString());
                ps.setString(7, m.endDate.toString());
                ps.executeUpdate();
            } catch (SQLException sqlEx) {
                throw jdbcWriteError("renew", sqlEx);
            }
        }
        memberships.add(m);
        if (isLocalDiskBacked()) {
            saveToLocalStore();
        }
        return m;
    }

    public boolean exerciseNameExists(String name, int excludeExerciseId) {
        if (name == null) return false;
        String trimmed = name.trim();
        return exercises.stream().anyMatch(e -> e.exerciseId != excludeExerciseId && e.name.equalsIgnoreCase(trimmed));
    }

    public void saveExercise(Exercise ex) {
        if (ex.exerciseId == 0) {
            ex.exerciseId = nextExerciseId++;
            if (jdbcAvailable) {
                try (Connection conn = openConnection();
                     PreparedStatement ps = conn.prepareStatement(
                             "INSERT INTO Exercise (exercise_id, name, muscle_group, difficulty, equipment, description) VALUES (?,?,?,?,?,?)")) {
                    ps.setInt(1, ex.exerciseId);
                    ps.setString(2, ex.name);
                    ps.setString(3, ex.muscleGroup);
                    ps.setString(4, ex.difficulty);
                    ps.setString(5, ex.equipment);
                    ps.setString(6, ex.description);
                    ps.executeUpdate();
                } catch (SQLException sqlEx) {
                    ex.exerciseId = 0;
                    throw jdbcWriteError("saveExercise(insert)", sqlEx);
                }
            }
            exercises.add(ex);
        } else {
            if (jdbcAvailable) {
                try (Connection conn = openConnection();
                     PreparedStatement ps = conn.prepareStatement(
                             "UPDATE Exercise SET name=?, muscle_group=?, difficulty=?, equipment=?, description=? WHERE exercise_id=?")) {
                    ps.setString(1, ex.name);
                    ps.setString(2, ex.muscleGroup);
                    ps.setString(3, ex.difficulty);
                    ps.setString(4, ex.equipment);
                    ps.setString(5, ex.description);
                    ps.setInt(6, ex.exerciseId);
                    if (ps.executeUpdate() != 1) throw new SQLException("Record no longer exists");
                } catch (SQLException sqlEx) {
                    throw jdbcWriteError("saveExercise(update)", sqlEx);
                }
            }
            for (int i = 0; i < exercises.size(); i++) {
                if (exercises.get(i).exerciseId == ex.exerciseId) {
                    exercises.set(i, ex);
                    break;
                }
            }
            for (WorkoutPlan wp : workoutPlans) {
                for (WorkoutPlanExercise wpe : wp.exercises) {
                    if (wpe.exerciseId == ex.exerciseId) {
                        wpe.exerciseName = ex.name;
                        wpe.muscleGroup = ex.muscleGroup;
                        wpe.equipment = ex.equipment;
                    }
                }
            }
            String nextStation = CheckInPlanner.stationLabel(ex.equipment);
            String nextPrimary = ex.getPrimaryMuscles();
            String nextSecondary = ex.getSecondaryMuscles();
            for (MemberCheckIn ci : memberCheckIns) {
                for (StationReservation sr : ci.reservations) {
                    if (sr.exerciseId == ex.exerciseId) {
                        sr.exerciseName = ex.name;
                        sr.stationName = nextStation;
                        sr.muscleGroup = ex.muscleGroup;
                        sr.primaryMuscles = nextPrimary;
                        sr.secondaryMuscles = nextSecondary;
                    }
                }
            }
        }
        if (isLocalDiskBacked()) {
            saveToLocalStore();
        }
    }

    public boolean isExerciseUsedInPlans(int exerciseId) {
        return workoutPlans.stream()
                .flatMap(wp -> wp.exercises.stream())
                .anyMatch(wpe -> wpe.exerciseId == exerciseId);
    }

    public void deleteExercise(int exerciseId) {
        if (isExerciseUsedInPlans(exerciseId)) {
            return;
        }
        if (jdbcAvailable) {
            try (Connection conn = openConnection();
                 PreparedStatement ps = conn.prepareStatement("DELETE FROM Exercise WHERE exercise_id=?")) {
                ps.setInt(1, exerciseId);
                ps.executeUpdate();
            } catch (SQLException sqlEx) {
                throw jdbcWriteError("deleteExercise", sqlEx);
            }
        }
        exercises.removeIf(e -> e.exerciseId == exerciseId);
        if (isLocalDiskBacked()) {
            saveToLocalStore();
        }
    }

    public List<WorkoutPlan> getAllWorkoutPlans() {
        return new ArrayList<>(workoutPlans);
    }

    public List<WorkoutPlan> getWorkoutPlansByUser(int userId) {
        return workoutPlans.stream()
                .filter(wp -> wp.userId == userId)
                .sorted(Comparator.comparingInt((WorkoutPlan wp) -> wp.workoutPlanId).reversed())
                .collect(Collectors.toList());
    }

    private void assignPlanIds(WorkoutPlan plan) {
        plan.workoutPlanId = nextPlanId++;
        if (plan.dateCreated == null) plan.dateCreated = LocalDate.now();
        for (WorkoutPlanExercise wpe : plan.exercises) {
            wpe.id = nextPlanExId++;
            wpe.workoutPlanId = plan.workoutPlanId;
        }
    }

    private void persistWorkout(WorkoutPlan plan, MemberCheckIn visit) {
        if (!jdbcAvailable) return;
        try (Connection conn = openConnection()) {
            VisitWrites.save(conn, plan, visit);
        } catch (SQLException failure) {
            if (plan != null) plan.workoutPlanId = 0;
            throw jdbcWriteError(visit == null ? "saveWorkoutPlan" : "checkInMemberAndReserveStations", failure);
        }
    }

    public void saveWorkoutPlan(WorkoutPlan plan) {
        assignPlanIds(plan);
        persistWorkout(plan, null);
        workoutPlans.add(0, plan);
        if (isLocalDiskBacked()) saveToLocalStore();
    }

    public void deleteWorkoutPlan(int workoutPlanId) {
        if (jdbcAvailable) {
            try (Connection conn = openConnection()) {
                boolean prevAutoCommit = conn.getAutoCommit();
                conn.setAutoCommit(false);
                try {
                    try (PreparedStatement psChild = conn.prepareStatement(
                            "DELETE FROM WorkoutPlanExercise WHERE workout_plan_id=?")) {
                        psChild.setInt(1, workoutPlanId);
                        psChild.executeUpdate();
                    }
                    try (PreparedStatement psParent = conn.prepareStatement(
                            "DELETE FROM WorkoutPlan WHERE workout_plan_id=?")) {
                        psParent.setInt(1, workoutPlanId);
                        psParent.executeUpdate();
                    }
                    conn.commit();
                } catch (SQLException sqlEx) {
                    try {
                        conn.rollback();
                    } catch (SQLException rollbackEx) {
                        sqlEx.addSuppressed(rollbackEx);
                    }
                    throw jdbcWriteError("deleteWorkoutPlan", sqlEx);
                } finally {
                    conn.setAutoCommit(prevAutoCommit);
                }
            } catch (SQLException sqlEx) {
                throw jdbcWriteError("deleteWorkoutPlan", sqlEx);
            }
        }
        workoutPlans.removeIf(wp -> wp.workoutPlanId == workoutPlanId);
        if (isLocalDiskBacked()) {
            saveToLocalStore();
        }
    }

    public List<WalkInVisit> getWalkIns() {
        return walkIns.stream()
                .sorted(Comparator.comparing((WalkInVisit w) -> w.visitDate, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(Comparator.comparingInt((WalkInVisit w) -> w.walkinId).reversed()))
                .collect(Collectors.toList());
    }

    public WalkInVisit getWalkInById(int walkinId) {
        return walkIns.stream().filter(w -> w.walkinId == walkinId).findFirst().orElse(null);
    }

    public WalkInVisit addWalkIn(String fullName, String contactNo, double feePaid, String notes) {
        return addWalkIn(fullName, contactNo, "Regular", "", feePaid, notes);
    }

    public WalkInVisit addWalkIn(String fullName, String contactNo, String discountType,
                                 String discountIdNo, double feePaid, String notes) {
        WalkInVisit w = new WalkInVisit();
        w.walkinId = nextWalkInId++;
        w.fullName = fullName != null ? fullName.trim() : "";
        w.contactNo = contactNo != null ? contactNo.trim() : "";
        w.discountType = (discountType != null && !discountType.isEmpty()) ? discountType : "Regular";
        w.discountIdNo = discountIdNo != null ? discountIdNo.trim() : "";
        w.feePaid = Math.round(feePaid * 100.0) / 100.0;
        w.visitDate = LocalDate.now();
        w.timeIn = LocalTime.now().format(WALKIN_TIME_FMT);
        w.timeOut = null;
        w.notes = notes != null ? notes.trim() : "";
        w.upgradedUserId = null;
        if (jdbcAvailable) {
            try (Connection conn = openConnection();
                 PreparedStatement ps = conn.prepareStatement(
                         "INSERT INTO WalkInVisit (walkin_id, full_name, contact_no, discount_type, discount_id_no, fee_paid, visit_date, time_in, time_out, notes, upgraded_user_id) VALUES (?,?,?,?,?,?,?,?,?,?,?)")) {
                ps.setInt(1, w.walkinId);
                ps.setString(2, w.fullName);
                ps.setString(3, w.contactNo);
                ps.setString(4, w.discountType);
                ps.setString(5, w.discountIdNo);
                ps.setDouble(6, w.feePaid);
                ps.setString(7, w.visitDate.toString());
                ps.setString(8, w.timeIn);
                ps.setString(9, null);
                ps.setString(10, w.notes);
                ps.setNull(11, Types.INTEGER);
                ps.executeUpdate();
            } catch (SQLException sqlEx) {
                throw jdbcWriteError("addWalkIn", sqlEx);
            }
        }
        walkIns.add(0, w);
        if (isLocalDiskBacked()) {
            saveToLocalStore();
        }
        return w;
    }

    public WalkInVisit checkOutWalkIn(int walkinId) {
        WalkInVisit w = getWalkInById(walkinId);
        if (w == null) return null;
        if (w.isCheckedIn()) {
            String outTime = LocalTime.now().format(WALKIN_TIME_FMT);
            if (jdbcAvailable) {
                try (Connection conn = openConnection();
                     PreparedStatement ps = conn.prepareStatement(
                             "UPDATE WalkInVisit SET time_out=? WHERE walkin_id=?")) {
                    ps.setString(1, outTime);
                    ps.setInt(2, walkinId);
                    ps.executeUpdate();
                } catch (SQLException sqlEx) {
                    throw jdbcWriteError("checkOutWalkIn", sqlEx);
                }
            }
            w.timeOut = outTime;
            if (isLocalDiskBacked()) {
                saveToLocalStore();
            }
        }
        return w;
    }

    public WalkInVisit markWalkInUpgraded(int walkinId, int userId) {
        WalkInVisit w = getWalkInById(walkinId);
        if (w == null) return null;
        if (jdbcAvailable) {
            try (Connection conn = openConnection();
                 PreparedStatement ps = conn.prepareStatement(
                         "UPDATE WalkInVisit SET upgraded_user_id=? WHERE walkin_id=?")) {
                ps.setInt(1, userId);
                ps.setInt(2, walkinId);
                ps.executeUpdate();
            } catch (SQLException sqlEx) {
                throw jdbcWriteError("markWalkInUpgraded", sqlEx);
            }
        }
        w.upgradedUserId = userId;
        if (isLocalDiskBacked()) {
            saveToLocalStore();
        }
        return w;
    }

    public void deleteWalkIn(int walkinId) {
        if (jdbcAvailable) {
            try (Connection conn = openConnection();
                 PreparedStatement ps = conn.prepareStatement("DELETE FROM WalkInVisit WHERE walkin_id=?")) {
                ps.setInt(1, walkinId);
                ps.executeUpdate();
            } catch (SQLException sqlEx) {
                throw jdbcWriteError("deleteWalkIn", sqlEx);
            }
        }
        walkIns.removeIf(w -> w.walkinId == walkinId);
        if (isLocalDiskBacked()) {
            saveToLocalStore();
        }
    }

    public List<MemberCheckIn> getMemberCheckIns() {
        return memberCheckIns.stream()
                .sorted(Comparator.comparing((MemberCheckIn c) -> c.visitDate, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(Comparator.comparingInt((MemberCheckIn c) -> c.checkinId).reversed()))
                .collect(Collectors.toList());
    }

    public MemberCheckIn getMemberCheckInById(int checkinId) {
        return memberCheckIns.stream().filter(c -> c.checkinId == checkinId).findFirst().orElse(null);
    }

    public List<StationReservation> getActiveFloorReservations(LocalDate date) {
        List<StationReservation> active = new ArrayList<>();
        for (MemberCheckIn ci : memberCheckIns) {
            if (date.equals(ci.visitDate) && ci.isCheckedIn()) {
                active.addAll(ci.reservations);
            }
        }
        return active;
    }

    public MemberCheckIn checkInMemberAndReserveStations(int userId) {
        return checkInMemberAndReserveStations(userId, null);
    }

    public MemberCheckIn checkInMemberAndReserveStations(int userId, String preferredSplitDay) {
        return checkIn(userId, preferredSplitDay).visit();
    }

    record CheckInResult(MemberCheckIn visit, boolean alreadyCheckedIn) {}

    synchronized CheckInResult checkIn(int userId, String preferredSplitDay) {
        User member = users.stream()
                .filter(u -> u.userId == userId && "Member".equalsIgnoreCase(u.role))
                .findFirst()
                .orElse(null);
        if (member == null) {
            throw new IllegalArgumentException("Member #" + userId + " not found.");
        }
        LocalDate today = LocalDate.now();
        Membership latest = getLatestMembership(userId);
        if (latest == null || !"Active".equalsIgnoreCase(latest.getComputedStatus(today))) {
            throw new IllegalArgumentException(member.getFullName() + "'s membership is expired. Please renew before check-in.");
        }
        for (MemberCheckIn existing : memberCheckIns) {
            if (existing.userId == userId && today.equals(existing.visitDate) && existing.isCheckedIn()) {
                return new CheckInResult(existing, true);
            }
        }
        LocalTime now = LocalTime.now();
        var visit = buildAndStoreMemberCheckIn(member, today, now.toSecondOfDay() / 60, true, preferredSplitDay);
        return new CheckInResult(visit, false);
    }

    MemberCheckIn buildAndStoreMemberCheckIn(User member, LocalDate date, int startMin,
                                             boolean persistStore, String preferredSplitDay) {
        List<WorkoutPlan> plans = getWorkoutPlansByUser(member.userId);
        WorkoutPlan plan = plans.isEmpty() ? null : plans.get(0);
        boolean generated = plan == null || plan.exercises.isEmpty();
        if (generated) {
            String goal = (member.fitnessGoal != null && !member.fitnessGoal.isEmpty()) ? member.fitnessGoal : "Bulk";
            String level = (member.fitnessLevel != null && !member.fitnessLevel.isEmpty()) ? member.fitnessLevel : "Beginner";
            plan = WorkoutPlanner.generateRuleBasedPlan(member.userId, goal, level, 3, "Full Gym", true, exercises);
        }
        var visit = CheckInPlanner.schedule(this, member, plan, date, startMin, preferredSplitDay);
        if (generated) assignPlanIds(plan);
        visit.workoutPlanId = plan.workoutPlanId;
        visit.checkinId = nextCheckInId++;
        for (var slot : visit.reservations) {
            slot.checkinId = visit.checkinId;
            slot.reservationId = nextReservationId++;
        }
        if (persistStore) persistWorkout(generated ? plan : null, visit);
        if (generated) workoutPlans.add(0, plan);
        memberCheckIns.add(0, visit);
        if (persistStore && isLocalDiskBacked()) saveToLocalStore();
        return visit;
    }

    public MemberCheckIn checkOutMember(int checkinId) {
        MemberCheckIn ci = getMemberCheckInById(checkinId);
        if (ci == null) return null;
        if (ci.isCheckedIn()) {
            String outTime = LocalTime.now().format(WALKIN_TIME_FMT);
            int nowMin = LocalTime.now().getHour() * 60 + LocalTime.now().getMinute();
            if (jdbcAvailable) {
                try (Connection conn = openConnection()) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE MemberCheckIn SET time_out=? WHERE checkin_id=?")) {
                        ps.setString(1, outTime);
                        ps.setInt(2, checkinId);
                        ps.executeUpdate();
                    }
                    try (PreparedStatement ps2 = conn.prepareStatement(
                            "UPDATE StationReservation SET end_minute=CASE WHEN start_minute > ? THEN start_minute ELSE ? END WHERE checkin_id=? AND end_minute > ?")) {
                        ps2.setInt(1, nowMin);
                        ps2.setInt(2, nowMin);
                        ps2.setInt(3, checkinId);
                        ps2.setInt(4, nowMin);
                        ps2.executeUpdate();
                    }
                } catch (SQLException sqlEx) {
                    throw jdbcWriteError("checkOutMember", sqlEx);
                }
            }
            ci.timeOut = outTime;
            for (StationReservation sr : ci.reservations) {
                if (sr.endMinute > nowMin) {
                    sr.endMinute = Math.max(sr.startMinute, nowMin);
                }
            }
            if (isLocalDiskBacked()) {
                saveToLocalStore();
            }
        }
        return ci;
    }
}
