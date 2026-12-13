import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Default seed dataset loader (accounts, passes, exercises, workout plans, walk-ins,
 * and initial floor check-ins) for gymsyncapp.DataRepository.
 */
final class GymsyncDemoSeeds {
    private GymsyncDemoSeeds() {}

    static void seedDefaults(gymsyncapp.DataRepository repo) {
        LocalDate today = LocalDate.now();
        addSeedUser(repo, "admin", "admin123", "Admin", "Jhan Vince", "Musnit", "0917-555-0101",
                LocalDate.of(2001, 4, 12), "Male", "Imus, Cavite", "Elena Musnit", "0917-555-0199", null, today.minusMonths(6));
        addSeedUser(repo, "staff", "staff123", "Staff", "Christian", "Teston", "0918-555-0102",
                LocalDate.of(2002, 8, 23), "Male", "Bacoor, Cavite", "Roberto Teston", "0918-555-0198", null, today.minusMonths(5));

        gymsyncapp.User uCarlos = addSeedUser(repo, "carlos_m", "member123", "Member", "Carlos", "Mendoza", "0919-555-0201",
                LocalDate.of(1999, 5, 14), "Male", "Bayan Luma, Imus, Cavite", "Maria Mendoza", "0919-555-0299", "Beginner", "Regular", "", "Cutting", today.minusDays(72));
        gymsyncapp.User uAngela = addSeedUser(repo, "angela_r", "member123", "Member", "Angela", "Reyes", "0920-555-0202",
                LocalDate.of(2003, 11, 2), "Female", "Tanzang Luma, Imus, Cavite", "Liza Reyes", "0920-555-0298", "Intermediate", "Regular", "", "Bulk", today.minusDays(56));
        gymsyncapp.User uMark = addSeedUser(repo, "mark_d", "member123", "Member", "Mark", "Dela Cruz", "0921-555-0203",
                LocalDate.of(1997, 2, 19), "Male", "Anabu I-C, Imus, Cavite", "Ramon Dela Cruz", "0921-555-0297", "Beginner", "Regular", "", "Bulk", today.minusDays(69));
        gymsyncapp.User uSofia = addSeedUser(repo, "sofia_l", "member123", "Member", "Sofia", "Lim", "0922-555-0204",
                LocalDate.of(2004, 7, 30), "Female", "Bucandala, Imus, Cavite", "Grace Lim", "0922-555-0296", "Beginner", "Student", "2024-00418-IC-0", "Cutting", today.minusDays(8));
        gymsyncapp.User uKevin = addSeedUser(repo, "kevin_t", "member123", "Member", "Kevin", "Torres", "0923-555-0205",
                LocalDate.of(1995, 12, 8), "Male", "Palico IV, Imus, Cavite", "Diana Torres", "0923-555-0295", "Advanced", "PWD", "PWD-0421-311", "Bulk", today.minusDays(45));
        gymsyncapp.User uHannah = addSeedUser(repo, "hannah_g", "member123", "Member", "Hannah", "Garcia", "0924-555-0206",
                LocalDate.of(1963, 9, 25), "Female", "Medicion I-A, Imus, Cavite", "Noel Garcia", "0924-555-0294", "Beginner", "Senior", "OSCA-11809", "General Fitness", today.minusDays(28));

        addSeedMembership(repo, uCarlos.userId, "Regular", "", 1000.0, today.minusDays(72), today.minusDays(42));
        addSeedMembership(repo, uCarlos.userId, "Regular", "", 1000.0, today.minusDays(42), today.minusDays(12));
        addSeedMembership(repo, uCarlos.userId, "Regular", "", 1000.0, today.minusDays(12), today.plusDays(18));
        addSeedMembership(repo, uAngela.userId, "Regular", "", 1000.0, today.minusDays(56), today.minusDays(26));
        addSeedMembership(repo, uAngela.userId, "Regular", "", 1000.0, today.minusDays(26), today.plusDays(4));
        addSeedMembership(repo, uMark.userId, "Regular", "", 1000.0, today.minusDays(69), today.minusDays(39));
        addSeedMembership(repo, uMark.userId, "Regular", "", 1000.0, today.minusDays(39), today.minusDays(9));
        addSeedMembership(repo, uSofia.userId, "Student", "2024-00418-IC-0", 850.0, today.minusDays(8), today.plusDays(22));
        addSeedMembership(repo, uKevin.userId, "PWD", "PWD-0421-311", 800.0, today.minusDays(45), today.minusDays(15));
        addSeedMembership(repo, uHannah.userId, "Senior", "OSCA-11809", 800.0, today.minusDays(28), today.plusDays(2));

        seedExercises(repo);

        gymsyncapp.WorkoutPlan planCarlos = addSeedWorkoutPlan(repo,
                uCarlos.userId, "suggested", "Cutting (Beginner • 3d/wk • Full Gym)", today.minusDays(10));
        addSeedPlanExercise(repo, planCarlos, 7, "Monday", 3, "12-15");
        addSeedPlanExercise(repo, planCarlos, 4, "Monday", 3, "12-15");
        addSeedPlanExercise(repo, planCarlos, 25, "Monday", 3, "45 sec");
        addSeedPlanExercise(repo, planCarlos, 20, "Monday", 1, "15 min");
        addSeedPlanExercise(repo, planCarlos, 1, "Wednesday", 3, "12-15");
        addSeedPlanExercise(repo, planCarlos, 12, "Wednesday", 3, "12-15");
        addSeedPlanExercise(repo, planCarlos, 26, "Wednesday", 3, "15");
        addSeedPlanExercise(repo, planCarlos, 21, "Wednesday", 1, "15 min");
        addSeedPlanExercise(repo, planCarlos, 24, "Friday", 3, "12 each leg");
        addSeedPlanExercise(repo, planCarlos, 28, "Friday", 3, "12-15");
        addSeedPlanExercise(repo, planCarlos, 22, "Friday", 3, "12-15");

        gymsyncapp.WorkoutPlan planSofia = addSeedWorkoutPlan(repo,
                uSofia.userId, "suggested", "Cutting (Beginner • 3d/wk • Full Gym)", today.minusDays(7));
        addSeedPlanExercise(repo, planSofia, 7, "Monday", 3, "12-15");
        addSeedPlanExercise(repo, planSofia, 4, "Monday", 3, "12-15");
        addSeedPlanExercise(repo, planSofia, 25, "Monday", 3, "45 sec");
        addSeedPlanExercise(repo, planSofia, 1, "Wednesday", 3, "12-15");
        addSeedPlanExercise(repo, planSofia, 12, "Wednesday", 3, "12-15");
        addSeedPlanExercise(repo, planSofia, 19, "Wednesday", 3, "12-15");
        addSeedPlanExercise(repo, planSofia, 27, "Friday", 3, "12-15");
        addSeedPlanExercise(repo, planSofia, 2, "Friday", 3, "12-15");
        addSeedPlanExercise(repo, planSofia, 20, "Friday", 1, "15 min");

        gymsyncapp.WorkoutPlan planAngela = addSeedWorkoutPlan(repo,
                uAngela.userId, "custom", "Bulk (Intermediate • 3d/wk • Full Gym)", today.minusDays(14));
        addSeedPlanExercise(repo, planAngela, 11, "Monday", 4, "6-10");
        addSeedPlanExercise(repo, planAngela, 9, "Monday", 4, "6-10");
        addSeedPlanExercise(repo, planAngela, 32, "Wednesday", 4, "6-10");
        addSeedPlanExercise(repo, planAngela, 1, "Wednesday", 4, "6-10");
        addSeedPlanExercise(repo, planAngela, 7, "Friday", 4, "6-10");
        addSeedPlanExercise(repo, planAngela, 14, "Friday", 4, "8-12");

        addSeedWalkIn(repo, "Rafael Santos", "", "Regular", "", 100.0, today, "08:15 AM", null, "", null);
        addSeedWalkIn(repo, "Bea Navarro", "", "Student", "STU-2026-119", 85.0, today, "07:05 AM", "08:40 AM", "", null);
        addSeedWalkIn(repo, "Jericho Bautista", "", "Senior", "OSCA-44102", 80.0, today.minusDays(1), "05:30 PM", "07:10 PM", "", null);
        addSeedWalkIn(repo, "Camille Aquino", "", "PWD", "PWD-0421-883", 80.0, today.minusDays(2), "06:20 PM", "07:55 PM", "", null);

        seedInitialFloorCheckIns(repo);
    }

