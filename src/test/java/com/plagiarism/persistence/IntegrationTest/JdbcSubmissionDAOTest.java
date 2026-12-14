package com.plagiarism.persistence.IntegrationTest;

import com.plagiarism.persistence.MySqlIntegrationSupport;
import com.plagiarism.domain.Assignment;
import com.plagiarism.domain.Language;
import com.plagiarism.domain.SourceFile;
import com.plagiarism.domain.Submission;
import com.plagiarism.persistence.DatabaseConnection;
import com.plagiarism.persistence.dao.JdbcSubmissionDAO;

import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JdbcSubmissionDAOTest extends MySqlIntegrationSupport {
    @Test
    void loadsCurrentAndHistoricalSubmissionsWithTheirFiles() throws SQLException {
        try (Connection connection = DatabaseConnection.open()) {
            connection.setAutoCommit(false);

            try {
                long courseId = insert(connection, "INSERT INTO course (name) VALUES (?)", "Java");
                long otherCourseId = insert(connection, "INSERT INTO course (name) VALUES (?)", "Other Java course");
                long studentId = insert(connection,
                        "INSERT INTO student (first_name, last_name) VALUES (?, ?)", "Test", "Student");

                long selectedId = createAssignment(connection, courseId, "Sum values", "2026-2027");
                long historicalId = createAssignment(connection, courseId, "Sum values", "2025-2026");
                long futureId = createAssignment(connection, courseId, "Sum values", "2027-2028");
                long otherTitleId = createAssignment(connection, courseId, "Sort values", "2025-2026");
                long otherExerciseId = createAssignment(connection, otherCourseId, "Sum values", "2025-2026");

                long current = createSubmission(connection, selectedId, studentId);
                SourceFile helper = createFile(connection, current, "ZHelper.java", "class ZHelper {}");
                SourceFile main = createFile(connection, current, "AMain.java", "class AMain {}");

                long historical = createSubmission(connection, historicalId, studentId);
                SourceFile older = createFile(connection, historical, "Older.java", "class Older {}");

                createFile(connection, createSubmission(connection, futureId, studentId),
                        "Future.java", "class Future {}");
                createFile(connection, createSubmission(connection, otherTitleId, studentId),
                        "Sort.java", "class Sort {}");
                createFile(connection, createSubmission(connection, otherExerciseId, studentId),
                        "Another.java", "class Another {}");

                Assignment assignment = new Assignment(selectedId, courseId, "Sum values", "2026-2027");
                JdbcSubmissionDAO dao = new JdbcSubmissionDAO();
                List<Submission> actual = dao.findForAnalysis(assignment, connection);

                assertEquals(List.of(
                        new Submission(current, selectedId, studentId, Language.JAVA, List.of(main, helper)),
                        new Submission(historical, historicalId, studentId, Language.JAVA, List.of(older))
                ), actual);
            } finally {
                connection.rollback();
            }
        }
    }

    private long createAssignment(Connection connection, long courseId, String title, String year)
            throws SQLException {
        return insert(connection,
                "INSERT INTO assignment (course_id, title, academic_year) VALUES (?, ?, ?)",
                courseId, title, year);
    }

    private long createSubmission(Connection connection, long assignmentId, long studentId)
            throws SQLException {
        return insert(connection,
                "INSERT INTO submission (assignment_id, student_id, language) VALUES (?, ?, ?)",
                assignmentId, studentId, "JAVA");
    }

    private SourceFile createFile(Connection connection, long submissionId, String path, String content)
            throws SQLException {
        long id = insert(connection,
                "INSERT INTO source_file (submission_id, relative_path, content) VALUES (?, ?, ?)",
                submissionId, path, content);
        return new SourceFile(id, path, content);
    }

    private long insert(Connection connection, String sql, Object... parameters) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            for (int i = 0; i < parameters.length; i++) {
                statement.setObject(i + 1, parameters[i]);
            }
            statement.executeUpdate();

            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
                throw new SQLException("The insert did not return an ID");
            }
        }
    }
}
