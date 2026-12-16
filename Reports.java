import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

final class Reports {
    private Reports() {}

    private static GymsyncCodec.RawJson counts(Map<RateTier, Integer> totals) {
        return GymsyncCodec.obj("regular", totals.getOrDefault(RateTier.REGULAR, 0),
                "student", totals.getOrDefault(RateTier.STUDENT, 0),
                "senior", totals.getOrDefault(RateTier.SENIOR, 0),
                "pwd", totals.getOrDefault(RateTier.PWD, 0));
    }

    static GymsyncCodec.RawJson summary(gymsyncapp.DataRepository repo) {
        LocalDate today = LocalDate.now();
        var report = MembershipReport.from(repo, today);
        List<GymsyncCodec.RawJson> expSoon = new ArrayList<>();
        for (var row : report.expiring()) {
            expSoon.add(GymsyncCodec.obj("name", row.name(), "endDate", row.endDate().toString(), "days", row.days()));
        }
        List<GymsyncCodec.RawJson> monthlyArr = new ArrayList<>();
        report.months().forEach((month, stats) ->
                monthlyArr.add(GymsyncCodec.obj("month", month.toString(), "count", stats.count())));
        int walkInsToday = 0;
        int walkInsInside = 0;
        double walkInRevenueToday = 0.0;
        double walkInRevenueTotal = 0.0;
        var walkRates = new EnumMap<RateTier, Integer>(RateTier.class);
        for (gymsyncapp.WalkInVisit w : repo.getWalkIns()) {
            walkInRevenueTotal += w.feePaid;
            if (today.equals(w.visitDate)) {
                walkInsToday++;
                walkInRevenueToday += w.feePaid;
            }
            if (w.isCheckedIn()) walkInsInside++;
            walkRates.merge(RateTier.forRecord(w.discountType), 1, Integer::sum);
        }

        var currentMonth = report.months().get(YearMonth.from(today));
        double memberRevMonth = currentMonth == null ? 0 : currentMonth.revenue();

        var memberRates = new EnumMap<RateTier, Integer>(RateTier.class);
        for (var member : repo.getMembers()) {
            memberRates.merge(RateTier.forRecord(member.discountType), 1, Integer::sum);
        }

        int todayMemberCheckIns = 0;
        int activeFloorMembers = 0;
        for (gymsyncapp.MemberCheckIn ci : repo.getMemberCheckIns()) {
            if (today.equals(ci.visitDate)) {
                todayMemberCheckIns++;
                if (ci.isCheckedIn()) activeFloorMembers++;
            }
        }

        Map<Integer, Integer> exerciseUsage = new HashMap<>();
        for (gymsyncapp.WorkoutPlan wp : repo.getAllWorkoutPlans()) {
            for (gymsyncapp.WorkoutPlanExercise item : wp.exercises) {
                exerciseUsage.put(item.exerciseId, exerciseUsage.getOrDefault(item.exerciseId, 0) + 1);
            }
        }
        List<Map.Entry<Integer, Integer>> sortedUsage = new ArrayList<>(exerciseUsage.entrySet());
        sortedUsage.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        List<GymsyncCodec.RawJson> topExArr = new ArrayList<>();
        for (int i = 0; i < Math.min(6, sortedUsage.size()); i++) {
            int eid = sortedUsage.get(i).getKey();
            gymsyncapp.Exercise exObj = repo.getExerciseById(eid);
            if (exObj != null) {
                topExArr.add(GymsyncCodec.obj(
                        "exerciseId", exObj.exerciseId,
                        "name", exObj.name,
                        "muscleGroup", exObj.muscleGroup,
                        "primaryMuscles", exObj.getPrimaryMuscles(),
                        "secondaryMuscles", exObj.getSecondaryMuscles(),
                        "equipment", exObj.equipment,
                        "planCount", sortedUsage.get(i).getValue()
                ));
            }
        }

        return GymsyncCodec.obj(
                "totalMembers", report.total(),
                "activeCount", report.active(),
                "expiredCount", report.expired(),
                "expiring7Count", report.expiring().size(),
                "activeShare", report.share(report.active()),
                "expiredShare", report.share(report.expired()),
                "expiringSoon", GymsyncCodec.arr(expSoon),
                "monthlyRenewals", GymsyncCodec.arr(monthlyArr),
                "walkInsToday", walkInsToday,
                "walkInsInside", walkInsInside,
                "walkInRevenueToday", Math.round(walkInRevenueToday * 100.0) / 100.0,
                "walkInRevenueTotal", Math.round(walkInRevenueTotal * 100.0) / 100.0,
                "monthlyMemberRevenueTotal", Math.round(report.revenue() * 100.0) / 100.0,
                "monthlyMemberRevenueThisMonth", Math.round(memberRevMonth * 100.0) / 100.0,
                "memberRateCounts", counts(memberRates),
                "walkInRateCounts", counts(walkRates),
                "todayMemberCheckIns", todayMemberCheckIns,
                "activeFloorMembers", activeFloorMembers,
                "topExercises", GymsyncCodec.arr(topExArr)
        );
    }

