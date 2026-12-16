import java.time.LocalDate;
import java.util.*;

final class ApiResponses {
    private final gymsyncapp.DataRepository repo;

    ApiResponses(gymsyncapp.DataRepository repo) {
        this.repo = repo;
    }

    GymsyncCodec.RawJson rates() {
        return GymsyncCodec.arr(Arrays.stream(RateTier.values()).map(tier -> GymsyncCodec.obj(
                "id", tier.id, "monthly", tier.monthly, "fee", tier.walkIn,
                "discount", tier.discount, "needsId", tier.needsId())).toList());
    }

    GymsyncCodec.RawJson memberDetail(gymsyncapp.User m, LocalDate today) {
        gymsyncapp.Membership latest = repo.getLatestMembership(m.userId);
        String status = latest != null ? latest.getComputedStatus(today) : "Expired";
        long days = latest != null ? latest.getDaysRemaining(today) : -999;
        String bal = latest != null ? (days >= 0 ? days + "d left" : Math.abs(days) + "d overdue") : "None";
        var renewal = Renewal.preview(m, latest, today);
        String rateType = renewal.tier().id;
        double monthlyFee = renewal.tier().monthly;
        double lastPaidFee = (latest != null && latest.feePaid > 0) ? latest.feePaid : monthlyFee;
        return GymsyncCodec.obj(
                "userId", m.userId,
                "username", m.username,
                "firstName", m.firstName,
                "lastName", m.lastName,
                "fullName", m.getFullName(),
                "initials", m.getInitials(),
                "contactNo", m.contactNo,
                "birthdate", m.birthdate != null ? m.birthdate.toString() : "",
                "gender", Objects.toString(m.gender, ""),
                "address", Objects.toString(m.address, ""),
                "emergencyContactName", Objects.toString(m.emergencyContactName, ""),
                "emergencyContactNo", Objects.toString(m.emergencyContactNo, ""),
                "fitnessLevel", m.fitnessLevel != null ? m.fitnessLevel : "Beginner",
                "fitnessGoal", m.fitnessGoal != null ? m.fitnessGoal : "Bulk",
                "discountType", rateType,
                "discountIdNo", Objects.toString(m.discountIdNo, ""),
                "monthlyFee", monthlyFee,
                "lastPaidFee", lastPaidFee,
                "startDate", latest != null ? latest.startDate.toString() : "N/A",
                "endDate", latest != null ? latest.endDate.toString() : "N/A",
                "status", status,
                "daysRemaining", days,
                "balanceLabel", bal,
                "renewalRevision", renewal.revision(),
                "nextRenewalStart", renewal.start().toString(),
                "nextRenewalEnd", renewal.end().toString()
        );
    }

    GymsyncCodec.RawJson user(gymsyncapp.User u) {
        return GymsyncCodec.obj(
                "userId", u.userId,
                "username", u.username,
                "role", u.role,
                "firstName", u.firstName,
                "lastName", u.lastName,
                "fullName", u.getFullName(),
                "contactNo", u.contactNo
        );
    }

    GymsyncCodec.RawJson exercise(gymsyncapp.Exercise x) {
        return GymsyncCodec.obj(
                "exerciseId", x.exerciseId,
                "name", x.name,
                "muscleGroup", x.muscleGroup,
                "primaryMuscles", x.getPrimaryMuscles(),
                "secondaryMuscles", x.getSecondaryMuscles(),
                "isMachine", x.requiresMachine(),
                "difficulty", x.difficulty,
                "equipment", x.equipment,
                "description", x.description
        );
    }

