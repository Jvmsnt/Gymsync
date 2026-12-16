import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

record MembershipReport(int active, int expired, List<Expiry> expiring,
                        Map<YearMonth, Month> months, double revenue) {
    record Expiry(String name, LocalDate endDate, long days) {}
    record Month(int count, double revenue) {
        Month plus(Month other) {
            return new Month(count + other.count, revenue + other.revenue);
        }
    }

    static MembershipReport from(gymsyncapp.DataRepository repo, LocalDate today) {
        return summarize(repo.getMembers(), repo.getAllMemberships(), today);
    }

    static MembershipReport summarize(List<gymsyncapp.User> members,
                                      List<gymsyncapp.Membership> passes, LocalDate today) {
        Map<Integer, gymsyncapp.Membership> latest = new HashMap<>();
        Map<YearMonth, Month> months = new TreeMap<>(Comparator.reverseOrder());
        double revenue = 0;
        for (var pass : passes) {
            latest.merge(pass.userId, pass, java.util.function.BinaryOperator.maxBy(gymsyncapp.Membership.BY_END_DATE));
            revenue += pass.feePaid;
            if (pass.startDate != null) {
                months.merge(YearMonth.from(pass.startDate), new Month(1, pass.feePaid), Month::plus);
            }
        }

        int active = 0;
        List<Expiry> expiring = new ArrayList<>();
        for (var member : members) {
            var pass = latest.get(member.userId);
            if (pass == null || !"Active".equals(pass.getComputedStatus(today))) continue;
            active++;
            long days = pass.getDaysRemaining(today);
            if (days <= 7) expiring.add(new Expiry(member.getFullName(), pass.endDate, days));
        }
        return new MembershipReport(active, members.size() - active, List.copyOf(expiring),
                Collections.unmodifiableMap(months), revenue);
    }

    int total() { return active + expired; }

    String share(int count) {
        return total() == 0 ? "0%" : String.format(Locale.ROOT, "%.1f%%", count * 100.0 / total());
    }
}
