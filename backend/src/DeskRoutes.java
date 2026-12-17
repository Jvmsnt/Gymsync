import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.function.BiConsumer;

final class DeskRoutes {
    private final DataRepository repo;
    private final ApiResponses responses;
    private final BiConsumer<Integer, String> revokeSessions;

    DeskRoutes(DataRepository repo, ApiResponses responses, BiConsumer<Integer, String> revokeSessions) {
        this.repo = repo;
        this.responses = responses;
        this.revokeSessions = revokeSessions;
    }

    boolean handle(HttpExchange ex, String method, String path, User sessionUser, boolean isAdmin) throws IOException {
        String query = ex.getRequestURI().getRawQuery();
        return handleMemberRoutes(ex, method, path, isAdmin)
                || handleWalkInRoutes(ex, method, path, isAdmin)
                || handleCheckInRoutes(ex, method, path)
                || handleAlertRoutes(ex, method, path)
                || handleStaffRoutes(ex, method, path, sessionUser, isAdmin)
                || handleExerciseRoutes(ex, method, path, isAdmin)
                || handleWorkoutPlanRoutes(ex, method, path, query)
                || handleReportRoutes(ex, method, path, isAdmin);
    }

    private boolean requireAdmin(HttpExchange ex, boolean isAdmin) throws IOException {
        if (!isAdmin) {
            HttpJson.sendError(ex, 403, "Administrator access required.");
            return false;
        }
        return true;
    }

    private boolean handleMemberRoutes(HttpExchange ex, String method, String path, boolean isAdmin) throws IOException {
        if ("/api/members".equals(path)) {
            if ("GET".equals(method)) {
                HttpJson.sendJson(ex, 200, GymsyncCodec.obj("members", responses.members(LocalDate.now())));
                return true;
            }
            if ("POST".equals(method)) {
                Map<String, String> b = HttpJson.fields(ex);
                User u = readMember(new User(), b);
                String rawWalkInId = b.getOrDefault("fromWalkInId", "").trim();
                Integer upgradeWalkInId = null;
                if (!rawWalkInId.isEmpty()) {
                    int walkInId = parsePositiveInt(rawWalkInId, "walk-in ID");
                    WalkInVisit walkIn = repo.getWalkInById(walkInId);
                    if (walkIn == null) { HttpJson.sendError(ex, 404, "Walk-in guest not found."); return true; }
                    if (walkIn.isUpgraded()) {
                        throw new IllegalArgumentException("Walk-in guest has already been upgraded to a monthly member.");
                    }
                    upgradeWalkInId = walkInId;
                }
                LocalDate start = LocalDate.now();
                repo.registerMemberWithPass(u, b.getOrDefault("password", "").trim(), start, start.plusMonths(1), upgradeWalkInId);
                HttpJson.sendJson(ex, 201, GymsyncCodec.obj("member", responses.memberDetail(u, start)));
                return true;
            }
            return false;
        }

        if (path.startsWith("/api/members/")) {
            String rest = path.substring("/api/members/".length());
            if (rest.endsWith("/memberships") && "GET".equals(method)) {
                int id = parsePositiveInt(rest.substring(0, rest.length() - "/memberships".length()), "member ID");
                User target = findMember(id);
                if (target == null) { HttpJson.sendError(ex, 404, "Member not found."); return true; }
                LocalDate today = LocalDate.now();
                List<Membership> history = repo.getMembershipsByUser(id);
                List<GymsyncCodec.RawJson> items = new ArrayList<>();
                for (int i = 0; i < history.size(); i++) {
                    Membership ms = history.get(i);
                    items.add(GymsyncCodec.obj(
                            "membershipId", ms.membershipId,
                            "userId", ms.userId,
                            "discountType", ms.discountType != null ? ms.discountType : "Regular",
                            "discountIdNo", ms.discountIdNo != null ? ms.discountIdNo : "",
                            "feePaid", ms.feePaid,
                            "startDate", ms.startDate.toString(),
                            "endDate", ms.endDate.toString(),
                            "status", ms.getComputedStatus(today),
                            "daysRemaining", ms.getDaysRemaining(today),
                            "isCurrent", i == 0
                    ));
                }
                HttpJson.sendJson(ex, 200, GymsyncCodec.obj("memberId", id, "memberships", GymsyncCodec.arr(items)));
                return true;
            }
            if (rest.endsWith("/renew") && "POST".equals(method)) {
                int id = parsePositiveInt(rest.substring(0, rest.length() - "/renew".length()), "member ID");
                User target = findMember(id);
                if (target == null) { HttpJson.sendError(ex, 404, "Member not found."); return true; }
                String body = HttpJson.readBody(ex);
                String revision = body.isBlank() ? null : GymsyncCodec.parseFlatJson(body).get("revision");
                LocalDate today = LocalDate.now();
                var renewed = repo.renew(id, today, revision);
                HttpJson.sendJson(ex, 200, GymsyncCodec.obj(
                        "startDate", renewed.startDate.toString(),
                        "endDate", renewed.endDate.toString(),
                        "discountType", renewed.discountType,
                        "feePaid", renewed.feePaid,
                        "member", responses.memberDetail(target, today)
                ));
                return true;
            }
            int id = parsePositiveInt(rest, "member ID");
            User existing = findMember(id);
            if (existing == null) { HttpJson.sendError(ex, 404, "Member not found."); return true; }
            if ("GET".equals(method)) {
                HttpJson.sendJson(ex, 200, GymsyncCodec.obj("member", responses.memberDetail(existing, LocalDate.now())));
                return true;
            }
            if ("PUT".equals(method)) {
                Map<String, String> b = HttpJson.fields(ex);
                User updated = readMember(existing.draft(), b);
                repo.saveUser(updated, b.getOrDefault("password", "").trim());
                HttpJson.sendJson(ex, 200, GymsyncCodec.obj("member", responses.memberDetail(updated, LocalDate.now())));
                return true;
            }
            if ("DELETE".equals(method)) {
                if (!requireAdmin(ex, isAdmin)) return true;
                repo.deleteUser(id);
                HttpJson.sendJson(ex, 200, GymsyncCodec.obj("deleted", true));
                return true;
            }
        }
        return false;
    }