    static String csv(gymsyncapp.DataRepository repo) {
        LocalDate today = LocalDate.now();
        var report = MembershipReport.from(repo, today);
        StringBuilder sb = new StringBuilder();
        sb.append("Report 1: Active vs Expired\nStatus,Members,Share\n");
        sb.append("Active,").append(report.active()).append(',').append(report.share(report.active())).append('\n');
        sb.append("Expired,").append(report.expired()).append(',').append(report.share(report.expired())).append('\n');

        sb.append("\nReport 2: Expiring Within 7 Days\nMember,End Date,Days\n");
        for (var row : report.expiring()) {
            sb.append(GymsyncCodec.csvCell(row.name())).append(',').append(row.endDate()).append(',').append(row.days()).append('\n');
        }

        sb.append("\nReport 3: Walk-In Guest Log\nID,Guest Name,Rate Tier,ID Number,Contact,Visit Date,Time In,Time Out,Fee Paid,Upgraded\n");
        for (gymsyncapp.WalkInVisit w : repo.getWalkIns()) {
            sb.append(w.walkinId).append(',')
                    .append(GymsyncCodec.csvCell(w.fullName)).append(',')
                    .append(GymsyncCodec.csvCell(w.discountType != null ? w.discountType : "Regular")).append(',')
                    .append(GymsyncCodec.csvCell(w.discountIdNo)).append(',')
                    .append(GymsyncCodec.csvCell(w.contactNo)).append(',')
                    .append(w.visitDate != null ? w.visitDate : "").append(',')
                    .append(GymsyncCodec.csvCell(w.timeIn)).append(',')
                    .append(GymsyncCodec.csvCell(w.timeOut)).append(',')
                    .append(String.format(Locale.ROOT, "%.2f", w.feePaid)).append(',')
                    .append(w.isUpgraded() ? "Yes (#" + w.upgradedUserId + ")" : "No").append('\n');
        }

        sb.append("\nReport 4: Monthly Pass Cycles & Revenue\nMonth,Cycles Issued,Revenue (PHP)\n");
        report.months().forEach((month, stats) ->
                sb.append(month).append(',').append(stats.count()).append(',')
                        .append(String.format(Locale.ROOT, "%.2f", stats.revenue())).append('\n'));

        sb.append("\nReport 5: Today's Member Check-Ins & Reserved Stations\nCheckIn ID,Pass ID,Member,Split Day,Time In,Time Out,Stations Reserved\n");
        for (gymsyncapp.MemberCheckIn ci : repo.getMemberCheckIns()) {
            if (!today.equals(ci.visitDate)) continue;
            sb.append(ci.checkinId).append(',')
                    .append(String.format(Locale.ROOT, "#%04d", ci.userId)).append(',')
                    .append(GymsyncCodec.csvCell(ci.memberName)).append(',')
                    .append(GymsyncCodec.csvCell(ci.splitDayLabel)).append(',')
                    .append(GymsyncCodec.csvCell(ci.timeIn)).append(',')
                    .append(GymsyncCodec.csvCell(ci.isCheckedIn() ? "Inside" : ci.timeOut)).append(',')
                    .append(ci.reservations != null ? ci.reservations.size() : 0).append('\n');
        }
        return sb.toString();
    }
}