    GymsyncCodec.RawJson workoutPlan(gymsyncapp.WorkoutPlan wp) {
        List<GymsyncCodec.RawJson> exArr = new ArrayList<>();
        for (gymsyncapp.WorkoutPlanExercise item : wp.exercises) {
            gymsyncapp.Exercise exObj = repo.getExerciseById(item.exerciseId);
            exArr.add(GymsyncCodec.obj(
                    "exerciseId", item.exerciseId,
                    "exerciseName", item.exerciseName,
                    "muscleGroup", item.muscleGroup,
                    "primaryMuscles", exObj != null ? exObj.getPrimaryMuscles() : item.muscleGroup,
                    "secondaryMuscles", exObj != null ? exObj.getSecondaryMuscles() : "",
                    "isMachine", gymsyncapp.Exercise.isMachineEquipment(item.equipment),
                    "equipment", item.equipment,
                    "dayOfWeek", item.dayOfWeek,
                    "sets", item.sets,
                    "reps", item.reps
            ));
        }
        return GymsyncCodec.obj(
                "workoutPlanId", wp.workoutPlanId,
                "userId", wp.userId,
                "planType", wp.planType != null ? wp.planType : "suggested",
                "goal", wp.goal,
                "dateCreated", wp.dateCreated != null ? wp.dateCreated.toString() : "",
                "exercises", GymsyncCodec.arr(exArr)
        );
    }

    GymsyncCodec.RawJson stationReservation(gymsyncapp.StationReservation sr) {
        return GymsyncCodec.obj(
                "reservationId", sr.reservationId,
                "checkinId", sr.checkinId,
                "userId", sr.userId,
                "memberName", Objects.toString(sr.memberName, ""),
                "exerciseId", sr.exerciseId,
                "exerciseName", Objects.toString(sr.exerciseName, ""),
                "stationName", Objects.toString(sr.stationName, ""),
                "muscleGroup", Objects.toString(sr.muscleGroup, ""),
                "primaryMuscles", Objects.toString(sr.primaryMuscles, ""),
                "secondaryMuscles", Objects.toString(sr.secondaryMuscles, ""),
                "sets", sr.sets,
                "reps", Objects.toString(sr.reps, ""),
                "startMinute", sr.startMinute,
                "endMinute", sr.endMinute,
                "startTime", gymsyncapp.StationReservation.formatMinute(sr.startMinute),
                "endTime", gymsyncapp.StationReservation.formatMinute(sr.endMinute),
                "slotOrder", sr.slotOrder,
                "rotated", sr.rotated
        );
    }

    GymsyncCodec.RawJson checkIn(gymsyncapp.MemberCheckIn ci) {
        List<GymsyncCodec.RawJson> resArr = new ArrayList<>();
        for (gymsyncapp.StationReservation sr : ci.reservations) {
            resArr.add(stationReservation(sr));
        }
        return GymsyncCodec.obj(
                "checkinId", ci.checkinId,
                "userId", ci.userId,
                "memberName", Objects.toString(ci.memberName, ""),
                "visitDate", ci.visitDate != null ? ci.visitDate.toString() : "",
                "timeIn", Objects.toString(ci.timeIn, ""),
                "timeOut", Objects.toString(ci.timeOut, ""),
                "checkedIn", ci.isCheckedIn(),
                "workoutPlanId", ci.workoutPlanId,
                "planGoal", Objects.toString(ci.planGoal, ""),
                "splitDayLabel", Objects.toString(ci.splitDayLabel, ""),
                "reservations", GymsyncCodec.arr(resArr)
        );
    }

    GymsyncCodec.RawJson walkIn(gymsyncapp.WalkInVisit w) {
        return GymsyncCodec.obj(
                "walkinId", w.walkinId,
                "fullName", Objects.toString(w.fullName, ""),
                "contactNo", Objects.toString(w.contactNo, ""),
                "discountType", w.discountType != null ? w.discountType : "Regular",
                "discountIdNo", Objects.toString(w.discountIdNo, ""),
                "feePaid", w.feePaid,
                "visitDate", w.visitDate != null ? w.visitDate.toString() : "",
                "timeIn", Objects.toString(w.timeIn, ""),
                "timeOut", Objects.toString(w.timeOut, ""),
                "notes", Objects.toString(w.notes, ""),
                "checkedIn", w.isCheckedIn(),
                "upgradedUserId", w.upgradedUserId,
                "upgraded", w.isUpgraded()
        );
    }

