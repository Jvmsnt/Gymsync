-- ============================================================================
-- GYMSYNC: Gym Membership and Workout Plan Management System
-- Database Schema, Views, and Report Queries (MySQL 8.0+ Ready)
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

-- ============================================================================
-- 1. TABLE DEFINITIONS (5 Core Entities from Proposal Section 7)
-- ============================================================================

-- 1.1 User Entity
-- Stores Admin, Staff, and Member accounts in a single unified table.
-- Member-only fields (birthdate, emergency_contact_name, emergency_contact_no,
-- fitness_level) are populated when role = 'Member'.
CREATE TABLE IF NOT EXISTS User (
    INDEX idx_user_role_name (role, last_name, first_name),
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
CREATE TABLE IF NOT EXISTS Membership (
    INDEX idx_membership_user_end (user_id, end_date),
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
CREATE TABLE IF NOT EXISTS Exercise (
    INDEX idx_exercise_filter (difficulty, equipment, muscle_group),
    exercise_id            INT          AUTO_INCREMENT PRIMARY KEY,
    name                   VARCHAR(100) NOT NULL UNIQUE,
    muscle_group           VARCHAR(40)  NOT NULL, -- Chest, Back, Legs, Shoulders, Arms, Core, Full Body
    difficulty             VARCHAR(20)  NOT NULL CHECK (difficulty IN ('Beginner', 'Intermediate', 'Advanced')),
    equipment              VARCHAR(80)  NOT NULL, -- Bodyweight, Dumbbells, Barbell, Machine: ...
    description            TEXT         NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 1.4 WorkoutPlan Entity
-- Header table for either rule-based ('suggested') or member-built ('custom') plans.
CREATE TABLE IF NOT EXISTS WorkoutPlan (
    INDEX idx_workoutplan_user (user_id, date_created),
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
CREATE TABLE IF NOT EXISTS WorkoutPlanExercise (
    INDEX idx_wpe_plan_day (workout_plan_id, day_of_week),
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
CREATE TABLE IF NOT EXISTS WalkInVisit (
    INDEX idx_walkin_date (visit_date, walkin_id),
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
CREATE TABLE IF NOT EXISTS MemberCheckIn (
    INDEX idx_checkin_user_date (user_id, visit_date),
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
CREATE TABLE IF NOT EXISTS StationReservation (
    INDEX idx_res_date_time (visit_date, start_minute, end_minute),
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
-- 3. STANDARD REPORT QUERIES (Proposal Section 4 & Section 6)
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