    private boolean handleWalkInRoutes(HttpExchange ex, String method, String path, boolean isAdmin) throws IOException {
        if ("/api/walkins".equals(path)) {
            if ("GET".equals(method)) {
                LocalDate today = LocalDate.now();
                List<GymsyncCodec.RawJson> items = new ArrayList<>();
                int todayCount = 0;
                int insideCount = 0;
                double todayRevenue = 0.0;
                double totalRevenue = 0.0;
                for (WalkInVisit w : repo.getWalkIns()) {
                    items.add(responses.walkIn(w));
                    totalRevenue += w.feePaid;
                    if (today.equals(w.visitDate)) {
                        todayCount++;
                        todayRevenue += w.feePaid;
                    }
                    if (w.isCheckedIn()) insideCount++;
                }
                HttpJson.sendJson(ex, 200, GymsyncCodec.obj(
                        "walkIns", GymsyncCodec.arr(items),
                        "todayCount", todayCount,
                        "insideCount", insideCount,
                        "todayRevenue", Math.round(todayRevenue * 100.0) / 100.0,
                        "totalRevenue", Math.round(totalRevenue * 100.0) / 100.0
                ));
                return true;
            }
            if ("POST".equals(method)) {
                Map<String, String> b = HttpJson.fields(ex);
                String fullName = b.getOrDefault("fullName", "").trim();
                if (fullName.isEmpty()) {
                    throw new IllegalArgumentException("Guest full name is required.");
                }
                if (fullName.length() > 120) {
                    throw new IllegalArgumentException("Guest full name must be 120 characters or fewer.");
                }
                String contactNo = b.getOrDefault("contactNo", "").trim();
                if (!contactNo.isEmpty() && !isValidPhone(contactNo)) {
                    throw new IllegalArgumentException("Contact No. must be a valid phone number (7-15 digits).");
                }
                String discountIdNo = b.getOrDefault("discountIdNo", "").trim();
                String rateType = validatedRate(b, discountIdNo);
                String notes = b.getOrDefault("notes", "").trim();
                if (notes.length() > 255) {
                    throw new IllegalArgumentException("Notes must be 255 characters or fewer.");
                }
                String feeRaw = b.getOrDefault("feePaid", "").trim();
                double defaultFee = RateTier.forRecord(rateType).walkIn;
                double feePaid;
                try {
                    feePaid = feeRaw.isEmpty() ? defaultFee : Double.parseDouble(feeRaw);
                    if (!Double.isFinite(feePaid) || feePaid < 0 || feePaid > 100000) {
                        throw new IllegalArgumentException();
                    }
                } catch (IllegalArgumentException badFee) {
                    throw new IllegalArgumentException("Day pass fee must be a valid number between 0 and 100000.");
                }
                WalkInVisit created = repo.addWalkIn(fullName, contactNo, rateType, discountIdNo, feePaid, notes);
                HttpJson.sendJson(ex, 201, GymsyncCodec.obj("walkIn", responses.walkIn(created)));
                return true;
            }
            return false;
        }

        if (path.startsWith("/api/walkins/")) {
            String rest = path.substring("/api/walkins/".length());
            if (rest.endsWith("/checkout") && "POST".equals(method)) {
                int id = parsePositiveInt(rest.substring(0, rest.length() - "/checkout".length()), "walk-in ID");
                WalkInVisit target = repo.getWalkInById(id);
                if (target == null) { HttpJson.sendError(ex, 404, "Walk-in guest not found."); return true; }
                if (!target.isCheckedIn()) {
                    throw new IllegalArgumentException("Walk-in guest was already checked out at " + target.timeOut + ".");
                }
                repo.checkOutWalkIn(id);
                HttpJson.sendJson(ex, 200, GymsyncCodec.obj("walkIn", responses.walkIn(target)));
                return true;
            }
            if (rest.endsWith("/upgrade") && "POST".equals(method)) {
                int id = parsePositiveInt(rest.substring(0, rest.length() - "/upgrade".length()), "walk-in ID");
                WalkInVisit target = repo.getWalkInById(id);
                if (target == null) { HttpJson.sendError(ex, 404, "Walk-in guest not found."); return true; }
                if (target.isUpgraded()) {
                    throw new IllegalArgumentException("Walk-in guest has already been upgraded to a monthly member.");
                }
                Map<String, String> b = HttpJson.fields(ex);
                int userId = parsePositiveInt(b.getOrDefault("userId", ""), "member ID");
                if (findMember(userId) == null) { HttpJson.sendError(ex, 404, "Member not found."); return true; }
                repo.markWalkInUpgraded(id, userId);
                HttpJson.sendJson(ex, 200, GymsyncCodec.obj("walkIn", responses.walkIn(target)));
                return true;
            }
            int id = parsePositiveInt(rest, "walk-in ID");
            WalkInVisit existing = repo.getWalkInById(id);
            if (existing == null) { HttpJson.sendError(ex, 404, "Walk-in guest not found."); return true; }
            if ("DELETE".equals(method)) {
                if (!requireAdmin(ex, isAdmin)) return true;
                repo.deleteWalkIn(id);
                HttpJson.sendJson(ex, 200, GymsyncCodec.obj("deleted", true));
                return true;
            }
        }
        return false;
    }