    static void seedExercises(gymsyncapp.DataRepository repo) {
        // 21 Commercial Gym Machine Workouts
        addSeedExercise(repo, "Lat Pulldown Machine", "Back", "Beginner", "Machine: Lat Pulldown Station", "Sit tall with thighs secured under pads; pull wide bar smoothly down to upper chest while squeezing lats.");
        addSeedExercise(repo, "Seated Cable Row Machine", "Back", "Beginner", "Machine: Seated Cable Row Station", "Brace feet on platform, keep spine neutral, and pull V-handle to midsection while retracting shoulder blades.");
        addSeedExercise(repo, "Assisted Pull-Up Machine", "Back", "Beginner", "Machine: Assisted Dip & Chin-Up Machine", "Kneel on counter-weighted pad, grip overhead handles, and pull chin above bar with controlled tempo.");
        addSeedExercise(repo, "Seated Chest Press Machine", "Chest", "Beginner", "Machine: Converging Chest Press Machine", "Adjust seat so handles align with mid-chest; press forward until arms extend without locking elbows.");
        addSeedExercise(repo, "Pec Deck Butterfly Machine", "Chest", "Beginner", "Machine: Pec Deck Fly Station", "Sit with back flat against pad and bring padded arms together in front of chest in a wide arc.");
        addSeedExercise(repo, "Incline Smith Machine Press", "Chest", "Intermediate", "Machine: Angled Smith Machine", "Set bench to 30 degrees inside Smith Machine; unlatch bar, lower to upper chest, and press up.");
        addSeedExercise(repo, "45° Leg Press Machine", "Legs", "Beginner", "Machine: 45-Degree Leg Press Sled", "Place feet shoulder-width on sled platform, release safety catches, lower until knees reach 90°, and drive up.");
        addSeedExercise(repo, "Seated Leg Extension Machine", "Legs", "Beginner", "Machine: Quad Extension Machine", "Align knee joint with machine pivot, hook ankles behind roller pad, and extend legs until straight.");
        addSeedExercise(repo, "Lying Hamstring Curl Machine", "Legs", "Beginner", "Machine: Prone Leg Curl Machine", "Lie face down with roller pad just above heels; curl legs up toward glutes and lower slowly.");
        addSeedExercise(repo, "Standing Calf Raise Machine", "Legs", "Beginner", "Machine: Standing Calf Machine", "Place shoulders under pads and balls of feet on step; rise onto toes for full calf contraction.");
        addSeedExercise(repo, "Hack Squat Machine", "Legs", "Intermediate", "Machine: Linear Hack Squat Sled", "Rest back against angled carriage pad, unlock safety handles, squat to parallel, and drive through heels.");
        addSeedExercise(repo, "Seated Shoulder Press Machine", "Shoulders", "Beginner", "Machine: Overhead Press Machine", "Sit upright with handles at ear level and press overhead smoothly without arching lower back.");
        addSeedExercise(repo, "Rear Delt Reverse Fly Machine", "Shoulders", "Beginner", "Machine: Rear Delt / Pec Deck Machine", "Face the pad with chest supported, grasp outer handles, and sweep arms back to target rear deltoids.");
        addSeedExercise(repo, "Cable Lateral Raise", "Shoulders", "Intermediate", "Machine: Dual Adjustable Pulley Tower", "Stand beside low pulley, grasp D-handle, and raise arm out to shoulder height with a slight elbow bend.");
        addSeedExercise(repo, "Cable Rope Tricep Pushdown", "Arms", "Beginner", "Machine: High Pulley Cable Station", "Pin elbows to sides, grip rope attachment, and extend forearms downward until triceps fully contract.");
        addSeedExercise(repo, "Seated Preacher Curl Machine", "Arms", "Beginner", "Machine: Bicep Preacher Curl Machine", "Rest upper arms flat on angled preacher pad, grasp handles, and curl upward with full control.");
        addSeedExercise(repo, "Low-Pulley Cable Bicep Curl", "Arms", "Beginner", "Machine: Low Pulley Cable Station", "Stand tall facing low pulley with EZ-curl bar attachment and curl toward shoulders while keeping elbows fixed.");
        addSeedExercise(repo, "Captain's Chair Knee Raise", "Core", "Beginner", "Machine: Captain's Chair / Roman Chair", "Support body on forearm pads with back pressed against support and raise knees toward chest.");
        addSeedExercise(repo, "Seated Ab Crunch Machine", "Core", "Beginner", "Machine: Abdominal Crunch Machine", "Grip top handles, brace core, and curl torso forward against resistance pad without pulling with arms.");
        addSeedExercise(repo, "Treadmill Incline Power Walk / Jog", "Full Body", "Beginner", "Machine: Motorized Gym Treadmill", "Set incline to 4–8% at a brisk walking or jogging pace to burn calories and condition the lower body.");
        addSeedExercise(repo, "Stationary Rowing Ergometer", "Full Body", "Beginner", "Machine: Indoor Concept Rower", "Drive with legs first, hinge back slightly, and pull handle to lower ribs in a smooth continuous rhythm.");

        // 11 Free Weight & Bodyweight Workouts (No Machine Required)
        addSeedExercise(repo, "Push-Up", "Chest", "Beginner", "Bodyweight", "Keep body in a straight plank line, lower chest to floor, and press back up.");
        addSeedExercise(repo, "Bodyweight Air Squat", "Legs", "Beginner", "Bodyweight", "Stand shoulder-width apart, sit hips back and down keeping chest upright, then stand.");
        addSeedExercise(repo, "Forward Walking Lunge", "Legs", "Beginner", "Bodyweight", "Step forward with one leg, lower hips until both knees form 90-degree angles, push back.");
        addSeedExercise(repo, "Forearm Plank Hold", "Core", "Beginner", "Bodyweight", "Hold a rigid straight-body position supported on forearms and toes with braced core.");
        addSeedExercise(repo, "Bicycle Crunches", "Core", "Beginner", "Bodyweight", "Lie on back, alternate touching elbow to opposite knee while extending the other leg.");
        addSeedExercise(repo, "Dumbbell Goblet Squat", "Legs", "Beginner", "Dumbbells", "Hold one dumbbell vertically at chest height and perform a controlled full squat.");
        addSeedExercise(repo, "Flat Dumbbell Chest Press", "Chest", "Beginner", "Dumbbells", "Lie on flat bench and press dumbbells from chest level up until arms are extended.");
        addSeedExercise(repo, "One-Arm Dumbbell Row", "Back", "Beginner", "Dumbbells", "Support one hand on bench, keep back flat, and pull dumbbell toward hip crease.");
        addSeedExercise(repo, "Seated Dumbbell Shoulder Press", "Shoulders", "Beginner", "Dumbbells", "Sit upright on bench and press dumbbells overhead without arching the lower back.");
        addSeedExercise(repo, "Alternating Dumbbell Bicep Curl", "Arms", "Beginner", "Dumbbells", "Stand tall with elbows tucked at sides and curl dumbbells upward with full control.");
        addSeedExercise(repo, "Barbell Bench Press", "Chest", "Intermediate", "Barbell", "Lie on flat bench, unrack barbell, lower with control to mid-chest, and press upward.");
    }

