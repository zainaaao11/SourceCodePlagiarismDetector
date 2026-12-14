package com.plagiarism.persistence.dao;

import com.plagiarism.domain.Assignment;
import com.plagiarism.domain.Fingerprint;
import com.plagiarism.domain.Student;
import com.plagiarism.persistence.DatabaseConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class JdbcWorkspaceDAO {
    private static final int MYSQL_DUPLICATE_KEY = 1062;

    public List<AssignmentChoice> findAssignments() throws SQLException {
        String sql = """
                SELECT a.id, a.course_id, a.title, a.academic_year, c.name AS course_name
                FROM assignment a JOIN course c ON c.id = a.course_id
                ORDER BY c.name, a.academic_year DESC, a.title, a.id
                """;
        List<AssignmentChoice> assignments = new ArrayList<>();
        try (Connection connection = DatabaseConnection.open();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                Assignment assignment = new Assignment(rows.getLong("id"), rows.getLong("course_id"),
                        rows.getString("title"), rows.getString("academic_year"));
                assignments.add(new AssignmentChoice(assignment, rows.getString("course_name")));
            }
        }
        return List.copyOf(assignments);
    }

    public List<CourseChoice> findCourses() throws SQLException {
        String sql = "SELECT id, name FROM course ORDER BY name, id";
        List<CourseChoice> courses = new ArrayList<>();
        try (Connection connection = DatabaseConnection.open();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                courses.add(new CourseChoice(rows.getLong("id"), rows.getString("name")));
            }
        }
        return List.copyOf(courses);
    }

    public Assignment createAssignment(long courseId, String newCourseName, String title, String academicYear)
            throws SQLException {
        String savedTitle = requiredText(title, "Assignment title", 255);
        String savedYear = requiredText(academicYear, "Academic year", 32);
        try (Connection connection = DatabaseConnection.open()) {
            connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            connection.setAutoCommit(false);
            try {
                long savedCourseId = courseId == 0 ? insertCourse(connection,
                        requiredText(newCourseName, "Course name", 255)) : courseId;
                Assignment saved = insertAssignment(connection, savedCourseId, savedTitle, savedYear);
                connection.commit();
                return saved;
            } catch (SQLException | RuntimeException failure) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
                throw failure;
            }
        }
    }

    private long insertCourse(Connection connection, String name) throws SQLException {
        // Lock the course table's search range until the new course and assignment commit.
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id FROM course WHERE name = ? FOR UPDATE")) {
            statement.setString(1, name);
            try (ResultSet rows = statement.executeQuery()) {
                if (rows.next()) {
                    throw new IllegalArgumentException("A course with this name already exists. Choose that course.");
                }
            }
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO course (name) VALUES (?)", Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, name);
            statement.executeUpdate();
            return generatedId(statement);
        }
    }

    private Assignment insertAssignment(Connection connection, long courseId, String title, String year)
            throws SQLException {
        String sql = "INSERT INTO assignment (course_id, title, academic_year) VALUES (?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, courseId);
            statement.setString(2, title);
            statement.setString(3, year);
            statement.executeUpdate();
            return new Assignment(generatedId(statement), courseId, title, year);
        } catch (SQLIntegrityConstraintViolationException failure) {
            if (failure.getErrorCode() == MYSQL_DUPLICATE_KEY) {
                throw new IllegalArgumentException("This course already has an assignment with that title and academic year.");
            }
            throw failure;
        }
    }

    private static long generatedId(PreparedStatement statement) throws SQLException {
        try (ResultSet keys = statement.getGeneratedKeys()) {
            if (keys.next()) {
                return keys.getLong(1);
            }
        }
        throw new SQLException("MySQL did not return the ID of the new record.");
    }

    private static String requiredText(String value, String label, int maxLength) {
        String text = value == null ? "" : value.strip();
        if (text.isEmpty() || text.codePointCount(0, text.length()) > maxLength) {
            throw new IllegalArgumentException(label + " must be between 1 and " + maxLength + " characters.");
        }
        return text;
    }

    public ImportCounts countSubmissions(long assignmentId) throws SQLException {
        String sql = """
                SELECT COUNT(DISTINCT latest.id) AS submissions, COUNT(f.id) AS files
                FROM (
                    SELECT MAX(id) AS id
                    FROM submission
                    WHERE assignment_id = ?
                    GROUP BY student_id
                ) latest
                LEFT JOIN source_file f ON f.submission_id = latest.id
                """;
        try (Connection connection = DatabaseConnection.open();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, assignmentId);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                return new ImportCounts(rows.getLong("submissions"), rows.getLong("files"));
            }
        }
    }

    public List<Student> findStudents() throws SQLException {
        String sql = "SELECT id, first_name, last_name FROM student ORDER BY last_name, first_name, id";
        List<Student> students = new ArrayList<>();
        try (Connection connection = DatabaseConnection.open();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                students.add(new Student(rows.getLong("id"), rows.getString("first_name"), rows.getString("last_name")));
            }
        }
        return List.copyOf(students);
    }

    public Map<Long, String> findStudentNames(Set<Long> ids) throws SQLException {
        if (ids.isEmpty()) {
            return Map.of();
        }
        String placeholders = String.join(", ", java.util.Collections.nCopies(ids.size(), "?"));
        String sql = "SELECT id, first_name, last_name FROM student WHERE id IN (" + placeholders + ")";
        Map<Long, String> names = new HashMap<>();
        try (Connection connection = DatabaseConnection.open();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            int index = 1;
            for (long id : ids) {
                statement.setLong(index++, id);
            }
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    names.put(rows.getLong("id"), rows.getString("first_name") + " " + rows.getString("last_name"));
                }
            }
        }
        return Map.copyOf(names);
    }

    public List<Fingerprint> findSharedFileFingerprints(long runId, long fileA, long fileB) throws SQLException {
        String sql = """
                SELECT DISTINCT f.id, f.submission_id, f.source_file_id, f.hash, f.token_position
                FROM fingerprint f
                JOIN fingerprint other ON other.run_id = f.run_id
                    AND other.hash = f.hash
                    AND other.source_file_id = CASE WHEN f.source_file_id = ? THEN ? ELSE ? END
                WHERE f.run_id = ? AND f.source_file_id IN (?, ?)
                ORDER BY f.source_file_id, f.token_position
                """;
        List<Fingerprint> positions = new ArrayList<>();
        try (Connection connection = DatabaseConnection.open();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, fileA);
            statement.setLong(2, fileB);
            statement.setLong(3, fileA);
            statement.setLong(4, runId);
            statement.setLong(5, fileA);
            statement.setLong(6, fileB);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    positions.add(new Fingerprint(rows.getLong("id"), rows.getLong("submission_id"),
                            rows.getLong("source_file_id"), rows.getLong("hash"), rows.getInt("token_position")));
                }
            }
        }
        return List.copyOf(positions);
    }

    public record CourseChoice(long id, String name) {
        @Override
        public String toString() {
            return name;
        }
    }

    public record AssignmentChoice(Assignment assignment, String courseName) {
        @Override
        public String toString() {
            return courseName + "  /  " + assignment.title() + "  /  " + assignment.academicYear();
        }
    }

    public record ImportCounts(long submissions, long files) {}
}