    private boolean handleCheckInRoutes(HttpExchange ex, String method, String path) throws IOException {
        if ("/api/checkins".equals(path)) {
            if ("GET".equals(method)) {
                LocalDate today = LocalDate.now();
                int nowMin = LocalTime.now().toSecondOfDay() / 60;
                List<GymsyncCodec.RawJson> checkInArr = new ArrayList<>();
                int activeFloorCount = 0;
                int todayMemberCheckIns = 0;
                int completedTodayCount = 0;
                List<GymsyncCodec.RawJson> activeResArr = new ArrayList<>();
                List<StationReservation> floorResList = new ArrayList<>();
                for (MemberCheckIn ci : repo.getMemberCheckIns()) {
                    checkInArr.add(responses.checkIn(ci));
                    if (today.equals(ci.visitDate)) {
                        todayMemberCheckIns++;
                        if (ci.isCheckedIn()) {
                            activeFloorCount++;
                            for (StationReservation sr : ci.reservations) {
                                activeResArr.add(responses.stationReservation(sr));
                                floorResList.add(sr);
                            }
                        } else {
                            completedTodayCount++;
                        }
                    }
                }
                HttpJson.sendJson(ex, 200, GymsyncCodec.obj(
                        "checkIns", GymsyncCodec.arr(checkInArr),
                        "activeFloorCount", activeFloorCount,
                        "todayMemberCheckIns", todayMemberCheckIns,
                        "completedTodayCount", completedTodayCount,
                        "activeReservations", GymsyncCodec.arr(activeResArr),
                        "stationOccupancy", GymsyncCodec.arr(responses.buildStationOccupancyList(floorResList, nowMin))
                ));
                return true;
            }
            if ("POST".equals(method)) {
                Map<String, String> b = HttpJson.fields(ex);
                User target = resolveMemberFromInput(b.getOrDefault("userId", ""), b.getOrDefault("query", ""));
                if (target == null) {
                    HttpJson.sendError(ex, 404, "No matching member found for Pass #ID or name.");
                    return true;
                }
                String rawSplitDay = b.getOrDefault("splitDay", "").trim();
                String preferredDay = null;
                if (!rawSplitDay.isEmpty() && !"Auto".equalsIgnoreCase(rawSplitDay)) {
                    preferredDay = normalizeDayOfWeek(rawSplitDay);
                    if (preferredDay == null) {
                        throw new IllegalArgumentException("splitDay must be Auto or a valid weekday (Monday through Sunday).");
                    }
                }
                var result = repo.checkIn(target.userId, preferredDay);
                HttpJson.sendJson(ex, result.alreadyCheckedIn() ? 200 : 201, GymsyncCodec.obj(
                        "checkIn", responses.checkIn(result.visit()), "alreadyCheckedIn", result.alreadyCheckedIn()));
                return true;
            }
            return false;
        }

        if (path.startsWith("/api/checkins/") && path.endsWith("/checkout") && "POST".equals(method)) {
            String rawId = path.substring("/api/checkins/".length(), path.length() - "/checkout".length());
            int id = parsePositiveInt(rawId, "check-in ID");
            MemberCheckIn existing = repo.getMemberCheckInById(id);
            if (existing == null) { HttpJson.sendError(ex, 404, "Member check-in not found."); return true; }
            if (!existing.isCheckedIn()) {
                throw new IllegalArgumentException("Member check-in was already checked out at " + existing.timeOut + ".");
            }
            repo.checkOutMember(id);
            HttpJson.sendJson(ex, 200, GymsyncCodec.obj("checkIn", responses.checkIn(existing)));
            return true;
        }
        return false;
    }