    private static void seedInitialFloorCheckIns(gymsyncapp.DataRepository repo) {
        int nowMin = Math.max(0, LocalTime.now().getHour() * 60 + LocalTime.now().getMinute() - 4);
        for (int uid : new int[]{3, 6}) {
            gymsyncapp.User u = repo.users.stream().filter(x -> x.userId == uid).findFirst().orElse(null);
            if (u != null) {
                repo.buildAndStoreMemberCheckIn(u, LocalDate.now(), nowMin, false, null);
            }
        }
    }

    private static void addSeedWalkIn(gymsyncapp.DataRepository repo, String fullName, String contactNo,
                                      String discountType, String discountIdNo, double feePaid, LocalDate visitDate,
                                      String timeIn, String timeOut, String notes, Integer upgradedUserId) {
        gymsyncapp.WalkInVisit w = new gymsyncapp.WalkInVisit();
        w.walkinId = repo.nextWalkInId++;
        w.fullName = fullName;
        w.contactNo = contactNo;
        w.discountType = (discountType != null && !discountType.isEmpty()) ? discountType : "Regular";
        w.discountIdNo = discountIdNo != null ? discountIdNo : "";
        w.feePaid = feePaid;
        w.visitDate = visitDate;
        w.timeIn = timeIn;
        w.timeOut = timeOut;
        w.notes = notes;
        w.upgradedUserId = upgradedUserId;
        repo.walkIns.add(w);
    }

