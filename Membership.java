import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;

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

    public String getComputedStatus(LocalDate referenceDate) {
        if (endDate == null) return "Expired";
        return !endDate.isBefore(referenceDate) ? "Active" : "Expired";
    }

    public long getDaysRemaining(LocalDate referenceDate) {
        if (endDate == null) return -999;
        return ChronoUnit.DAYS.between(referenceDate, endDate);
    }
}