    private boolean handleAlertRoutes(HttpExchange ex, String method, String path) throws IOException {
        if (!"GET".equals(method) || !"/api/alerts".equals(path)) {
            return false;
        }
        LocalDate today = LocalDate.now();
        List<GymsyncCodec.RawJson> items = new ArrayList<>();
        for (var alert : MembershipAlert.from(repo, today)) {
            var m = alert.member();
            items.add(GymsyncCodec.obj(
                    "userId", m.userId,
                    "fullName", m.getFullName(),
                    "contactNo", m.contactNo,
                    "emergencyContact", Objects.toString(m.emergencyContactName, "N/A")
                            + " (" + Objects.toString(m.emergencyContactNo, "N/A") + ")",
                    "endDate", alert.endDate(),
                    "alertStatus", alert.status(),
                    "timeline", alert.timeline()
            ));
        }
        HttpJson.sendJson(ex, 200, GymsyncCodec.obj("alerts", GymsyncCodec.arr(items)));
        return true;
    }

    private boolean handleStaffRoutes(HttpExchange ex, String method, String path,
                                      User sessionUser, boolean isAdmin) throws IOException {
        if ("/api/staff".equals(path)) {
            if (!requireAdmin(ex, isAdmin)) return true;
            if ("GET".equals(method)) {
                List<GymsyncCodec.RawJson> items = new ArrayList<>();
                for (User u : repo.getAllUsers()) {
                    if ("Member".equalsIgnoreCase(u.role)) continue;
                    items.add(responses.user(u));
                }
                HttpJson.sendJson(ex, 200, GymsyncCodec.obj("users", GymsyncCodec.arr(items)));
                return true;
            }
            if ("POST".equals(method)) {
                Map<String, String> b = HttpJson.fields(ex);
                User u = readOperator(new User(), b);
                u.dateRegistered = LocalDate.now();
                repo.saveUser(u, b.getOrDefault("password", "").trim());
                HttpJson.sendJson(ex, 201, GymsyncCodec.obj("user", responses.user(u)));
                return true;
            }
            return false;
        }

        if (path.startsWith("/api/staff/")) {
            if (!requireAdmin(ex, isAdmin)) return true;
            int id = parsePositiveInt(path.substring("/api/staff/".length()), "user ID");
            User target = repo.findUser(id);
            if (target == null || "Member".equalsIgnoreCase(target.role)) {
                HttpJson.sendError(ex, 404, "Operator account not found.");
                return true;
            }
            if ("PUT".equals(method)) {
                Map<String, String> b = HttpJson.fields(ex);
                User updated = readOperator(target.draft(), b);
                if ("Admin".equalsIgnoreCase(target.role) && !"Admin".equalsIgnoreCase(updated.role) && repo.countAdmins() <= 1) {
                    throw new IllegalArgumentException("Cannot demote the last Admin account.");
                }
                String newPass = b.getOrDefault("password", "").trim();
                repo.saveUser(updated, newPass);
                if (!newPass.isEmpty()) {
                    revokeSessions.accept(id, GymsyncServer.extractSessionToken(ex));
                }
                HttpJson.sendJson(ex, 200, GymsyncCodec.obj("user", responses.user(updated)));
                return true;
            }
            if ("DELETE".equals(method)) {
                if (id == sessionUser.userId) {
                    throw new IllegalArgumentException("Cannot delete your own active Admin account.");
                }
                if ("Admin".equalsIgnoreCase(target.role) && repo.countAdmins() <= 1) {
                    throw new IllegalArgumentException("Cannot delete the last Admin account.");
                }
                repo.deleteUser(id);
                revokeSessions.accept(id, null);
                HttpJson.sendJson(ex, 200, GymsyncCodec.obj("deleted", true));
                return true;
            }
        }
        return false;
    }

