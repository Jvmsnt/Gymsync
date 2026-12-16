import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public class StationReservation {
    public int reservationId;
    public int checkinId;
    public int userId;
    public String memberName;
    public int exerciseId;
    public String exerciseName;
    public String stationName;
    public String muscleGroup;
    public String primaryMuscles;
    public String secondaryMuscles;
    public int sets;
    public String reps;
    public LocalDate visitDate;
    public int startMinute;
    public int endMinute;
    public int slotOrder;
    public boolean rotated;

    public static String formatMinute(int minuteOfDay) {
        int norm = ((minuteOfDay % 1440) + 1440) % 1440;
        return LocalTime.of(norm / 60, norm % 60).format(DateTimeFormatter.ofPattern("hh:mm a", Locale.US));
    }
}