    List<GymsyncCodec.RawJson> buildStationOccupancyList(List<gymsyncapp.StationReservation> floorResList, int nowMin) {
        Map<String, Boolean> stationMachineMap = new LinkedHashMap<>();
        for (gymsyncapp.Exercise exItem : repo.getAllExercises()) {
            String eq = exItem.equipment != null ? exItem.equipment.trim() : "";
            String label = eq.isEmpty() ? "Open Floor" : eq.replace("Machine: ", "").trim();
            boolean isMach = gymsyncapp.Exercise.isMachineEquipment(eq);
            stationMachineMap.merge(label, isMach, (a, b) -> a || b);
        }
        for (gymsyncapp.StationReservation sr : floorResList) {
            if (sr.stationName != null && !sr.stationName.trim().isEmpty()) {
                stationMachineMap.putIfAbsent(sr.stationName.trim(), true);
            }
        }

        Map<String, List<gymsyncapp.StationReservation>> byStation = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (var reservation : floorResList) {
            if (reservation.stationName == null) continue;
            byStation.computeIfAbsent(reservation.stationName, key -> new ArrayList<>()).add(reservation);
        }
        List<StationSnapshot> snapshots = new ArrayList<>();
        stationMachineMap.forEach((name, machine) ->
                snapshots.add(snapshot(name, machine, byStation.getOrDefault(name, List.of()), nowMin)));
        snapshots.sort(Comparator.comparing(StationSnapshot::status).thenComparing(StationSnapshot::stationName));

        List<GymsyncCodec.RawJson> out = new ArrayList<>(snapshots.size());
        for (StationSnapshot s : snapshots) {
            out.add(GymsyncCodec.obj(
                    "stationName", s.stationName,
                    "isMachine", s.isMachine,
                    "capacity", s.capacity,
                    "activeNow", s.activeNow,
                    "queuedSlots", s.queuedSlots,
                    "status", s.status.label,
                    "currentHolder", s.currentHolder,
                    "timeWindow", s.timeWindow
            ));
        }
        return out;
    }

    private enum Status {
        OCCUPIED("Occupied"), IN_USE("In Use"), SCHEDULED("Scheduled"), OPEN("Open");

        final String label;

        Status(String label) { this.label = label; }
    }

    private record StationSnapshot(String stationName, boolean isMachine, int capacity, int activeNow,
                                   int queuedSlots, Status status, String currentHolder, String timeWindow) {}

    private static StationSnapshot snapshot(String name, boolean machine,
                                            List<gymsyncapp.StationReservation> slots, int now) {
        int capacity = machine ? 1 : 4;
        int active = 0;
        int upcoming = 0;
        int earliestEnd = Integer.MAX_VALUE;
        gymsyncapp.StationReservation first = null;
        gymsyncapp.StationReservation next = null;
        for (var slot : slots) {
            if (slot.startMinute > now) {
                upcoming++;
                if (next == null || slot.startMinute < next.startMinute) next = slot;
            } else if (slot.endMinute > now) {
                active++;
                if (first == null) first = slot;
                earliestEnd = Math.min(earliestEnd, slot.endMinute);
            }
        }
        if (first != null) {
            String holder = first.memberName + (active == 1 ? "" : " +" + (active - 1));
            return new StationSnapshot(name, machine, capacity, active, active + upcoming,
                    active >= capacity ? Status.OCCUPIED : Status.IN_USE, holder, window(first.startMinute, earliestEnd));
        }
        if (next != null) {
            return new StationSnapshot(name, machine, capacity, 0, upcoming, Status.SCHEDULED,
                    "Next: " + next.memberName, window(next.startMinute, next.endMinute));
        }
        return new StationSnapshot(name, machine, capacity, 0, 0, Status.OPEN, "", "");
    }

    private static String window(int start, int end) {
        return gymsyncapp.StationReservation.formatMinute(start) + " - " + gymsyncapp.StationReservation.formatMinute(end);
    }
}