    private boolean handleExerciseRoutes(HttpExchange ex, String method, String path, boolean isAdmin) throws IOException {
        if ("/api/exercises".equals(path)) {
            if ("GET".equals(method)) {
                List<GymsyncCodec.RawJson> items = new ArrayList<>();
                for (Exercise x : repo.getAllExercises()) items.add(responses.exercise(x));
                HttpJson.sendJson(ex, 200, GymsyncCodec.obj("exercises", GymsyncCodec.arr(items)));
                return true;
            }
            if ("POST".equals(method)) {
                if (!requireAdmin(ex, isAdmin)) return true;
                Map<String, String> b = HttpJson.fields(ex);
                Exercise x = new Exercise();
                readExercise(x, b);
                repo.saveExercise(x);
                HttpJson.sendJson(ex, 201, GymsyncCodec.obj("exercise", responses.exercise(x)));
                return true;
            }
            return false;
        }

        if (path.startsWith("/api/exercises/")) {
            if (!requireAdmin(ex, isAdmin)) return true;
            int id = parsePositiveInt(path.substring("/api/exercises/".length()), "exercise ID");
            if ("PUT".equals(method)) {
                Exercise existing = repo.getExerciseById(id);
                if (existing == null) { HttpJson.sendError(ex, 404, "Exercise not found."); return true; }
                Map<String, String> b = HttpJson.fields(ex);
                Exercise updated = existing.draft();
                readExercise(updated, b);
                repo.saveExercise(updated);
                HttpJson.sendJson(ex, 200, GymsyncCodec.obj("exercise", responses.exercise(updated)));
                return true;
            }
            if ("DELETE".equals(method)) {
                if (repo.getExerciseById(id) == null) {
                    HttpJson.sendError(ex, 404, "Exercise not found.");
                    return true;
                }
                if (repo.isExerciseUsedInPlans(id)) {
                    throw new IllegalArgumentException("Cannot delete exercise because it is used in one or more workout plans.");
                }
                repo.deleteExercise(id);
                HttpJson.sendJson(ex, 200, GymsyncCodec.obj("deleted", true));
                return true;
            }
        }
        return false;
    }

    private boolean handleWorkoutPlanRoutes(HttpExchange ex, String method, String path, String query) throws IOException {
        if ("GET".equals(method) && "/api/workout-plans".equals(path)) {
            String rawUid = extractQueryParam(query, "userId");
            List<WorkoutPlan> plans = rawUid.isEmpty()
                    ? repo.getAllWorkoutPlans()
                    : repo.getWorkoutPlansByUser(parsePositiveInt(rawUid, "userId"));
            List<GymsyncCodec.RawJson> items = new ArrayList<>();
            for (WorkoutPlan wp : plans) {
                items.add(responses.workoutPlan(wp));
            }
            HttpJson.sendJson(ex, 200, GymsyncCodec.obj("plans", GymsyncCodec.arr(items)));
            return true;
        }

        if ("POST".equals(method) && "/api/workout-plans".equals(path)) {
            Map<String, Object> body = GymsyncCodec.parseJsonObject(HttpJson.readBody(ex));
            int userId = parsePositiveInt(GymsyncCodec.jsonAsString(body.get("userId")), "member ID");
            if (findMember(userId) == null) {
                HttpJson.sendError(ex, 404, "Member not found.");
                return true;
            }
            String goal = GymsyncCodec.jsonAsString(body.get("goal")).trim();
            if (goal.isEmpty()) {
                throw new IllegalArgumentException("Custom routine title (goal) is required.");
            }
            if (goal.length() > 120) {
                throw new IllegalArgumentException("Routine title must be 120 characters or fewer.");
            }
            Object rawExercises = body.get("exercises");
            if (!(rawExercises instanceof List)) {
                throw new IllegalArgumentException("exercises must be a non-empty array.");
            }
            List<?> rawList = (List<?>) rawExercises;
            if (rawList.isEmpty() || rawList.size() > 40) {
                throw new IllegalArgumentException("Custom workout plan must include between 1 and 40 exercises.");
            }

            Map<Integer, Exercise> exerciseById = new HashMap<>();
            for (Exercise item : repo.getAllExercises()) {
                exerciseById.put(item.exerciseId, item);
            }

            WorkoutPlan custom = new WorkoutPlan();
            custom.userId = userId;
            custom.planType = "custom";
            custom.goal = goal;
            custom.dateCreated = LocalDate.now();

            for (int idx = 0; idx < rawList.size(); idx++) {
                Object entry = rawList.get(idx);
                if (!(entry instanceof Map)) {
                    throw new IllegalArgumentException("Exercise item #" + (idx + 1) + " must be an object.");
                }
                @SuppressWarnings("unchecked")
                Map<String, Object> itemMap = (Map<String, Object>) entry;
                int exerciseId = parsePositiveInt(GymsyncCodec.jsonAsString(itemMap.get("exerciseId")), "exerciseId");
                Exercise matched = exerciseById.get(exerciseId);
                if (matched == null) {
                    throw new IllegalArgumentException("Exercise #" + exerciseId + " was not found in the library.");
                }
                String day = normalizeDayOfWeek(GymsyncCodec.jsonAsString(itemMap.get("dayOfWeek")));
                if (day == null) {
                    throw new IllegalArgumentException("dayOfWeek must be a valid weekday (Monday through Sunday).");
                }
                int sets = parsePositiveInt(GymsyncCodec.jsonAsString(itemMap.get("sets")), "sets");
                if (sets < 1 || sets > 20) {
                    throw new IllegalArgumentException("sets must be between 1 and 20.");
                }
                String reps = GymsyncCodec.jsonAsString(itemMap.get("reps")).trim();
                if (reps.isEmpty() || reps.length() > 25) {
                    throw new IllegalArgumentException("reps is required and must be 25 characters or fewer.");
                }

                WorkoutPlanExercise wpe = new WorkoutPlanExercise();
                wpe.exerciseId = matched.exerciseId;
                wpe.exerciseName = matched.name;
                wpe.muscleGroup = matched.muscleGroup;
                wpe.equipment = matched.equipment;
                wpe.dayOfWeek = day;
                wpe.sets = sets;
                wpe.reps = reps;
                custom.exercises.add(wpe);
            }

            repo.saveWorkoutPlan(custom);
            HttpJson.sendJson(ex, 201, GymsyncCodec.obj("plan", responses.workoutPlan(custom)));
            return true;
        }

        if ("POST".equals(method) && "/api/workout-plans/generate".equals(path)) {
            Map<String, String> b = HttpJson.fields(ex);
            int userId = parsePositiveInt(b.getOrDefault("userId", ""), "member ID");
            if (findMember(userId) == null) {
                HttpJson.sendError(ex, 404, "Member not found.");
                return true;
            }
            String goal = b.getOrDefault("goal", "General Fitness").trim();
            String level = normalizeFitnessLevel(b.getOrDefault("fitnessLevel", "Beginner"));
            if (level == null) {
                throw new IllegalArgumentException("Fitness level must be Beginner, Intermediate, or Advanced.");
            }
            int days = parsePositiveInt(b.getOrDefault("daysPerWeek", "3"), "daysPerWeek");
            if (days < 2 || days > 5) {
                throw new IllegalArgumentException("daysPerWeek must be between 2 and 5.");
            }
            String equip = b.getOrDefault("equipmentPref", "Full Gym");
            boolean includeMachines = !"false".equalsIgnoreCase(b.getOrDefault("includeMachines", "true"));
            WorkoutPlan plan = WorkoutPlanner.generateRuleBasedPlan(
                    userId, goal, level, days, equip, includeMachines, repo.getAllExercises());
            repo.saveWorkoutPlan(plan);
            HttpJson.sendJson(ex, 201, GymsyncCodec.obj("plan", responses.workoutPlan(plan)));
            return true;
        }

        if (path.startsWith("/api/workout-plans/") && "DELETE".equals(method)) {
            int id = parsePositiveInt(path.substring("/api/workout-plans/".length()), "workout plan ID");
            boolean exists = repo.getAllWorkoutPlans().stream().anyMatch(wp -> wp.workoutPlanId == id);
            if (!exists) {
                HttpJson.sendError(ex, 404, "Workout plan not found.");
                return true;
            }
            repo.deleteWorkoutPlan(id);
            HttpJson.sendJson(ex, 200, GymsyncCodec.obj("deleted", true));
            return true;
        }
        return false;
    }