    private static gymsyncapp.WorkoutPlan addSeedWorkoutPlan(gymsyncapp.DataRepository repo, int userId,
                                                            String planType, String goal, LocalDate dateCreated) {
        gymsyncapp.WorkoutPlan wp = new gymsyncapp.WorkoutPlan();
        wp.workoutPlanId = repo.nextPlanId++;
        wp.userId = userId;
        wp.planType = planType;
        wp.goal = goal;
        wp.dateCreated = dateCreated;
        repo.workoutPlans.add(0, wp);
        return wp;
    }

    private static void addSeedPlanExercise(gymsyncapp.DataRepository repo, gymsyncapp.WorkoutPlan plan,
                                            int exerciseId, String dayOfWeek, int sets, String reps) {
        gymsyncapp.Exercise ex = repo.exercises.stream()
                .filter(e -> e.exerciseId == exerciseId)
                .findFirst()
                .orElse(null);
        if (ex == null) return;
        gymsyncapp.WorkoutPlanExercise wpe = new gymsyncapp.WorkoutPlanExercise();
        wpe.id = repo.nextPlanExId++;
        wpe.workoutPlanId = plan.workoutPlanId;
        wpe.exerciseId = ex.exerciseId;
        wpe.exerciseName = ex.name;
        wpe.muscleGroup = ex.muscleGroup;
        wpe.equipment = ex.equipment;
        wpe.dayOfWeek = dayOfWeek;
        wpe.sets = sets;
        wpe.reps = reps;
        plan.exercises.add(wpe);
    }

