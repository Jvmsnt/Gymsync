import java.time.LocalDate;

public class User {
    public int userId;
    public String username;
    public String passwordHash;
    public String role; // "Admin", "Staff", "Member"
    public String firstName;
    public String lastName;
    public String contactNo;
    public LocalDate birthdate;
    public String gender;
    public String address;
    public String emergencyContactName;
    public String emergencyContactNo;
    public String fitnessLevel; // "Beginner", "Intermediate", "Advanced"
    public String discountType = "Regular"; // "Regular", "Student", "Senior", "PWD"
    public String discountIdNo = "";
    public String fitnessGoal = "Bulk"; // "Bulk", "Cutting", "General Fitness"
    public LocalDate dateRegistered;

    public String getFullName() {
        return firstName + " " + lastName;
    }

    public String getInitials() {
        String f = (firstName != null && !firstName.isEmpty()) ? firstName.substring(0, 1).toUpperCase() : "G";
        String l = (lastName != null && !lastName.isEmpty()) ? lastName.substring(0, 1).toUpperCase() : "S";
        return f + l;
    }

    User draft() {
        User u = new User();
        u.userId = this.userId;
        u.username = this.username;
        u.passwordHash = this.passwordHash;
        u.role = this.role;
        u.firstName = this.firstName;
        u.lastName = this.lastName;
        u.contactNo = this.contactNo;
        u.birthdate = this.birthdate;
        u.gender = this.gender;
        u.address = this.address;
        u.emergencyContactName = this.emergencyContactName;
        u.emergencyContactNo = this.emergencyContactNo;
        u.fitnessLevel = this.fitnessLevel;
        u.discountType = this.discountType;
        u.discountIdNo = this.discountIdNo;
        u.fitnessGoal = this.fitnessGoal;
        u.dateRegistered = this.dateRegistered;
        return u;
    }
}
