import java.util.Locale;

public class Exercise {
    public int exerciseId;
    public String name;
    public String muscleGroup;
    public String difficulty;
    public String equipment;
    public String description;
    public String customGifOrImagePath;

    public static boolean isMachineEquipment(String equipment) {
        if (equipment == null) return false;
        String eq = equipment.toLowerCase(Locale.ROOT);
        return eq.contains("machine") || eq.contains("cable") || eq.contains("pulley")
                || eq.contains("sled") || eq.contains("station") || eq.contains("tower")
                || eq.contains("treadmill") || eq.contains("rower") || eq.contains("chair")
                || eq.contains("pec deck") || eq.contains("smith");
    }

    public boolean requiresMachine() {
        return isMachineEquipment(equipment);
    }

    public String getMachineBadgeText() {
        if (!requiresMachine()) return "✓ No Machine (" + equipment + ")";
        return "⚙ " + equipment.replace("Machine: ", "");
    }

    public String getDefaultGifFilename() {
        switch (exerciseId) {
            case 1:  return "ex_01_lat_pulldown.gif";
            case 2:  return "ex_02_seated_cable_row.gif";
            case 3:  return "ex_03_assisted_pullup.gif";
            case 4:  return "ex_04_chest_press_machine.gif";
            case 5:  return "ex_05_pec_deck_fly.gif";
            case 6:  return "ex_06_incline_smith_press.gif";
            case 7:  return "ex_07_leg_press_sled.gif";
            case 8:  return "ex_08_leg_extension.gif";
            case 9:  return "ex_09_hamstring_curl.gif";
            case 10: return "ex_10_calf_raise.gif";
            case 11: return "ex_11_hack_squat.gif";
            case 12: return "ex_12_shoulder_press_machine.gif";
            case 13: return "ex_13_rear_delt_fly.gif";
            case 14: return "ex_14_cable_lateral_raise.gif";
            case 15: return "ex_15_tricep_pushdown.gif";
            case 16: return "ex_16_preacher_curl.gif";
            case 17: return "ex_17_cable_bicep_curl.gif";
            case 18: return "ex_18_captains_chair.gif";
            case 19: return "ex_19_ab_crunch_machine.gif";
            case 20: return "ex_20_treadmill_incline.gif";
            case 21: return "ex_21_rowing_machine.gif";
            case 22: return "ex_22_push_up.gif";
            case 23: return "ex_23_air_squat.gif";
            case 24: return "ex_24_walking_lunge.gif";
            case 25: return "ex_25_forearm_plank.gif";
            case 26: return "ex_26_bicycle_crunches.gif";
            case 27: return "ex_27_goblet_squat.gif";
            case 28: return "ex_28_dumbbell_chest_press.gif";
            case 29: return "ex_29_dumbbell_row.gif";
            case 30: return "ex_30_dumbbell_shoulder_press.gif";
            case 31: return "ex_31_dumbbell_bicep_curl.gif";
            case 32: return "ex_32_barbell_bench_press.gif";
            default: return (muscleGroup != null ? muscleGroup.toLowerCase(Locale.ROOT).replace(" ", "_") : "general") + ".gif";
        }
    }

    public String getPrimaryMuscles() {
        String n = name != null ? name.toLowerCase(Locale.ROOT) : "";
        if (n.contains("pulldown") || n.contains("pull-up")) return "Latissimus Dorsi, Upper Lats";
        if (n.contains("row") && !n.contains("ergometer")) return "Middle Back (Rhomboids, Traps), Lats";
        if (n.contains("incline")) return "Upper Pectoralis Major (Clavicular)";
        if (n.contains("pec deck") || n.contains("chest") || n.contains("push-up") || n.contains("bench")) return "Pectoralis Major (Sternal)";
        if (n.contains("extension")) return "Quadriceps (Rectus Femoris, Vastus)";
        if (n.contains("hamstring") || n.contains("leg curl")) return "Hamstrings (Biceps Femoris)";
        if (n.contains("calf")) return "Gastrocnemius & Soleus (Calves)";
        if (n.contains("leg press") || n.contains("squat") || n.contains("lunge")) return "Quadriceps, Gluteus Maximus";
        if (n.contains("rear delt")) return "Posterior Deltoid (Rear Delts)";
        if (n.contains("lateral")) return "Lateral Deltoid (Side Delts)";
        if (n.contains("shoulder")) return "Anterior & Lateral Deltoids";
        if (n.contains("tricep") || n.contains("pushdown")) return "Triceps Brachii (Long & Lateral Head)";
        if (n.contains("curl")) return "Biceps Brachii & Brachialis";
        if (n.contains("captain") || n.contains("crunch") || n.contains("plank")) return "Rectus Abdominis & Obliques";
        return "Full Body (Quads, Glutes, Lats, Core)";
    }

    public String getSecondaryMuscles() {
        String mg = muscleGroup != null ? muscleGroup.toLowerCase(Locale.ROOT) : "";
        if (mg.contains("chest")) return "Anterior Deltoids, Triceps Brachii";
        if (mg.contains("back")) return "Biceps Brachii, Rear Deltoids, Forearms";
        if (mg.contains("leg")) return "Hamstrings, Calves, Core Stabilizers";
        if (mg.contains("shoulder")) return "Triceps Brachii, Upper Trapezius";
        if (mg.contains("arm")) return "Forearm Flexors, Anterior Delts";
        if (mg.contains("core")) return "Hip Flexors, Transverse Abdominis";
        return "Hamstrings, Shoulders, Cardiovascular System";
    }

    @Override
    public String toString() {
        return name + " [" + muscleGroup + " • " + (requiresMachine() ? "⚙ " + equipment : equipment) + "]";
    }

    Exercise draft() {
        Exercise x = new Exercise();
        x.exerciseId = this.exerciseId;
        x.name = this.name;
        x.muscleGroup = this.muscleGroup;
        x.difficulty = this.difficulty;
        x.equipment = this.equipment;
        x.description = this.description;
        x.customGifOrImagePath = this.customGifOrImagePath;
        return x;
    }
}
