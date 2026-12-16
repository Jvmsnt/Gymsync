import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

public final class WorkoutPlanner {
    private WorkoutPlanner() {}

    public static WorkoutPlan generateRuleBasedPlan(
            int userId,
            String goal,
            String fitnessLevel,
            int daysPerWeek,
            String equipmentPref,
            List<Exercise> allExercises) {
        return generateRuleBasedPlan(userId, goal, fitnessLevel, daysPerWeek, equipmentPref, true, allExercises);
    }

    public static WorkoutPlan generateRuleBasedPlan(
            int userId,
            String goal,
            String fitnessLevel,
            int daysPerWeek,
            String equipmentPref,
            boolean includeMachines,
            List<Exercise> allExercises) {

        WorkoutPlan plan = new WorkoutPlan();
        plan.userId = userId;
        plan.planType = "suggested";
        plan.goal = goal + " (" + fitnessLevel + " • " + daysPerWeek + "d/wk • " + equipmentPref + ")";
        plan.dateCreated = LocalDate.now();

        List<Exercise> pool = allExercises.stream()
                .filter(ex -> includeMachines || !ex.requiresMachine())
                .filter(ex -> matchesEquipment(ex.equipment, equipmentPref, includeMachines))
                .filter(ex -> matchesDifficulty(ex.difficulty, fitnessLevel))
                .collect(Collectors.toList());

        if (pool.isEmpty()) {
            pool = allExercises.stream()
                    .filter(ex -> includeMachines || !ex.requiresMachine())
                    .collect(Collectors.toList());
        }
        if (pool.isEmpty()) {
            pool = new ArrayList<>(allExercises);
        }

        int defaultSets;
        String defaultReps;
        String goalLower = goal != null ? goal.toLowerCase(Locale.ROOT) : "";
        boolean isBulk = goalLower.contains("bulk") || goalLower.contains("muscle") || goalLower.contains("strength");
        boolean isCutting = goalLower.contains("cut") || goalLower.contains("weight") || goalLower.contains("fat");
        if (isCutting) {
            defaultSets = 3;
            defaultReps = "12-15";
        } else if (isBulk) {
            defaultSets = 4;
            defaultReps = "6-10";
        } else {
            defaultSets = 3;
            defaultReps = "10-12";
        }

        List<Exercise> strengthPool = pool.stream()
                .filter(ex -> !"Full Body".equalsIgnoreCase(ex.muscleGroup))
                .collect(Collectors.toList());
        List<Exercise> cardioPool = pool.stream()
                .filter(ex -> "Full Body".equalsIgnoreCase(ex.muscleGroup)
                        || ex.name.toLowerCase(Locale.ROOT).contains("lunge")
                        || ex.name.toLowerCase(Locale.ROOT).contains("plank"))
                .collect(Collectors.toList());

        String[] scheduleDays = getScheduleDays(daysPerWeek);
        int userOffset = Math.abs(userId) % 5;

        for (int d = 0; d < scheduleDays.length; d++) {
            String dayName = scheduleDays[d];
            List<Exercise> daySelection;
            if (isCutting && !cardioPool.isEmpty()) {
                daySelection = selectBalancedExercisesForDay(strengthPool.isEmpty() ? pool : strengthPool, d + userOffset, 3);
                Exercise finisher = cardioPool.get((d + userOffset) % cardioPool.size());
                if (daySelection.stream().noneMatch(e -> e.exerciseId == finisher.exerciseId)) {
                    daySelection.add(finisher);
                }
            } else {
                daySelection = selectBalancedExercisesForDay(strengthPool.isEmpty() ? pool : strengthPool, d + userOffset, 4);
            }
            for (Exercise ex : daySelection) {
                WorkoutPlanExercise wpe = new WorkoutPlanExercise();
                wpe.exerciseId = ex.exerciseId;
                wpe.exerciseName = ex.name;
                wpe.muscleGroup = ex.muscleGroup;
                wpe.equipment = ex.equipment;
                wpe.dayOfWeek = dayName;
                wpe.sets = "Full Body".equalsIgnoreCase(ex.muscleGroup) ? 1 : defaultSets;
                wpe.reps = "Full Body".equalsIgnoreCase(ex.muscleGroup)
                        ? "15 min"
                        : (ex.muscleGroup.equalsIgnoreCase("Core") && ex.name.contains("Plank") ? "45 sec" : defaultReps);
                plan.exercises.add(wpe);
            }
        }
        return plan;
    }

    private static boolean matchesEquipment(String exEquip, String pref, boolean includeMachines) {
        String eq = exEquip != null ? exEquip.toLowerCase(Locale.ROOT) : "";
        boolean isMachine = Exercise.isMachineEquipment(exEquip);
        if (!includeMachines && isMachine) return false;
        if (pref.equalsIgnoreCase("Full Gym")) return true;
        if (pref.equalsIgnoreCase("Gym Machines Only")) return isMachine;
        if (pref.equalsIgnoreCase("Bodyweight")) return eq.contains("bodyweight");
        if (pref.equalsIgnoreCase("Dumbbells")) {
            return eq.contains("bodyweight") || eq.contains("dumbbell");
        }
        if (pref.equalsIgnoreCase("Machine")) {
            return isMachine || eq.contains("bodyweight");
        }
        return true;
    }

    private static boolean matchesDifficulty(String exDiff, String level) {
        if (level.equalsIgnoreCase("Beginner")) return exDiff.equalsIgnoreCase("Beginner");
        if (level.equalsIgnoreCase("Intermediate")) {
            return exDiff.equalsIgnoreCase("Beginner") || exDiff.equalsIgnoreCase("Intermediate");
        }
        return true;
    }

    private static String[] getScheduleDays(int daysPerWeek) {
        switch (daysPerWeek) {
            case 2:  return new String[]{"Tuesday", "Friday"};
            case 4:  return new String[]{"Monday", "Tuesday", "Thursday", "Friday"};
            case 5:  return new String[]{"Monday", "Tuesday", "Wednesday", "Friday", "Saturday"};
            case 3:
            default: return new String[]{"Monday", "Wednesday", "Friday"};
        }
    }

    private static List<Exercise> selectBalancedExercisesForDay(List<Exercise> pool, int dayIndex, int count) {
        List<Exercise> chosen = new ArrayList<>();
        String[][] dayTargets = {
                {"Legs", "Chest", "Back", "Core"},
                {"Back", "Shoulders", "Legs", "Arms"},
                {"Legs", "Chest", "Arms", "Core"},
                {"Full Body", "Back", "Shoulders", "Core"},
                {"Legs", "Chest", "Back", "Full Body"}
        };
        String[] targets = dayTargets[dayIndex % dayTargets.length];
        Set<Integer> usedIds = new HashSet<>();

        for (String targetGroup : targets) {
            for (Exercise ex : pool) {
                if (!usedIds.contains(ex.exerciseId) && ex.muscleGroup.equalsIgnoreCase(targetGroup)) {
                    chosen.add(ex);
                    usedIds.add(ex.exerciseId);
                    break;
                }
            }
        }
        for (Exercise ex : pool) {
            if (chosen.size() >= count) break;
            if (!usedIds.contains(ex.exerciseId)) {
                chosen.add(ex);
                usedIds.add(ex.exerciseId);
            }
        }
        return chosen;
    }
}
