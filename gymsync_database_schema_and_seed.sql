-- ============================================================================
-- GYMSYNC: Gym Membership and Workout Plan Management System
-- Database Schema, Views, Seed Data, and Report Queries (MySQL 8.0+ Ready)
-- Prepared for:
--   Musnit, Jhan Vince Aaron (Project Manager / DB Schema & Exercise Data)
--   Teston, Christian (Developer / JDBC & Business Logic)
--   Barizo, MikeAndrew (QA Tester / Verification & Reporting)
--   Texon, Broderick (UI/UX Designer / Java Swing Layouts)
-- ============================================================================

CREATE DATABASE IF NOT EXISTS gymsync
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;
USE gymsync;

SET FOREIGN_KEY_CHECKS = 0;

-- Drop existing tables in reverse dependency order for clean re-initialization
DROP VIEW IF EXISTS vw_member_status;
DROP TABLE IF EXISTS StationReservation;
DROP TABLE IF EXISTS MemberCheckIn;
DROP TABLE IF EXISTS WalkInVisit;
DROP TABLE IF EXISTS WorkoutPlanExercise;
DROP TABLE IF EXISTS WorkoutPlan;
DROP TABLE IF EXISTS Membership;
DROP TABLE IF EXISTS Exercise;
DROP TABLE IF EXISTS User;

SET FOREIGN_KEY_CHECKS = 1;

-- ============================================================================
-- 1. TABLE DEFINITIONS (5 Core Entities from Proposal Section 7)
-- ============================================================================