    private static gymsyncapp.User addSeedUser(gymsyncapp.DataRepository repo, String username, String rawPass,
                                              String role, String fn, String ln, String contact, LocalDate bdate,
                                              String gender, String addr, String emName, String emNo,
                                              String fitLevel, LocalDate regDate) {
        return addSeedUser(repo, username, rawPass, role, fn, ln, contact, bdate, gender, addr, emName, emNo,
                fitLevel, "Regular", "", "Bulk", regDate);
    }

    private static gymsyncapp.User addSeedUser(gymsyncapp.DataRepository repo, String username, String rawPass,
                                              String role, String fn, String ln, String contact, LocalDate bdate,
                                              String gender, String addr, String emName, String emNo,
                                              String fitLevel, String discountType, String discountIdNo,
                                              String fitnessGoal, LocalDate regDate) {
        gymsyncapp.User u = new gymsyncapp.User();
        u.userId = repo.nextUserId++;
        u.username = username;
        u.passwordHash = gymsyncapp.SecurityUtil.hashPassword(rawPass);
        u.role = role;
        u.firstName = fn;
        u.lastName = ln;
        u.contactNo = contact;
        u.birthdate = bdate;
        u.gender = gender;
        u.address = addr;
        u.emergencyContactName = emName;
        u.emergencyContactNo = emNo;
        u.fitnessLevel = fitLevel;
        u.discountType = (discountType != null && !discountType.isEmpty()) ? discountType : "Regular";
        u.discountIdNo = discountIdNo != null ? discountIdNo : "";
        u.fitnessGoal = (fitnessGoal != null && !fitnessGoal.isEmpty()) ? fitnessGoal : "Bulk";
        u.dateRegistered = regDate;
        repo.users.add(u);
        return u;
    }

    private static void addSeedMembership(gymsyncapp.DataRepository repo, int userId, String discountType,
                                          String discountIdNo, double feePaid, LocalDate start, LocalDate end) {
        gymsyncapp.Membership m = new gymsyncapp.Membership();
        m.membershipId = repo.nextMembershipId++;
        m.userId = userId;
        m.discountType = (discountType != null && !discountType.isEmpty()) ? discountType : "Regular";
        m.discountIdNo = discountIdNo != null ? discountIdNo : "";
        m.feePaid = feePaid;
        m.startDate = start;
        m.endDate = end;
        repo.memberships.add(m);
    }

    private static void addSeedExercise(gymsyncapp.DataRepository repo, String name, String group, String diff,
                                        String equip, String desc) {
        gymsyncapp.Exercise ex = new gymsyncapp.Exercise();
        ex.exerciseId = repo.nextExerciseId++;
        ex.name = name;
        ex.muscleGroup = group;
        ex.difficulty = diff;
        ex.equipment = equip;
        ex.description = desc;
        repo.exercises.add(ex);
    }
}
