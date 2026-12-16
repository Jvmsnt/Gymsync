import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class WorkoutPlan {
    public int workoutPlanId;
    public int userId;
    public String planType; // "suggested" or "custom"
    public String goal;
    public LocalDate dateCreated;
    public List<WorkoutPlanExercise> exercises = new ArrayList<>();

    @Override
    public String toString() {
        String typeLabel = planType != null ? planType.toUpperCase(Locale.ROOT) : "PLAN";
        String dateLabel = dateCreated != null ? " (" + dateCreated + ")" : "";
        return "#" + workoutPlanId + " [" + typeLabel + "] " + goal + dateLabel;
    }
}