    private boolean handleReportRoutes(HttpExchange ex, String method, String path, boolean isAdmin) throws IOException {
        if ("GET".equals(method) && "/api/reports".equals(path)) {
            HttpJson.sendJson(ex, 200, Reports.summary(repo));
            return true;
        }

        if ("GET".equals(method) && "/api/reports/csv".equals(path)) {
            if (!requireAdmin(ex, isAdmin)) return true;
            String csv = Reports.csv(repo);
            byte[] bytes = csv.getBytes(StandardCharsets.UTF_8);
            HttpJson.applySecurityHeaders(ex, true);
            ex.getResponseHeaders().set("Content-Type", "text/csv; charset=utf-8");
            ex.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"gymsync_reports_" + LocalDate.now() + ".csv\"");
            ex.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
            return true;
        }
        return false;
    }

    private User findMember(int id) {
        User u = repo.findUser(id);
        return (u != null && "Member".equalsIgnoreCase(u.role)) ? u : null;
    }

    private User resolveMemberFromInput(String rawUserId, String rawQuery) {
        String idTrim = rawUserId != null ? rawUserId.trim() : "";
        if (!idTrim.isEmpty()) {
            return findMember(parsePositiveInt(idTrim, "member ID"));
        }
        String q = rawQuery != null ? rawQuery.trim() : "";
        if (q.isEmpty()) return null;
        String clean = q.startsWith("#") ? q.substring(1).trim() : (q.startsWith("@") ? q.substring(1).trim() : q);
        if (clean.matches("\\d+")) {
            User byId = findMember(Integer.parseInt(clean));
            if (byId != null) return byId;
        }
        String lower = clean.toLowerCase(Locale.ROOT);
        List<User> matches = new ArrayList<>();
        for (User m : repo.getMembers()) {
            if (m.username != null && m.username.equalsIgnoreCase(lower)) return m;
            if (m.getFullName().equalsIgnoreCase(lower)) return m;
            if (m.getFullName().toLowerCase(Locale.ROOT).contains(lower)
                    || (m.username != null && m.username.toLowerCase(Locale.ROOT).contains(lower))) {
                matches.add(m);
            }
        }
        if (matches.size() == 1) return matches.get(0);
        if (matches.size() > 1) {
            List<String> preview = new ArrayList<>();
            for (int i = 0; i < Math.min(4, matches.size()); i++) {
                User m = matches.get(i);
                preview.add(String.format(Locale.ROOT, "#%04d %s", m.userId, m.getFullName()));
            }
            String extra = matches.size() > 4 ? " (+" + (matches.size() - 4) + " more)" : "";
            throw new IllegalArgumentException(
                    "Multiple members match '" + clean + "': " + String.join(", ", preview) + extra
                            + ". Enter Pass #ID or full name.");
        }
        return null;
    }

    private static int parsePositiveInt(String raw, String fieldLabel) {
        try {
            int v = Integer.parseInt(raw == null ? "" : raw.trim());
            if (v <= 0) throw new IllegalArgumentException(fieldLabel + " must be a positive integer.");
            return v;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid " + fieldLabel + ".");
        }
    }

    private static String extractQueryParam(String query, String key) {
        if (query == null || query.isEmpty()) return "";
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && pair.substring(0, eq).equals(key)) {
                return java.net.URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
            }
        }
        return "";
    }

    private static String normalizeDayOfWeek(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        String val = raw.trim();
        for (String day : new String[]{"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"}) {
            if (day.equalsIgnoreCase(val)) return day;
        }
        return null;
    }

    private static final String[] VALID_MUSCLE_GROUPS = {
            "Chest", "Back", "Legs", "Shoulders", "Arms", "Core", "Full Body"
    };
    private static final String[] VALID_DIFFICULTIES = {
            "Beginner", "Intermediate", "Advanced"
    };
    private static final String[] VALID_GENDERS = {
            "Male", "Female", "Other", "Prefer not to say"
    };
    private static final String[] VALID_GOALS = {
            "Bulk", "Cutting", "General Fitness", "Strength Foundation", "Muscle Gain", "Weight Loss"
    };

    private static String normalizeFitnessLevel(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "Beginner";
        return normalizeFromList(raw, VALID_DIFFICULTIES);
    }

    private static String normalizeFromList(String raw, String[] allowed) {
        if (raw == null) return null;
        String val = raw.trim();
        for (String item : allowed) {
            if (item.equalsIgnoreCase(val)) return item;
        }
        return null;
    }

    private static boolean isValidPhone(String phone) {
        if (phone == null || phone.isEmpty() || phone.length() > 25) return false;
        int digits = 0;
        for (int i = 0; i < phone.length(); i++) {
            char c = phone.charAt(i);
            if (c >= '0' && c <= '9') {
                digits++;
            } else if (c != '+' && c != '-' && c != '(' && c != ')' && c != ' ') {
                return false;
            }
        }
        return digits >= 7 && digits <= 15;
    }

    private void readExercise(Exercise target, Map<String, String> b) {
        boolean isNew = target.exerciseId == 0;
        String name = b.getOrDefault("name", "").trim();
        String desc = b.getOrDefault("description", "").trim();
        String equip = b.getOrDefault("equipment", isNew ? "Bodyweight" : (target.equipment != null ? target.equipment : "")).trim();
        String rawGroup = b.getOrDefault("muscleGroup", isNew ? "Chest" : target.muscleGroup);
        String rawDiff = b.getOrDefault("difficulty", isNew ? "Beginner" : target.difficulty);
        if (name.isEmpty() || desc.isEmpty()) throw new IllegalArgumentException("Name and instructions are required.");
        if (name.length() > 100) throw new IllegalArgumentException("Exercise name must be 100 characters or fewer.");
        if (equip.isEmpty() || equip.length() > 80) throw new IllegalArgumentException("Equipment is required and must be 80 characters or fewer.");
        String group = normalizeFromList(rawGroup, VALID_MUSCLE_GROUPS);
        if (group == null) throw new IllegalArgumentException("Muscle group must be one of: Chest, Back, Legs, Shoulders, Arms, Core, Full Body.");
        String diff = normalizeFromList(rawDiff, VALID_DIFFICULTIES);
        if (diff == null) throw new IllegalArgumentException("Difficulty must be Beginner, Intermediate, or Advanced.");
        if (repo.exerciseNameExists(name, target.exerciseId)) {
            throw new IllegalArgumentException(isNew ? "Exercise already exists." : "Exercise name already exists.");
        }
        target.name = name;
        target.muscleGroup = group;
        target.difficulty = diff;
        target.equipment = equip;
        target.description = desc;
    }

    private static String validatedRate(Map<String, String> b, String id) {
        String rate = RateTier.normalize(b.get("discountType"));
        if (rate == null) throw new IllegalArgumentException("Rate type must be Regular, Student, Senior, or PWD.");
        if (RateTier.forRecord(rate).needsId() && id.isEmpty()) {
            throw new IllegalArgumentException("ID number is required for " + rate + " rate.");
        }
        if (id.length() > 60) throw new IllegalArgumentException("ID number must be 60 characters or fewer.");
        return rate;
    }

    private void readAccount(User u, Map<String, String> b) {
        String un = b.getOrDefault("username", "").trim();
        String pw = b.getOrDefault("password", "").trim();
        String fn = b.getOrDefault("firstName", "").trim();
        String ln = b.getOrDefault("lastName", "").trim();
        String ct = b.getOrDefault("contactNo", "").trim();
        if (un.isEmpty() || fn.isEmpty() || ln.isEmpty() || ct.isEmpty() || "09".equals(ct)) {
            throw new IllegalArgumentException("Username, First Name, Last Name, and a valid Contact No. are required.");
        }
        if (!un.matches("[A-Za-z0-9_.-]{3,50}")) {
            throw new IllegalArgumentException("Username must be 3-50 characters using letters, numbers, '_', '.', or '-'.");
        }
        if (fn.length() > 60 || ln.length() > 60) {
            throw new IllegalArgumentException("First and Last Name must be 60 characters or fewer.");
        }
        if (!isValidPhone(ct)) {
            throw new IllegalArgumentException("Contact No. must be a valid phone number (7-15 digits).");
        }
        if ((u.userId == 0 || !pw.isEmpty()) && pw.length() < 4) {
            throw new IllegalArgumentException("Password must be at least 4 characters.");
        }
        if (repo.usernameExists(un, u.userId)) {
            throw new IllegalArgumentException("Username '" + un + "' is already taken.");
        }
        u.username = un;
        u.firstName = fn;
        u.lastName = ln;
        u.contactNo = ct;
    }

    private User readMember(User u, Map<String, String> b) {
        readAccount(u, b);
        String emName = b.getOrDefault("emergencyContactName", "").trim();
        String emPhone = b.getOrDefault("emergencyContactNo", "").trim();
        String bd = b.getOrDefault("birthdate", "").trim();
        String addr = b.getOrDefault("address", "").trim();
        String rawGender = b.getOrDefault("gender", "Male").trim();
        String level = normalizeFitnessLevel(b.getOrDefault("fitnessLevel", "Beginner"));
        String discountIdNo = b.getOrDefault("discountIdNo", "").trim();
        String goalRaw = b.getOrDefault("fitnessGoal", "Bulk").trim();
        if (emName.isEmpty() || emPhone.isEmpty() || "09".equals(emPhone)) {
            throw new IllegalArgumentException("Emergency Contact Name and Phone No. are required.");
        }
        if (emName.length() > 100) throw new IllegalArgumentException("Emergency Contact Name must be 100 characters or fewer.");
        if (!isValidPhone(emPhone)) throw new IllegalArgumentException("Emergency Contact No. must be a valid phone number (7-15 digits).");
        if (addr.length() > 255) throw new IllegalArgumentException("Address must be 255 characters or fewer.");
        if (level == null) throw new IllegalArgumentException("Fitness level must be Beginner, Intermediate, or Advanced.");
        u.discountType = validatedRate(b, discountIdNo);
        u.discountIdNo = RateTier.forRecord(u.discountType).needsId() ? discountIdNo : "";
        u.fitnessGoal = goalRaw.isEmpty() ? "Bulk" : normalizeFromList(goalRaw, VALID_GOALS);
        u.gender = rawGender.isEmpty() ? "Male" : normalizeFromList(rawGender, VALID_GENDERS);
        if (u.fitnessGoal == null) {
            throw new IllegalArgumentException("Workout goal must be Bulk, Cutting, or General Fitness.");
        }
        if (u.gender == null) {
            throw new IllegalArgumentException("Gender must be Male, Female, Other, or Prefer not to say.");
        }
        u.birthdate = null;
        if (!bd.isEmpty()) {
            try {
                u.birthdate = LocalDate.parse(bd);
                LocalDate today = LocalDate.now();
                if (u.birthdate.isAfter(today) || u.birthdate.isBefore(today.minusYears(120))) {
                    throw new IllegalArgumentException("Birthdate must be a valid past date within the last 120 years.");
                }
            } catch (DateTimeParseException ex) {
                throw new IllegalArgumentException("Birthdate must be in YYYY-MM-DD format.");
            }
        }
        u.role = "Member";
        u.address = addr;
        u.emergencyContactName = emName;
        u.emergencyContactNo = emPhone;
        u.fitnessLevel = level;
        return u;
    }

    private User readOperator(User u, Map<String, String> b) {
        readAccount(u, b);
        String password = b.getOrDefault("password", "").trim();
        if ((u.userId == 0 || !password.isEmpty()) && password.length() < 12) {
            throw new IllegalArgumentException("Operator passwords must be at least 12 characters.");
        }
        u.role = normalizeFromList(b.getOrDefault("role", "Staff"), new String[]{"Admin", "Staff"});
        if (u.role == null) throw new IllegalArgumentException("Operator role must be Admin or Staff.");
        return u;
    }
}
