import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Random;
import java.util.Scanner;

public class StudentDatabaseApp {

    private static final Scanner scanner = new Scanner(System.in);
    private static final Random random = new Random();
    private static final int COURSE_FEE = 600;

    public static void main(String[] args) {

        boolean running = true;

        System.out.println("\n==============================================");
        System.out.println("       STUDENT DATABASE MANAGEMENT SYSTEM");
        System.out.println("==============================================");
        System.out.println("          Welcome to Student Portal");
        System.out.println("----------------------------------------------");

        while (running) {

            System.out.println("\n--------------- MAIN MENU ----------------");
            System.out.println("1. Register New Student");
            System.out.println("2. Enroll in Courses");
            System.out.println("3. Make Tuition Payment");
            System.out.println("4. View Student Details");
            System.out.println("5. View All Students");
            System.out.println("6. Exit");
            System.out.println("------------------------------------------");

            int choice = readInt("Enter your choice: ");

            switch (choice) {
                case 1:
                    registerStudents();
                    break;
                case 2:
                    enrollStudent();
                    break;
                case 3:
                    makeTuitionPayment();
                    break;
                case 4:
                    viewStudentDetails();
                    break;
                case 5:
                    viewAllStudents();
                    break;
                case 6:
                    running = false;
                    System.out.println("\nThank you for using Student Portal!");
                    break;
                default:
                    System.out.println("Invalid choice! Please select 1-6.");
            }
        }

        scanner.close();
    }

    // Reads integer input safely.
    private static int readInt(String message) {
        while (true) {
            System.out.print(message);
            String input = scanner.nextLine().trim();

            try {
                return Integer.parseInt(input);
            } catch (NumberFormatException e) {
                System.out.println("Please enter a valid whole number!");
            }
        }
    }

