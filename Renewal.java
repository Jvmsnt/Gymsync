import java.time.LocalDate;

record Renewal(LocalDate start, LocalDate end, RateTier tier) {
    static Renewal preview(gymsyncapp.User member, gymsyncapp.Membership latest, LocalDate today) {
        LocalDate start = latest != null && latest.endDate != null && latest.endDate.isAfter(today)
                ? latest.endDate : today;
        return new Renewal(start, start.plusMonths(1), RateTier.forRecord(member.discountType));
    }

    String revision() {
        return start + "/" + end + "/" + tier.id + "/" + tier.monthly;
    }
}