-- 1.1 User Entity
-- Stores Admin, Staff, and Member accounts in a single unified table.
-- Member-only fields (birthdate, emergency_contact_name, emergency_contact_no,
-- fitness_level) are populated when role = 'Member'.
CREATE TABLE User (
    user_id                INT          AUTO_INCREMENT PRIMARY KEY,
    username               VARCHAR(50)  NOT NULL UNIQUE,
    password_hash          VARCHAR(255) NOT NULL, -- PBKDF2-HMAC-SHA256 or legacy SHA-256 hex digest
    role                   VARCHAR(15)  NOT NULL CHECK (role IN ('Admin', 'Staff', 'Member')),
    first_name             VARCHAR(60)  NOT NULL,
    last_name              VARCHAR(60)  NOT NULL,
    contact_no             VARCHAR(25)  NOT NULL,
    birthdate              DATE         NULL,
    gender                 VARCHAR(20)  NULL,
    address                VARCHAR(255) NULL,
    emergency_contact_name VARCHAR(100) NULL,
    emergency_contact_no   VARCHAR(25)  NULL,
    fitness_level          VARCHAR(20)  NULL CHECK (fitness_level IN ('Beginner', 'Intermediate', 'Advanced') OR fitness_level IS NULL),
    discount_type          VARCHAR(20)  NOT NULL DEFAULT 'Regular' CHECK (discount_type IN ('Regular', 'Student', 'Senior', 'PWD')),
    discount_id_no         VARCHAR(60)  NULL,
    fitness_goal           VARCHAR(30)  NULL DEFAULT 'Bulk',
    date_registered        DATE         NOT NULL DEFAULT (CURRENT_DATE)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 1.2 Membership Entity
-- Tracks month-to-month membership periods for each Member.
-- Active/Expired status is dynamically computed from the latest end_date.
CREATE TABLE Membership (
    membership_id          INT           AUTO_INCREMENT PRIMARY KEY,
    user_id                INT           NOT NULL,
    discount_type          VARCHAR(20)   NOT NULL DEFAULT 'Regular' CHECK (discount_type IN ('Regular', 'Student', 'Senior', 'PWD')),
    discount_id_no         VARCHAR(60)   NULL,
    fee_paid               DECIMAL(10,2) NOT NULL DEFAULT 1000.00,
    start_date             DATE          NOT NULL,
    end_date               DATE          NOT NULL,
    CONSTRAINT fk_membership_user
        FOREIGN KEY (user_id) REFERENCES User(user_id)
        ON DELETE CASCADE,
    CONSTRAINT chk_membership_dates
        CHECK (end_date >= start_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 1.3 Exercise Entity
-- Master exercise library managed by Administrators and used by Workout Plans.
CREATE TABLE Exercise (
    exercise_id            INT          AUTO_INCREMENT PRIMARY KEY,
    name                   VARCHAR(100) NOT NULL UNIQUE,
    muscle_group           VARCHAR(40)  NOT NULL, -- Chest, Back, Legs, Shoulders, Arms, Core, Full Body
    difficulty             VARCHAR(20)  NOT NULL CHECK (difficulty IN ('Beginner', 'Intermediate', 'Advanced')),
    equipment              VARCHAR(80)  NOT NULL, -- Bodyweight, Dumbbells, Barbell, Machine: ...
    description            TEXT         NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 1.4 WorkoutPlan Entity
-- Header table for either rule-based ('suggested') or member-built ('custom') plans.
CREATE TABLE WorkoutPlan (
    workout_plan_id        INT          AUTO_INCREMENT PRIMARY KEY,
    user_id                INT          NOT NULL,
    plan_type              VARCHAR(20)  NOT NULL CHECK (plan_type IN ('suggested', 'custom')),
    goal                   VARCHAR(120) NOT NULL, -- Weight Loss, Muscle Gain, General Fitness, Strength
    date_created           DATE         NOT NULL DEFAULT (CURRENT_DATE),
    CONSTRAINT fk_workoutplan_user
        FOREIGN KEY (user_id) REFERENCES User(user_id)
        ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 1.5 WorkoutPlanExercise Entity
-- Associative detail rows mapping Exercises to specific days, sets, and reps in a WorkoutPlan.
CREATE TABLE WorkoutPlanExercise (
    id                     INT         AUTO_INCREMENT PRIMARY KEY,
    workout_plan_id        INT         NOT NULL,
    exercise_id            INT         NOT NULL,
    day_of_week            VARCHAR(20) NOT NULL, -- Monday, Tuesday, Wednesday, Thursday, Friday, Saturday, Sunday
    sets                   INT         NOT NULL CHECK (sets >= 1 AND sets <= 20),
    reps                   VARCHAR(25) NOT NULL, -- e.g. '10-12', '15', '30 sec'
    CONSTRAINT fk_wpe_plan
        FOREIGN KEY (workout_plan_id) REFERENCES WorkoutPlan(workout_plan_id)
        ON DELETE CASCADE,
    CONSTRAINT fk_wpe_exercise
        FOREIGN KEY (exercise_id) REFERENCES Exercise(exercise_id)
        ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 1.6 WalkInVisit Entity
-- Tracks non-monthly walk-in day passes (no User account required), with rate discount & upgrade link.
CREATE TABLE WalkInVisit (
    walkin_id        INT           AUTO_INCREMENT PRIMARY KEY,
    full_name        VARCHAR(120)  NOT NULL,
    contact_no       VARCHAR(25)   NULL,
    discount_type    VARCHAR(20)   NOT NULL DEFAULT 'Regular' CHECK (discount_type IN ('Regular', 'Student', 'Senior', 'PWD')),
    discount_id_no   VARCHAR(60)   NULL,
    fee_paid         DECIMAL(10,2) NOT NULL DEFAULT 100.00,
    visit_date       DATE          NOT NULL DEFAULT (CURRENT_DATE),
    time_in          VARCHAR(20)   NOT NULL,
    time_out         VARCHAR(20)   NULL,
    notes            VARCHAR(255)  NULL,
    upgraded_user_id INT           NULL,
    CONSTRAINT fk_walkin_upgraded_user
        FOREIGN KEY (upgraded_user_id) REFERENCES User(user_id)
        ON DELETE SET NULL,
    CONSTRAINT chk_walkin_fee
        CHECK (fee_paid >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 1.7 MemberCheckIn Entity
-- Logs front-desk member arrivals, today's split assignment, and departure time.
CREATE TABLE MemberCheckIn (
    checkin_id       INT          AUTO_INCREMENT PRIMARY KEY,
    user_id          INT          NOT NULL,
    visit_date       DATE         NOT NULL DEFAULT (CURRENT_DATE),
    time_in          VARCHAR(20)  NOT NULL,
    time_out         VARCHAR(20)  NULL,
    workout_plan_id  INT          NULL,
    plan_goal        VARCHAR(120) NULL,
    split_day_label  VARCHAR(20)  NOT NULL,
    CONSTRAINT fk_checkin_user
        FOREIGN KEY (user_id) REFERENCES User(user_id)
        ON DELETE CASCADE,
    CONSTRAINT fk_checkin_plan
        FOREIGN KEY (workout_plan_id) REFERENCES WorkoutPlan(workout_plan_id)
        ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 1.8 StationReservation Entity
-- Reserves conflict-free exercise station time slots so checked-in members transition continuously.
CREATE TABLE StationReservation (
    reservation_id   INT          AUTO_INCREMENT PRIMARY KEY,
    checkin_id       INT          NOT NULL,
    user_id          INT          NOT NULL,
    exercise_id      INT          NOT NULL,
    station_name     VARCHAR(100) NOT NULL,
    sets             INT          NOT NULL,
    reps             VARCHAR(25)  NOT NULL,
    visit_date       DATE         NOT NULL DEFAULT (CURRENT_DATE),
    start_minute     INT          NOT NULL,
    end_minute       INT          NOT NULL,
    slot_order       INT          NOT NULL,
    rotated          TINYINT(1)   NOT NULL DEFAULT 0,
    CONSTRAINT fk_res_checkin
        FOREIGN KEY (checkin_id) REFERENCES MemberCheckIn(checkin_id)
        ON DELETE CASCADE,
    CONSTRAINT fk_res_user
        FOREIGN KEY (user_id) REFERENCES User(user_id)
        ON DELETE CASCADE,
    CONSTRAINT fk_res_exercise
        FOREIGN KEY (exercise_id) REFERENCES Exercise(exercise_id)
        ON DELETE RESTRICT,
    CONSTRAINT chk_res_minutes
        CHECK (end_minute >= start_minute)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Indexes for fast (<5 second) Front Desk lookups and reporting
CREATE INDEX idx_user_role_name ON User(role, last_name, first_name);
CREATE INDEX idx_membership_user_end ON Membership(user_id, end_date);
CREATE INDEX idx_exercise_filter ON Exercise(difficulty, equipment, muscle_group);
CREATE INDEX idx_workoutplan_user ON WorkoutPlan(user_id, date_created);
CREATE INDEX idx_wpe_plan_day ON WorkoutPlanExercise(workout_plan_id, day_of_week);
CREATE INDEX idx_walkin_date ON WalkInVisit(visit_date, walkin_id);
CREATE INDEX idx_checkin_user_date ON MemberCheckIn(user_id, visit_date);
CREATE INDEX idx_res_date_time ON StationReservation(visit_date, start_minute, end_minute);

-- ============================================================================
-- 2. DYNAMIC STATUS VIEW (vw_member_status)
-- Computes Active vs. Expired from the latest Membership.end_date
-- ============================================================================
CREATE OR REPLACE VIEW vw_member_status AS
SELECT
    u.user_id,
    u.username,
    u.first_name,
    u.last_name,
    u.contact_no,
    u.fitness_level,
    u.discount_type,
    u.discount_id_no,
    u.fitness_goal,
    u.emergency_contact_name,
    u.emergency_contact_no,
    u.date_registered,
    m.membership_id AS latest_membership_id,
    m.start_date    AS latest_start_date,
    m.end_date      AS latest_end_date,
    CASE
        WHEN m.end_date IS NOT NULL AND m.end_date >= CURDATE() THEN 'Active'
        ELSE 'Expired'
    END AS computed_status,
    DATEDIFF(m.end_date, CURDATE()) AS days_remaining
FROM User u
LEFT JOIN Membership m
    ON m.membership_id = (
        SELECT m2.membership_id
        FROM Membership m2
        WHERE m2.user_id = u.user_id
        ORDER BY m2.end_date DESC, m2.membership_id DESC
        LIMIT 1
    )
WHERE u.role = 'Member';

-- ============================================================================
-- 3. SEED DATA: USERS (Admin, Staff, and Sample Gym Members)
-- Default Credentials (SHA-256 hashed):
--   Admin  -> username: admin      | password: admin123
--   Staff  -> username: staff      | password: staff123
--   Member -> username: carlos_m   | password: member123 (Active)
--   Member -> username: angela_r   | password: member123 (Expiring in 4 days)
--   Member -> username: mark_d     | password: member123 (Expired)
--   Member -> username: sofia_l    | password: member123 (Active Beginner)
--   Member -> username: kevin_t    | password: member123 (Expired Beginner)
--   Member -> username: hannah_g   | password: member123 (Expiring in 2 days)
-- ============================================================================

INSERT INTO User (
    user_id, username, password_hash, role, first_name, last_name, contact_no,
    birthdate, gender, address, emergency_contact_name, emergency_contact_no,
    fitness_level, discount_type, discount_id_no, fitness_goal, date_registered
) VALUES
(1, 'admin', '240be518fabd2724ddb6f04eeb1da5967448d7e831c08c8fa822809f74c720a9', 'Admin', 'Jhan Vince', 'Musnit', '0917-555-0101',
 '2001-04-12', 'Male', 'Imus, Cavite', 'Elena Musnit', '0917-555-0199', NULL, 'Regular', NULL, 'Bulk', '2026-01-10'),
(2, 'staff', '10176e7b7b24d317acfcf8d2064cfd2f24e154f7b5a96603077d5ef813d6a6b6', 'Staff', 'Christian', 'Teston', '0918-555-0102',
 '2002-08-23', 'Male', 'Bacoor, Cavite', 'Roberto Teston', '0918-555-0198', NULL, 'Regular', NULL, 'Bulk', '2026-01-15'),
(3, 'carlos_m', '5600376e863d2f57a053518f324ad3840b0bc2348b573af281a7b7cbe7a228c6', 'Member', 'Carlos', 'Mendoza', '0919-555-0201',
 '1999-05-14', 'Male', 'Bayan Luma, Imus, Cavite', 'Maria Mendoza', '0919-555-0299', 'Beginner', 'Regular', NULL, 'Cutting', '2026-08-10'),
(4, 'angela_r', '5600376e863d2f57a053518f324ad3840b0bc2348b573af281a7b7cbe7a228c6', 'Member', 'Angela', 'Reyes', '0920-555-0202',
 '2003-11-02', 'Female', 'Tanzang Luma, Imus, Cavite', 'Liza Reyes', '0920-555-0298', 'Intermediate', 'Regular', NULL, 'Bulk', '2026-09-01'),
(5, 'mark_d', '5600376e863d2f57a053518f324ad3840b0bc2348b573af281a7b7cbe7a228c6', 'Member', 'Mark', 'Dela Cruz', '0921-555-0203',
 '1997-02-19', 'Male', 'Anabu I-C, Imus, Cavite', 'Ramon Dela Cruz', '0921-555-0297', 'Beginner', 'Regular', NULL, 'Bulk', '2026-07-15'),
(6, 'sofia_l', '5600376e863d2f57a053518f324ad3840b0bc2348b573af281a7b7cbe7a228c6', 'Member', 'Sofia', 'Lim', '0922-555-0204',
 '2004-07-30', 'Female', 'Bucandala, Imus, Cavite', 'Grace Lim', '0922-555-0296', 'Beginner', 'Student', '2024-00418-IC-0', 'Cutting', '2026-10-12'),
(7, 'kevin_t', '5600376e863d2f57a053518f324ad3840b0bc2348b573af281a7b7cbe7a228c6', 'Member', 'Kevin', 'Torres', '0923-555-0205',
 '1995-12-08', 'Male', 'Palico IV, Imus, Cavite', 'Diana Torres', '0923-555-0295', 'Advanced', 'PWD', 'PWD-0421-311', 'Bulk', '2026-06-20'),
(8, 'hannah_g', '5600376e863d2f57a053518f324ad3840b0bc2348b573af281a7b7cbe7a228c6', 'Member', 'Hannah', 'Garcia', '0924-555-0206',
 '1963-09-25', 'Female', 'Medicion I-A, Imus, Cavite', 'Noel Garcia', '0924-555-0294', 'Beginner', 'Senior', 'OSCA-11809', 'General Fitness', '2026-09-28');

-- ============================================================================
-- 4. SEED DATA: MEMBERSHIPS (Historical + Current/Expiring/Expired Records)
-- Relative to current date so Active, Expiring Soon (<=7 days), and Expired
-- statuses are always demonstrable during QA testing.
-- ============================================================================

INSERT INTO Membership (membership_id, user_id, discount_type, discount_id_no, fee_paid, start_date, end_date) VALUES
-- Carlos Mendoza: renewed twice, currently ACTIVE (expires in 18 days)
(1,  3, 'Regular', NULL,             1000.00, DATE_SUB(CURDATE(), INTERVAL 72 DAY), DATE_SUB(CURDATE(), INTERVAL 42 DAY)),
(2,  3, 'Regular', NULL,             1000.00, DATE_SUB(CURDATE(), INTERVAL 42 DAY), DATE_SUB(CURDATE(), INTERVAL 12 DAY)),
(3,  3, 'Regular', NULL,             1000.00, DATE_SUB(CURDATE(), INTERVAL 12 DAY), DATE_ADD(CURDATE(), INTERVAL 18 DAY)),
-- Angela Reyes: renewed once, EXPIRING SOON (expires in 4 days)
(4,  4, 'Regular', NULL,             1000.00, DATE_SUB(CURDATE(), INTERVAL 56 DAY), DATE_SUB(CURDATE(), INTERVAL 26 DAY)),
(5,  4, 'Regular', NULL,             1000.00, DATE_SUB(CURDATE(), INTERVAL 26 DAY), DATE_ADD(CURDATE(), INTERVAL 4 DAY)),
-- Mark Dela Cruz: EXPIRED 9 days ago (appears in Front Desk Expired Alert List)
(6,  5, 'Regular', NULL,             1000.00, DATE_SUB(CURDATE(), INTERVAL 69 DAY), DATE_SUB(CURDATE(), INTERVAL 39 DAY)),
(7,  5, 'Regular', NULL,             1000.00, DATE_SUB(CURDATE(), INTERVAL 39 DAY), DATE_SUB(CURDATE(), INTERVAL 9 DAY)),
-- Sofia Lim: Student rate (15% off = P850), ACTIVE (expires in 22 days)
(8,  6, 'Student', '2024-00418-IC-0', 850.00,  DATE_SUB(CURDATE(), INTERVAL 8 DAY),  DATE_ADD(CURDATE(), INTERVAL 22 DAY)),
-- Kevin Torres: PWD rate (20% off = P800), EXPIRED 15 days ago
(9,  7, 'PWD',     'PWD-0421-311',   800.00,  DATE_SUB(CURDATE(), INTERVAL 45 DAY), DATE_SUB(CURDATE(), INTERVAL 15 DAY)),
-- Hannah Garcia: Senior rate (20% off = P800), EXPIRING SOON (expires in 2 days)
(10, 8, 'Senior',  'OSCA-11809',     800.00,  DATE_SUB(CURDATE(), INTERVAL 28 DAY), DATE_ADD(CURDATE(), INTERVAL 2 DAY));

-- ============================================================================
-- 5. SEED DATA: EXERCISE LIBRARY (32 Exercises Including 21 Gym Machines)
-- ============================================================================

INSERT INTO Exercise (exercise_id, name, muscle_group, difficulty, equipment, description) VALUES
(1, 'Lat Pulldown Machine', 'Back', 'Beginner', 'Machine: Lat Pulldown Station', 'Sit tall with thighs secured under pads; pull wide bar smoothly down to upper chest while squeezing lats.'),
(2, 'Seated Cable Row Machine', 'Back', 'Beginner', 'Machine: Seated Cable Row Station', 'Brace feet on platform, keep spine neutral, and pull V-handle to midsection while retracting shoulder blades.'),
(3, 'Assisted Pull-Up Machine', 'Back', 'Beginner', 'Machine: Assisted Dip & Chin-Up Machine', 'Kneel on counter-weighted pad, grip overhead handles, and pull chin above bar with controlled tempo.'),
(4, 'Seated Chest Press Machine', 'Chest', 'Beginner', 'Machine: Converging Chest Press Machine', 'Adjust seat so handles align with mid-chest; press forward until arms extend without locking elbows.'),
(5, 'Pec Deck Butterfly Machine', 'Chest', 'Beginner', 'Machine: Pec Deck Fly Station', 'Sit with back flat against pad and bring padded arms together in front of chest in a wide arc.'),
(6, 'Incline Smith Machine Press', 'Chest', 'Intermediate', 'Machine: Angled Smith Machine', 'Set bench to 30 degrees inside Smith Machine; unlatch bar, lower to upper chest, and press up.'),
(7, '45° Leg Press Machine', 'Legs', 'Beginner', 'Machine: 45-Degree Leg Press Sled', 'Place feet shoulder-width on sled platform, release safety catches, lower until knees reach 90°, and drive up.'),
(8, 'Seated Leg Extension Machine', 'Legs', 'Beginner', 'Machine: Quad Extension Machine', 'Align knee joint with machine pivot, hook ankles behind roller pad, and extend legs until straight.'),
(9, 'Lying Hamstring Curl Machine', 'Legs', 'Beginner', 'Machine: Prone Leg Curl Machine', 'Lie face down with roller pad just above heels; curl legs up toward glutes and lower slowly.'),
(10, 'Standing Calf Raise Machine', 'Legs', 'Beginner', 'Machine: Standing Calf Machine', 'Place shoulders under pads and balls of feet on step; rise onto toes for full calf contraction.'),
(11, 'Hack Squat Machine', 'Legs', 'Intermediate', 'Machine: Linear Hack Squat Sled', 'Rest back against angled carriage pad, unlock safety handles, squat to parallel, and drive through heels.'),
(12, 'Seated Shoulder Press Machine', 'Shoulders', 'Beginner', 'Machine: Overhead Press Machine', 'Sit upright with handles at ear level and press overhead smoothly without arching lower back.'),
(13, 'Rear Delt Reverse Fly Machine', 'Shoulders', 'Beginner', 'Machine: Rear Delt / Pec Deck Machine', 'Face the pad with chest supported, grasp outer handles, and sweep arms back to target rear deltoids.'),
(14, 'Cable Lateral Raise', 'Shoulders', 'Intermediate', 'Machine: Dual Adjustable Pulley Tower', 'Stand beside low pulley, grasp D-handle, and raise arm out to shoulder height with a slight elbow bend.'),
(15, 'Cable Rope Tricep Pushdown', 'Arms', 'Beginner', 'Machine: High Pulley Cable Station', 'Pin elbows to sides, grip rope attachment, and extend forearms downward until triceps fully contract.'),
(16, 'Seated Preacher Curl Machine', 'Arms', 'Beginner', 'Machine: Bicep Preacher Curl Machine', 'Rest upper arms flat on angled preacher pad, grasp handles, and curl upward with full control.'),
(17, 'Low-Pulley Cable Bicep Curl', 'Arms', 'Beginner', 'Machine: Low Pulley Cable Station', 'Stand tall facing low pulley with EZ-curl bar attachment and curl toward shoulders while keeping elbows fixed.'),
(18, 'Captain''s Chair Knee Raise', 'Core', 'Beginner', 'Machine: Captain''s Chair / Roman Chair', 'Support body on forearm pads with back pressed against support and raise knees toward chest.'),
(19, 'Seated Ab Crunch Machine', 'Core', 'Beginner', 'Machine: Abdominal Crunch Machine', 'Grip top handles, brace core, and curl torso forward against resistance pad without pulling with arms.'),
(20, 'Treadmill Incline Power Walk / Jog', 'Full Body', 'Beginner', 'Machine: Motorized Gym Treadmill', 'Set incline to 4–8% at a brisk walking or jogging pace to burn calories and condition the lower body.'),
(21, 'Stationary Rowing Ergometer', 'Full Body', 'Beginner', 'Machine: Indoor Concept Rower', 'Drive with legs first, hinge back slightly, and pull handle to lower ribs in a smooth continuous rhythm.'),
(22, 'Push-Up', 'Chest', 'Beginner', 'Bodyweight', 'Keep body in a straight plank line, lower chest to floor, and press back up.'),
(23, 'Bodyweight Air Squat', 'Legs', 'Beginner', 'Bodyweight', 'Stand shoulder-width apart, sit hips back and down keeping chest upright, then stand.'),
(24, 'Forward Walking Lunge', 'Legs', 'Beginner', 'Bodyweight', 'Step forward with one leg, lower hips until both knees form 90-degree angles, push back.'),
(25, 'Forearm Plank Hold', 'Core', 'Beginner', 'Bodyweight', 'Hold a rigid straight-body position supported on forearms and toes with braced core.'),
(26, 'Bicycle Crunches', 'Core', 'Beginner', 'Bodyweight', 'Lie on back, alternate touching elbow to opposite knee while extending the other leg.'),
(27, 'Dumbbell Goblet Squat', 'Legs', 'Beginner', 'Dumbbells', 'Hold one dumbbell vertically at chest height and perform a controlled full squat.'),
(28, 'Flat Dumbbell Chest Press', 'Chest', 'Beginner', 'Dumbbells', 'Lie on flat bench and press dumbbells from chest level up until arms are extended.'),
(29, 'One-Arm Dumbbell Row', 'Back', 'Beginner', 'Dumbbells', 'Support one hand on bench, keep back flat, and pull dumbbell toward hip crease.'),
(30, 'Seated Dumbbell Shoulder Press', 'Shoulders', 'Beginner', 'Dumbbells', 'Sit upright on bench and press dumbbells overhead without arching the lower back.'),
(31, 'Alternating Dumbbell Bicep Curl', 'Arms', 'Beginner', 'Dumbbells', 'Stand tall with elbows tucked at sides and curl dumbbells upward with full control.'),
(32, 'Barbell Bench Press', 'Chest', 'Intermediate', 'Barbell', 'Lie on flat bench, unrack barbell, lower with control to mid-chest, and press upward.');

-- ============================================================================
-- 6. SEED DATA: WORKOUT PLANS & WORKOUT PLAN EXERCISES
-- ============================================================================

INSERT INTO WorkoutPlan (workout_plan_id, user_id, plan_type, goal, date_created) VALUES
(1, 3, 'suggested', 'Cutting (Beginner - 3 Days - Full Gym)', DATE_SUB(CURDATE(), INTERVAL 10 DAY)),
(2, 6, 'suggested', 'Cutting (Beginner - 3 Days - Full Gym)', DATE_SUB(CURDATE(), INTERVAL 7 DAY)),
(3, 4, 'custom',    'Bulk (Intermediate - 3 Days - Full Gym)', DATE_SUB(CURDATE(), INTERVAL 14 DAY));

INSERT INTO WorkoutPlanExercise (workout_plan_id, exercise_id, day_of_week, sets, reps) VALUES
-- Plan 1: Carlos Mendoza (Beginner Suggested Plan - 3 Days - Dumbbells/Bodyweight)
(1, 27, 'Monday',    3, '12-15'), -- Dumbbell Goblet Squat
(1, 28, 'Monday',    3, '12-15'), -- Flat Dumbbell Chest Press
(1, 25, 'Monday',    3, '30 sec'), -- Forearm Plank Hold
(1, 29, 'Wednesday', 3, '12-15'), -- One-Arm Dumbbell Row
(1, 30, 'Wednesday', 3, '12-15'), -- Seated Dumbbell Shoulder Press
(1, 26, 'Wednesday', 3, '15'),    -- Bicycle Crunches
(1, 24, 'Friday',    3, '12 each leg'), -- Forward Walking Lunge
(1, 31, 'Friday',    3, '12-15'), -- Alternating Dumbbell Bicep Curl
(1, 22, 'Friday',    3, '10-12'), -- Push-Up

-- Plan 2: Sofia Lim (Beginner Suggested Plan - 3 Days Full Gym)
(2, 7,  'Monday',    3, '10-12'), -- 45° Leg Press Machine
(2, 4,  'Monday',    3, '10-12'), -- Seated Chest Press Machine
(2, 25, 'Monday',    3, '30 sec'), -- Forearm Plank Hold
(2, 1,  'Wednesday', 3, '10-12'), -- Lat Pulldown Machine
(2, 12, 'Wednesday', 3, '10-12'), -- Seated Shoulder Press Machine
(2, 19, 'Wednesday', 3, '12-15'), -- Seated Ab Crunch Machine
(2, 27, 'Friday',    3, '10-12'), -- Dumbbell Goblet Squat
(2, 2,  'Friday',    3, '10-12'), -- Seated Cable Row Machine
(2, 20, 'Friday',    1, '15 min'), -- Treadmill Incline Power Walk / Jog

-- Plan 3: Angela Reyes (Custom Plan - Intermediate)
(3, 11, 'Monday',    4, '8-10'),  -- Hack Squat Machine
(3, 9,  'Monday',    4, '10-12'), -- Lying Hamstring Curl Machine
(3, 32, 'Wednesday', 4, '8-10'),  -- Barbell Bench Press
(3, 1,  'Wednesday', 4, '10-12'), -- Lat Pulldown Machine
(3, 7,  'Friday',    4, '10-12'), -- 45° Leg Press Machine
(3, 14, 'Friday',    3, '12-15'); -- Cable Lateral Raise

-- ============================================================================
-- 7. SEED DATA: WALK-IN GUEST VISITS
-- ============================================================================

INSERT INTO WalkInVisit (walkin_id, full_name, contact_no, discount_type, discount_id_no, fee_paid, visit_date, time_in, time_out, notes, upgraded_user_id) VALUES
(1, 'Rafael Santos',    NULL, 'Regular', NULL,             100.00, CURDATE(),                    '08:15 AM', NULL,       NULL, NULL),
(2, 'Bea Navarro',      NULL, 'Student', 'STU-2026-119',   85.00,  CURDATE(),                    '07:05 AM', '08:40 AM', NULL, NULL),
(3, 'Jericho Bautista', NULL, 'Senior',  'OSCA-44102',     80.00,  DATE_SUB(CURDATE(), INTERVAL 1 DAY), '05:30 PM', '07:10 PM', NULL, NULL),
(4, 'Camille Aquino',   NULL, 'PWD',     'PWD-0421-883',   80.00,  DATE_SUB(CURDATE(), INTERVAL 2 DAY), '06:20 PM', '07:55 PM', NULL, NULL);

-- ============================================================================
-- 8. STANDARD REPORT QUERIES (Proposal Section 4 & Section 6)
-- ============================================================================

-- REPORT A: Active vs. Expired Members Summary
-- SELECT computed_status, COUNT(*) AS member_count FROM vw_member_status GROUP BY computed_status;

-- REPORT B: Memberships Expiring Within 7 Days
-- SELECT user_id, first_name, last_name, contact_no, latest_end_date, days_remaining
-- FROM vw_member_status
-- WHERE computed_status = 'Active' AND days_remaining BETWEEN 0 AND 7
-- ORDER BY days_remaining ASC;

-- REPORT C: Monthly Membership Renewals Count
-- SELECT DATE_FORMAT(start_date, '%Y-%m') AS renewal_month, COUNT(*) AS total_memberships
-- FROM Membership
-- GROUP BY DATE_FORMAT(start_date, '%Y-%m')
-- ORDER BY renewal_month DESC;

-- REPORT D: Daily Walk-In Count & Fee Revenue
-- SELECT visit_date, COUNT(*) AS walkin_count, SUM(fee_paid) AS total_walkin_fees
-- FROM WalkInVisit
-- GROUP BY visit_date
-- ORDER BY visit_date DESC;