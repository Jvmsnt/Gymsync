import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class MemberCheckIn {
    public int checkinId;
    public int userId;
    public String memberName;
    public LocalDate visitDate;
    public String timeIn;
    public String timeOut;
    public int workoutPlanId;
    public String planGoal;
    public String splitDayLabel;
    public List<StationReservation> reservations = new ArrayList<>();

    public boolean isCheckedIn() {
        return timeOut == null || timeOut.trim().isEmpty();
    }
}