    // Registers one or more students in MySQL.
    private static void registerStudents() {

        int count = readInt("\nHow many students do you want to register? ");

        if (count <= 0) {
            System.out.println("Student count must be greater than zero.");
            return;
        }

        String sql = "INSERT INTO students " +
                "(first_name, last_name, grade_year, student_id, tuition_balance) " +
                "VALUES (?, ?, ?, ?, ?)";

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            int registered = 0;

            while (registered < count) {
                System.out.println("\n--- Student " + (registered + 1) + " ---");

                System.out.print("First Name: ");
                String firstName = scanner.nextLine().trim();

                System.out.print("Last Name: ");
                String lastName = scanner.nextLine().trim();

                if (firstName.isEmpty() || lastName.isEmpty()) {
                    System.out.println("Names cannot be empty. Please try again.");
                    continue;
                }

                int grade = readInt("Grade (1-4): ");

                if (grade < 1 || grade > 4) {
                    System.out.println("Invalid grade! Enter a grade from 1 to 4.");
                    continue;
                }

                try {
                    String studentId = generateStudentId(con, grade);

                    ps.setString(1, firstName);
                    ps.setString(2, lastName);
                    ps.setInt(3, grade);
                    ps.setString(4, studentId);
                    ps.setInt(5, 0);

                    ps.executeUpdate();
                    registered++;

                    System.out.println("\nStudent registered successfully!");
                    System.out.println("--------------------------------");
                    System.out.println("Name       : " + firstName + " " + lastName);
                    System.out.println("Grade      : " + grade);
                    System.out.println("Student ID : " + studentId);
                    System.out.println("--------------------------------");

                } catch (SQLException e) {
                    System.out.println("Could not register this student: " + e.getMessage());
                    System.out.println("Please try entering the student details again.");
                }
            }

            System.out.println("\nRegistration completed. Students registered: " + registered);

        } catch (SQLException e) {
            System.out.println("Registration failed: " + e.getMessage());
        }
    }

    // Generates a unique five-digit ID. The first digit represents the grade.
    private static String generateStudentId(Connection con, int grade)
            throws SQLException {

        String sql = "SELECT student_id FROM students WHERE student_id = ?";

        // A retry limit prevents an endless loop if IDs become unavailable.
        for (int attempt = 0; attempt < 1000; attempt++) {
            int number = random.nextInt(10000);
            String studentId = grade + String.format("%04d", number);

            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setString(1, studentId);

                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return studentId;
                    }
                }
            }
        }

        throw new SQLException("Unable to generate a unique student ID. Please try again.");
    }

    // Enrolls a student in one of the five available courses.
    private static void enrollStudent() {

        System.out.print("\nEnter Student ID: ");
        String studentId = scanner.nextLine().trim();

        String[] courses = {
                "History 101",
                "Mathematics 101",
                "English 101",
                "Chemistry 101",
                "Computer Science 101"
        };

        String checkStudentSql =
                "SELECT first_name, last_name FROM students WHERE student_id = ?";

        try (Connection con = DBConnection.getConnection()) {

            try (PreparedStatement checkPs = con.prepareStatement(checkStudentSql)) {
                checkPs.setString(1, studentId);

                try (ResultSet rs = checkPs.executeQuery()) {
                    if (!rs.next()) {
                        System.out.println("Student not found!");
                        return;
                    }

                    System.out.println("\nWelcome, " +
                            rs.getString("first_name") + " " +
                            rs.getString("last_name"));
                }
            }

            System.out.println("\n--------- AVAILABLE COURSES ---------");
            for (int i = 0; i < courses.length; i++) {
                System.out.println((i + 1) + ". " + courses[i] + " - $" + COURSE_FEE);
            }

            int choice = readInt("Select course (1-5): ");

            if (choice < 1 || choice > courses.length) {
                System.out.println("Invalid course selection!");
                return;
            }

            String selectedCourse = courses[choice - 1];

            String duplicateSql =
                    "SELECT id FROM enrollments WHERE student_id = ? AND course_name = ?";

            String insertSql =
                    "INSERT INTO enrollments (student_id, course_name) VALUES (?, ?)";

            String updateSql =
                    "UPDATE students SET tuition_balance = tuition_balance + ? " +
                    "WHERE student_id = ?";

            boolean originalAutoCommit = con.getAutoCommit();

            try {
                con.setAutoCommit(false);

                // Check again inside the transaction; a unique database constraint
                // should also be used to prevent duplicates from simultaneous requests.
                try (PreparedStatement duplicatePs = con.prepareStatement(duplicateSql)) {
                    duplicatePs.setString(1, studentId);
                    duplicatePs.setString(2, selectedCourse);

                    try (ResultSet rs = duplicatePs.executeQuery()) {
                        if (rs.next()) {
                            con.rollback();
                            System.out.println("Already enrolled in this course!");
                            return;
                        }
                    }
                }

                try (PreparedStatement insertPs = con.prepareStatement(insertSql);
                     PreparedStatement updatePs = con.prepareStatement(updateSql)) {

                    insertPs.setString(1, studentId);
                    insertPs.setString(2, selectedCourse);
                    insertPs.executeUpdate();

                    updatePs.setInt(1, COURSE_FEE);
                    updatePs.setString(2, studentId);

                    int updatedRows = updatePs.executeUpdate();

                    if (updatedRows != 1) {
                        throw new SQLException("Student tuition balance could not be updated.");
                    }

                    con.commit();

                    System.out.println("\nCourse enrolled successfully!");
                    System.out.println("Course: " + selectedCourse);
                    System.out.println("Tuition added: $" + COURSE_FEE);
                }

            } catch (SQLException e) {
                try {
                    con.rollback();
                } catch (SQLException rollbackError) {
                    e.addSuppressed(rollbackError);
                }

                System.out.println("Enrollment failed: " + e.getMessage());

            } finally {
                try {
                    con.setAutoCommit(originalAutoCommit);
                } catch (SQLException e) {
                    System.out.println("Warning: Could not restore auto-commit: " +
                            e.getMessage());
                }
            }

        } catch (SQLException e) {
            System.out.println("Database error: " + e.getMessage());
        }
    }

    // Accepts partial or full tuition payments.
    private static void makeTuitionPayment() {

        System.out.println("\n========== TUITION PAYMENT ==========");
        System.out.print("Enter Student ID: ");
        String studentId = scanner.nextLine().trim();

        String checkSql =
                "SELECT first_name, last_name, tuition_balance " +
                "FROM students WHERE student_id = ?";

        try (Connection con = DBConnection.getConnection();
             PreparedStatement checkPs = con.prepareStatement(checkSql)) {

            checkPs.setString(1, studentId);

            String name;
            int balance;

            try (ResultSet rs = checkPs.executeQuery()) {
                if (!rs.next()) {
                    System.out.println("Student not found!");
                    return;
                }

                name = rs.getString("first_name") + " " +
                        rs.getString("last_name");
                balance = rs.getInt("tuition_balance");
            }

            System.out.println("\nStudent Name: " + name);
            System.out.println("Current Balance: $" + balance);

            if (balance == 0) {
                System.out.println("No pending tuition payment!");
                return;
            }

            int payment = readInt("\nEnter payment amount: $");

            if (payment <= 0) {
                System.out.println("Payment must be greater than zero!");
                return;
            }

            if (payment > balance) {
                System.out.println("Payment exceeds the pending balance!");
                return;
            }

            String updateSql =
                    "UPDATE students SET tuition_balance = tuition_balance - ? " +
                    "WHERE student_id = ? AND tuition_balance >= ?";

            try (PreparedStatement updatePs = con.prepareStatement(updateSql)) {
                updatePs.setInt(1, payment);
                updatePs.setString(2, studentId);
                updatePs.setInt(3, payment);

                int rows = updatePs.executeUpdate();

                if (rows == 1) {
                    // Fetch the actual updated balance from MySQL.
                    String balanceSql =
                            "SELECT tuition_balance FROM students WHERE student_id = ?";

                    try (PreparedStatement balancePs = con.prepareStatement(balanceSql)) {
                        balancePs.setString(1, studentId);

                        try (ResultSet balanceRs = balancePs.executeQuery()) {
                            if (balanceRs.next()) {
                                int remainingBalance =
                                        balanceRs.getInt("tuition_balance");

                                System.out.println("\nPayment successful!");
                                System.out.println("--------------------------------");
                                System.out.println("Student Name: " + name);
                                System.out.println("Paid Amount: $" + payment);
                                System.out.println("Remaining Balance: $" +
                                        remainingBalance);
                                System.out.println("--------------------------------");

                                if (remainingBalance == 0) {
                                    System.out.println("Tuition fully paid!");
                                }
                            }
                        }
                    }
                } else {
                    System.out.println("Payment could not be processed. Please check the balance.");
                }
            }

        } catch (SQLException e) {
            System.out.println("Payment failed: " + e.getMessage());
        }
    }

    // Displays one student's profile, courses, and tuition summary.
    private static void viewStudentDetails() {

        System.out.println("\n========== STUDENT DETAILS ==========");
        System.out.print("Enter Student ID: ");
        String studentId = scanner.nextLine().trim();

        String sql =
                "SELECT first_name, last_name, grade_year, tuition_balance " +
                "FROM students WHERE student_id = ?";

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, studentId);

            String name;
            int grade;
            int balance;

            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    System.out.println("Student not found!");
                    return;
                }

                name = rs.getString("first_name") + " " +
                        rs.getString("last_name");
                grade = rs.getInt("grade_year");
                balance = rs.getInt("tuition_balance");
            }

            System.out.println("\n---------- STUDENT PROFILE ----------");
            System.out.println("Name       : " + name);
            System.out.println("Student ID : " + studentId);
            System.out.println("Grade      : " + grade);

            String courseSql =
                    "SELECT course_name FROM enrollments WHERE student_id = ?";

            try (PreparedStatement coursePs = con.prepareStatement(courseSql)) {
                coursePs.setString(1, studentId);

                try (ResultSet courseRs = coursePs.executeQuery()) {
                    int courseCount = 0;

                    System.out.println("\n---------- ENROLLED COURSES ----------");

                    while (courseRs.next()) {
                        courseCount++;
                        System.out.println(courseCount + ". " +
                                courseRs.getString("course_name"));
                    }

                    if (courseCount == 0) {
                        System.out.println("No courses enrolled yet.");
                    }

                    int totalTuition = courseCount * COURSE_FEE;
                    int amountPaid = totalTuition - balance;

                    System.out.println("\n---------- TUITION SUMMARY ----------");
                    System.out.println("Total Courses : " + courseCount);
                    System.out.println("Total Tuition : $" + totalTuition);
                    System.out.println("Amount Paid   : $" + amountPaid);
                    System.out.println("Balance Due   : $" + balance);
                }
            }

        } catch (SQLException e) {
            System.out.println("Error viewing student details: " + e.getMessage());
        }
    }

    // Displays all students and their course counts.
    private static void viewAllStudents() {

        System.out.println("\n========== ALL STUDENTS ==========");

        String sql =
                "SELECT s.student_id, s.first_name, s.last_name, " +
                "s.grade_year, s.tuition_balance, COUNT(e.id) AS total_courses " +
                "FROM students s " +
                "LEFT JOIN enrollments e ON s.student_id = e.student_id " +
                "GROUP BY s.id, s.student_id, s.first_name, s.last_name, " +
                "s.grade_year, s.tuition_balance " +
                "ORDER BY s.id";

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            boolean found = false;

            System.out.printf("%-10s %-20s %-8s %-10s %-12s%n",
                    "ID", "NAME", "GRADE", "COURSES", "BALANCE");

            System.out.println("------------------------------------------------------------");

            while (rs.next()) {
                found = true;

                String studentId = rs.getString("student_id");
                String name = rs.getString("first_name") + " " +
                        rs.getString("last_name");
                int grade = rs.getInt("grade_year");
                int courses = rs.getInt("total_courses");
                int balance = rs.getInt("tuition_balance");

                System.out.printf("%-10s %-20s %-8d %-10d $%-11d%n",
                        studentId, name, grade, courses, balance);
            }

            if (!found) {
                System.out.println("No students registered yet.");
            }

        } catch (SQLException e) {
            System.out.println("Error displaying students: " + e.getMessage());
        }
    }
}
