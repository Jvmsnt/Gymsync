import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.time.LocalDate;
import java.util.*;

/**
 * Zero-config binary snapshot persistence (gymsync.dat) for gymsyncapp.DataRepository.
 */
final class GymsyncLocalStore {
    private static final String STORE_MAGIC = "GYMSYNC_STORE_V1";
    private static final int STORE_VERSION = 1;

    private GymsyncLocalStore() {}

    private static void writeStr(DataOutputStream out, String val) throws IOException {
        if (val == null) {
            out.writeInt(-1);
            return;
        }
        byte[] bytes = val.getBytes(StandardCharsets.UTF_8);
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    private static String readStr(DataInputStream in) throws IOException {
        int len = in.readInt();
        if (len < 0) return null;
        if (len > 16 * 1024 * 1024) {
            throw new IOException("Corrupt string length in local store: " + len);
        }
        byte[] bytes = in.readNBytes(len);
        if (bytes.length != len) {
            throw new EOFException("Unexpected end of local store file");
        }
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static void writeDate(DataOutputStream out, LocalDate d) throws IOException {
        writeStr(out, d != null ? d.toString() : null);
    }

    private static LocalDate readDate(DataInputStream in) throws IOException {
        String raw = readStr(in);
        return (raw == null || raw.isEmpty()) ? null : LocalDate.parse(raw);
    }

    static FileChannel lock(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        Path lockFile = file.resolveSibling(file.getFileName() + ".lock");
        FileChannel channel = FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        try {
            if (channel.tryLock() != null) return channel;
        } catch (OverlappingFileLockException busy) {
            // A second repository in this JVM already owns the lock.
        } catch (IOException failure) {
            channel.close();
            throw failure;
        }
        channel.close();
        throw new IOException("Another GymSync instance is using " + file);
    }

    static void save(Path localStorePath, gymsyncapp.DataRepository repo) throws IOException {
        Path tmp = Files.createTempFile(localStorePath.getParent(), ".gymsync-", ".tmp");
        try {
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(tmp)))) {
                writeStr(out, STORE_MAGIC);
                out.writeInt(STORE_VERSION);

                out.writeInt(repo.users.size());
                for (gymsyncapp.User u : repo.users) {
                    out.writeInt(u.userId);
                    writeStr(out, u.username);
                    writeStr(out, u.passwordHash);
                    writeStr(out, u.role);
                    writeStr(out, u.firstName);
                    writeStr(out, u.lastName);
                    writeStr(out, u.contactNo);
                    writeDate(out, u.birthdate);
                    writeStr(out, u.gender);
                    writeStr(out, u.address);
                    writeStr(out, u.emergencyContactName);
                    writeStr(out, u.emergencyContactNo);
                    writeStr(out, u.fitnessLevel);
                    writeStr(out, u.discountType);
                    writeStr(out, u.discountIdNo);
                    writeStr(out, u.fitnessGoal);
                    writeDate(out, u.dateRegistered);
                }

                out.writeInt(repo.memberships.size());
                for (gymsyncapp.Membership m : repo.memberships) {
                    out.writeInt(m.membershipId);
                    out.writeInt(m.userId);
                    writeStr(out, m.discountType);
                    writeStr(out, m.discountIdNo);
                    out.writeDouble(m.feePaid);
                    writeDate(out, m.startDate);
                    writeDate(out, m.endDate);
                }

                out.writeInt(repo.exercises.size());
                for (gymsyncapp.Exercise ex : repo.exercises) {
                    out.writeInt(ex.exerciseId);
                    writeStr(out, ex.name);
                    writeStr(out, ex.muscleGroup);
                    writeStr(out, ex.difficulty);
                    writeStr(out, ex.equipment);
                    writeStr(out, ex.description);
                    writeStr(out, ex.customGifOrImagePath);
                }

                out.writeInt(repo.workoutPlans.size());
                for (gymsyncapp.WorkoutPlan wp : repo.workoutPlans) {
                    out.writeInt(wp.workoutPlanId);
                    out.writeInt(wp.userId);
                    writeStr(out, wp.planType);
                    writeStr(out, wp.goal);
                    writeDate(out, wp.dateCreated);
                    out.writeInt(wp.exercises.size());
                    for (gymsyncapp.WorkoutPlanExercise wpe : wp.exercises) {
                        out.writeInt(wpe.id);
                        out.writeInt(wpe.workoutPlanId);
                        out.writeInt(wpe.exerciseId);
                        writeStr(out, wpe.exerciseName);
                        writeStr(out, wpe.muscleGroup);
                        writeStr(out, wpe.equipment);
                        writeStr(out, wpe.dayOfWeek);
                        out.writeInt(wpe.sets);
                        writeStr(out, wpe.reps);
                    }
                }

                out.writeInt(repo.walkIns.size());
                for (gymsyncapp.WalkInVisit w : repo.walkIns) {
                    out.writeInt(w.walkinId);
                    writeStr(out, w.fullName);
                    writeStr(out, w.contactNo);
                    writeStr(out, w.discountType);
                    writeStr(out, w.discountIdNo);
                    out.writeDouble(w.feePaid);
                    writeDate(out, w.visitDate);
                    writeStr(out, w.timeIn);
                    writeStr(out, w.timeOut);
                    writeStr(out, w.notes);
                    out.writeInt(w.upgradedUserId != null ? w.upgradedUserId : -1);
                }

                out.writeInt(repo.memberCheckIns.size());
                for (gymsyncapp.MemberCheckIn ci : repo.memberCheckIns) {
                    out.writeInt(ci.checkinId);
                    out.writeInt(ci.userId);
                    writeStr(out, ci.memberName);
                    writeDate(out, ci.visitDate);
                    writeStr(out, ci.timeIn);
                    writeStr(out, ci.timeOut);
                    out.writeInt(ci.workoutPlanId);
                    writeStr(out, ci.planGoal);
                    writeStr(out, ci.splitDayLabel);
                    out.writeInt(ci.reservations.size());
                    for (gymsyncapp.StationReservation sr : ci.reservations) {
                        out.writeInt(sr.reservationId);
                        out.writeInt(sr.checkinId);
                        out.writeInt(sr.userId);
                        writeStr(out, sr.memberName);
                        out.writeInt(sr.exerciseId);
                        writeStr(out, sr.exerciseName);
                        writeStr(out, sr.stationName);
                        writeStr(out, sr.muscleGroup);
                        writeStr(out, sr.primaryMuscles);
                        writeStr(out, sr.secondaryMuscles);
                        out.writeInt(sr.sets);
                        writeStr(out, sr.reps);
                        writeDate(out, sr.visitDate);
                        out.writeInt(sr.startMinute);
                        out.writeInt(sr.endMinute);
                        out.writeInt(sr.slotOrder);
                        out.writeBoolean(sr.rotated);
                    }
                }
            }
            Files.move(tmp, localStorePath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private static int readCount(DataInputStream in) throws IOException {
        int count = in.readInt();
        if (count < 0) throw new IOException("Invalid record count in local store");
        return count;
    }

    static void load(Path file, gymsyncapp.DataRepository repo) throws IOException {
        List<gymsyncapp.User> loadedUsers = new ArrayList<>();
        List<gymsyncapp.Membership> loadedMemberships = new ArrayList<>();
        List<gymsyncapp.Exercise> loadedExercises = new ArrayList<>();
        List<gymsyncapp.WorkoutPlan> loadedPlans = new ArrayList<>();
        List<gymsyncapp.WalkInVisit> loadedWalkIns = new ArrayList<>();
        List<gymsyncapp.MemberCheckIn> loadedCheckIns = new ArrayList<>();

        int maxUserId = 0, maxMemId = 0, maxExId = 0, maxPlanId = 0, maxPlanExId = 0;
        int maxWalkInId = 0, maxCheckInId = 0, maxResId = 0;

        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            String magic = readStr(in);
            int version = in.readInt();
            if (!STORE_MAGIC.equals(magic) || version != STORE_VERSION) {
                throw new IOException("Unsupported local store format");
            }

            int uCount = readCount(in);
            for (int i = 0; i < uCount; i++) {
                gymsyncapp.User u = new gymsyncapp.User();
                u.userId = in.readInt();
                u.username = readStr(in);
                u.passwordHash = readStr(in);
                u.role = readStr(in);
                u.firstName = readStr(in);
                u.lastName = readStr(in);
                u.contactNo = readStr(in);
                u.birthdate = readDate(in);
                u.gender = readStr(in);
                u.address = readStr(in);
                u.emergencyContactName = readStr(in);
                u.emergencyContactNo = readStr(in);
                u.fitnessLevel = readStr(in);
                u.discountType = readStr(in);
                u.discountIdNo = readStr(in);
                u.fitnessGoal = readStr(in);
                u.dateRegistered = readDate(in);
                loadedUsers.add(u);
                maxUserId = Math.max(maxUserId, u.userId);
            }

            int mCount = readCount(in);
            for (int i = 0; i < mCount; i++) {
                gymsyncapp.Membership m = new gymsyncapp.Membership();
                m.membershipId = in.readInt();
                m.userId = in.readInt();
                m.discountType = readStr(in);
                m.discountIdNo = readStr(in);
                m.feePaid = in.readDouble();
                m.startDate = readDate(in);
                m.endDate = readDate(in);
                loadedMemberships.add(m);
                maxMemId = Math.max(maxMemId, m.membershipId);
            }

            int eCount = readCount(in);
            for (int i = 0; i < eCount; i++) {
                gymsyncapp.Exercise ex = new gymsyncapp.Exercise();
                ex.exerciseId = in.readInt();
                ex.name = readStr(in);
                ex.muscleGroup = readStr(in);
                ex.difficulty = readStr(in);
                ex.equipment = readStr(in);
                ex.description = readStr(in);
                ex.customGifOrImagePath = readStr(in);
                loadedExercises.add(ex);
                maxExId = Math.max(maxExId, ex.exerciseId);
            }

            int pCount = readCount(in);
            for (int i = 0; i < pCount; i++) {
                gymsyncapp.WorkoutPlan wp = new gymsyncapp.WorkoutPlan();
                wp.workoutPlanId = in.readInt();
                wp.userId = in.readInt();
                wp.planType = readStr(in);
                wp.goal = readStr(in);
                wp.dateCreated = readDate(in);
                int peCount = readCount(in);
                for (int j = 0; j < peCount; j++) {
                    gymsyncapp.WorkoutPlanExercise wpe = new gymsyncapp.WorkoutPlanExercise();
                    wpe.id = in.readInt();
                    wpe.workoutPlanId = in.readInt();
                    wpe.exerciseId = in.readInt();
                    wpe.exerciseName = readStr(in);
                    wpe.muscleGroup = readStr(in);
                    wpe.equipment = readStr(in);
                    wpe.dayOfWeek = readStr(in);
                    wpe.sets = in.readInt();
                    wpe.reps = readStr(in);
                    wp.exercises.add(wpe);
                    maxPlanExId = Math.max(maxPlanExId, wpe.id);
                }
                loadedPlans.add(wp);
                maxPlanId = Math.max(maxPlanId, wp.workoutPlanId);
            }

            int wCount = readCount(in);
            for (int i = 0; i < wCount; i++) {
                gymsyncapp.WalkInVisit w = new gymsyncapp.WalkInVisit();
                w.walkinId = in.readInt();
                w.fullName = readStr(in);
                w.contactNo = readStr(in);
                w.discountType = readStr(in);
                w.discountIdNo = readStr(in);
                w.feePaid = in.readDouble();
                w.visitDate = readDate(in);
                w.timeIn = readStr(in);
                w.timeOut = readStr(in);
                w.notes = readStr(in);
                int upg = in.readInt();
                w.upgradedUserId = upg > 0 ? upg : null;
                loadedWalkIns.add(w);
                maxWalkInId = Math.max(maxWalkInId, w.walkinId);
            }

            int cCount = readCount(in);
            for (int i = 0; i < cCount; i++) {
                gymsyncapp.MemberCheckIn ci = new gymsyncapp.MemberCheckIn();
                ci.checkinId = in.readInt();
                ci.userId = in.readInt();
                ci.memberName = readStr(in);
                ci.visitDate = readDate(in);
                ci.timeIn = readStr(in);
                ci.timeOut = readStr(in);
                ci.workoutPlanId = in.readInt();
                ci.planGoal = readStr(in);
                ci.splitDayLabel = readStr(in);
                int rCount = readCount(in);
                for (int j = 0; j < rCount; j++) {
                    gymsyncapp.StationReservation sr = new gymsyncapp.StationReservation();
                    sr.reservationId = in.readInt();
                    sr.checkinId = in.readInt();
                    sr.userId = in.readInt();
                    sr.memberName = readStr(in);
                    sr.exerciseId = in.readInt();
                    sr.exerciseName = readStr(in);
                    sr.stationName = readStr(in);
                    sr.muscleGroup = readStr(in);
                    sr.primaryMuscles = readStr(in);
                    sr.secondaryMuscles = readStr(in);
                    sr.sets = in.readInt();
                    sr.reps = readStr(in);
                    sr.visitDate = readDate(in);
                    sr.startMinute = in.readInt();
                    sr.endMinute = in.readInt();
                    sr.slotOrder = in.readInt();
                    sr.rotated = in.readBoolean();
                    ci.reservations.add(sr);
                    maxResId = Math.max(maxResId, sr.reservationId);
                }
                loadedCheckIns.add(ci);
                maxCheckInId = Math.max(maxCheckInId, ci.checkinId);
            }
            if (in.read() != -1) throw new IOException("Unexpected data after local snapshot");
        }

        repo.users.clear();
        repo.users.addAll(loadedUsers);
        repo.memberships.clear();
        repo.memberships.addAll(loadedMemberships);
        repo.exercises.clear();
        repo.exercises.addAll(loadedExercises);
        repo.workoutPlans.clear();
        repo.workoutPlans.addAll(loadedPlans);
        repo.walkIns.clear();
        repo.walkIns.addAll(loadedWalkIns);
        repo.memberCheckIns.clear();
        repo.memberCheckIns.addAll(loadedCheckIns);

        repo.nextUserId = maxUserId + 1;
        repo.nextMembershipId = maxMemId + 1;
        repo.nextExerciseId = maxExId + 1;
        repo.nextPlanId = maxPlanId + 1;
        repo.nextPlanExId = maxPlanExId + 1;
        repo.nextWalkInId = maxWalkInId + 1;
        repo.nextCheckInId = maxCheckInId + 1;
        repo.nextReservationId = maxResId + 1;
    }
}
