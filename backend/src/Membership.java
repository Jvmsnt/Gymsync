import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BinaryOperator;

public class Membership {
    static final Comparator<Membership> BY_END_DATE = Comparator
            .comparing((Membership m) -> m.endDate).thenComparingInt(m -> m.membershipId);

    public int membershipId;
    public int userId;
    public String discountType = "Regular";
    public String discountIdNo = "";
    public double feePaid = RateTier.REGULAR.monthly;
    public LocalDate startDate;
    public LocalDate endDate;

    static Map<Integer, Membership> latestByMember(List<Membership> passes) {
        Map<Integer, Membership> latest = new HashMap<>();
        var newer = BinaryOperator.maxBy(BY_END_DATE);
        for (var pass : passes) latest.merge(pass.userId, pass, newer);
        return latest;
    }

    public String getComputedStatus(LocalDate referenceDate) {
        if (endDate == null) return "Expired";
        return !endDate.isBefore(referenceDate) ? "Active" : "Expired";
    }

    public long getDaysRemaining(LocalDate referenceDate) {
        if (endDate == null) return -999;
        return ChronoUnit.DAYS.between(referenceDate, endDate);
    }
}
