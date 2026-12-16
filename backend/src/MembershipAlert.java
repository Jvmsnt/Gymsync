import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

record MembershipAlert(User member, String endDate, String status, String timeline) {
    static List<MembershipAlert> from(DataRepository repo, LocalDate today) {
        var latest = Membership.latestByMember(repo.getAllMemberships());
        List<MembershipAlert> alerts = new ArrayList<>();
        for (User member : repo.getMembers()) {
            var pass = latest.get(member.userId);
            if (pass == null) {
                alerts.add(new MembershipAlert(member, "None", "Expired", "No pass"));
                continue;
            }
            long days = pass.getDaysRemaining(today);
            if (days > 7) continue;
            boolean expired = days < 0;
            alerts.add(new MembershipAlert(member, pass.endDate.toString(),
                    expired ? "Expired" : "Expiring Soon",
                    expired ? -days + " days overdue" : days + " days remaining"));
        }
        return alerts;
    }
}
