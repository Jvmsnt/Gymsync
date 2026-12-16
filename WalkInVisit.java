import java.time.LocalDate;

public class WalkInVisit {
    public int walkinId;
    public String fullName;
    public String contactNo;
    public String discountType = "Regular";
    public String discountIdNo = "";
    public double feePaid;
    public LocalDate visitDate;
    public String timeIn;
    public String timeOut;
    public String notes;
    public Integer upgradedUserId;

    public boolean isCheckedIn() {
        return timeOut == null || timeOut.trim().isEmpty();
    }

    public boolean isUpgraded() {
        return upgradedUserId != null && upgradedUserId > 0;
    }
}
