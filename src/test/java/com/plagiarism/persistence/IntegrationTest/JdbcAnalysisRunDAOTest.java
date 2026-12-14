package com.plagiarism.persistence.IntegrationTest;

import com.plagiarism.persistence.MySqlIntegrationSupport;
import com.plagiarism.domain.AnalysisRun;
import com.plagiarism.domain.AnalysisStatus;
import com.plagiarism.domain.Assignment;
import com.plagiarism.persistence.DatabaseConnection;
import com.plagiarism.persistence.dao.JdbcAnalysisRunDAO;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JdbcAnalysisRunDAOTest extends MySqlIntegrationSupport {
    @Test
    void savesARunAndUpdatesItsStatus() throws SQLException {
        try (Connection connection = DatabaseConnection.open()) {
            connection.setAutoCommit(false);

            try {
                long courseId = insert(connection, "INSERT INTO course (name) VALUES (?)", "Test course");
                long assignmentId = insert(connection, """
                        INSERT INTO assignment (course_id, title, academic_year) VALUES (?, ?, ?)
                        """, courseId, "Sum values", "2026-2027");
                Assignment assignment = new Assignment(assignmentId, courseId, "Sum values", "2026-2027");

                LocalDateTime createdAt = LocalDateTime.of(2026, 12, 13, 9, 30, 0, 123_456_789);
                AnalysisRun pending = new AnalysisRun(0, assignment, 5, 4, "1.0",
                        createdAt, AnalysisStatus.RUNNING);
                JdbcAnalysisRunDAO dao = new JdbcAnalysisRunDAO();

                AnalysisRun saved = dao.save(pending, connection);
                assertTrue(saved.id() > 0);
                assertEquals(createdAt.withNano(123_456_000), saved.createdAt());
                assertStoredRun(connection, saved);

                AnalysisRun completed = saved.withStatus(AnalysisStatus.COMPLETED);
                dao.updateStatus(completed, connection);
                assertStoredRun(connection, completed);
            } finally {
                connection.rollback();
            }
        }
    }

    private void assertStoredRun(Connection connection, AnalysisRun run) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT assignment_id, k, w, algorithm_version, created_at, status
                FROM analysis_run WHERE id = ?
                """)) {
            statement.setLong(1, run.id());

            try (ResultSet row = statement.executeQuery()) {
                assertTrue(row.next(), "Expected MySQL to contain the saved run");
                assertEquals(run.assignment().id(), row.getLong("assignment_id"));
                assertEquals(run.k(), row.getInt("k"));
                assertEquals(run.w(), row.getInt("w"));
                assertEquals(run.algorithmVersion(), row.getString("algorithm_version"));
                assertEquals(run.createdAt(), row.getObject("created_at", LocalDateTime.class));
                assertEquals(run.status().name(), row.getString("status"));
            }
        }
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
                throw new SQLException("The fixture insert did not return an ID");
            }
        }
    }
}
