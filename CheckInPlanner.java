import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;

final class CheckInPlanner {
    private CheckInPlanner() {}

    private static int countStationOverlaps(List<StationReservation> active, String station, int start, int end) {
        int count = 0;
        for (StationReservation sr : active) {
            if (sr.stationName != null && sr.stationName.equalsIgnoreCase(station)
                    && sr.startMinute < end && sr.endMinute > start) {
                count++;
            }
        }
        return count;
    }

    static String stationLabel(String equipment) {
        if (equipment == null || equipment.trim().isEmpty()) return "Open Floor";
        return equipment.replace("Machine: ", "").trim();
    }

    private static Map.Entry<String, List<WorkoutPlanExercise>> selectDay(
            DataRepository repo, User member, WorkoutPlan plan,
            LocalDate date, String preferredSplitDay) {
        LinkedHashMap<String, List<WorkoutPlanExercise>> byDay = new LinkedHashMap<>();
        for (WorkoutPlanExercise item : plan.exercises) {
            String d = (item.dayOfWeek != null && !item.dayOfWeek.isEmpty()) ? item.dayOfWeek : "Monday";
            byDay.computeIfAbsent(d, k -> new ArrayList<>()).add(item);
        }
        List<String> dayKeys = new ArrayList<>(byDay.keySet());
        if (dayKeys.isEmpty()) throw new IllegalArgumentException("No exercises available for check-in.");
        if (preferredSplitDay != null && !preferredSplitDay.isBlank()) {
            for (String day : dayKeys) {
                if (day.equalsIgnoreCase(preferredSplitDay.trim())) return Map.entry(day, byDay.get(day));
            }
            throw new IllegalArgumentException(member.getFullName() + "'s current plan only schedules: "
                    + String.join(", ", dayKeys) + ".");
        }
        for (String day : dayKeys) {
            if (day.equalsIgnoreCase(date.getDayOfWeek().name())) return Map.entry(day, byDay.get(day));
        }
        long previous = repo.memberCheckIns.stream().filter(c -> c.userId == member.userId).count();
        String day = dayKeys.get((int) (previous % dayKeys.size()));
        return Map.entry(day, byDay.get(day));
    }

    static MemberCheckIn schedule(DataRepository repo, User member,
            WorkoutPlan plan, LocalDate date, int startMin, String preferredSplitDay) {
        var split = selectDay(repo, member, plan, date, preferredSplitDay);
        List<WorkoutPlanExercise> remaining = new ArrayList<>(split.getValue());
        List<StationReservation> activeFloor = repo.getActiveFloorReservations(date);

        MemberCheckIn ci = new MemberCheckIn();
        ci.userId = member.userId;
        ci.memberName = member.getFullName();
        ci.visitDate = date;
        ci.timeIn = LocalTime.MIN.plusMinutes(startMin)
                .format(DataRepository.WALKIN_TIME_FMT);
        ci.timeOut = null;
        ci.workoutPlanId = plan.workoutPlanId;
        ci.planGoal = plan.goal;
        ci.splitDayLabel = split.getKey();

        final int slotLen = 12;
        int curMin = startMin;
        int slotOrder = 1;
        while (!remaining.isEmpty()) {
            int chosenIdx = -1;
            for (int i = 0; i < remaining.size(); i++) {
                WorkoutPlanExercise cand = remaining.get(i);
                String stLabel = stationLabel(cand.equipment);
                int cap = Exercise.isMachineEquipment(cand.equipment) ? 1 : 4;
                if (countStationOverlaps(activeFloor, stLabel, curMin, curMin + slotLen) < cap) {
                    chosenIdx = i;
                    break;
                }
            }
            if (chosenIdx < 0) {
                int nextFreeMin = curMin + slotLen;
                for (WorkoutPlanExercise cand : remaining) {
                    String stLabel = stationLabel(cand.equipment);
                    for (StationReservation sr : activeFloor) {
                        if (sr.stationName != null && sr.stationName.equalsIgnoreCase(stLabel) && sr.endMinute > curMin) {
                            nextFreeMin = Math.min(nextFreeMin, sr.endMinute);
                        }
                    }
                }
                curMin = Math.max(curMin + 1, nextFreeMin);
                continue;
            }

            WorkoutPlanExercise picked = remaining.remove(chosenIdx);
            Exercise fullEx = repo.getExerciseById(picked.exerciseId);
            StationReservation sr = new StationReservation();
            sr.userId = member.userId;
            sr.memberName = member.getFullName();
            sr.exerciseId = picked.exerciseId;
            sr.exerciseName = picked.exerciseName;
            sr.stationName = stationLabel(picked.equipment);
            sr.muscleGroup = picked.muscleGroup;
            sr.primaryMuscles = fullEx != null ? fullEx.getPrimaryMuscles() : picked.muscleGroup;
            sr.secondaryMuscles = fullEx != null ? fullEx.getSecondaryMuscles() : "";
            sr.sets = picked.sets;
            sr.reps = picked.reps;
            sr.visitDate = date;
            sr.startMinute = curMin;
            sr.endMinute = curMin + slotLen;
            sr.slotOrder = slotOrder++;
            sr.rotated = chosenIdx > 0;
            ci.reservations.add(sr);
            curMin = sr.endMinute;
        }

        return ci;
    }
}
