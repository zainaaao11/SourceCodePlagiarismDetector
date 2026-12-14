package com.plagiarism.persistence.IntegrationTest;

import com.plagiarism.persistence.MySqlIntegrationSupport;
import com.plagiarism.application.AnalysisService;
import com.plagiarism.domain.AnalysisRun;
import com.plagiarism.domain.AnalysisStatus;
import com.plagiarism.domain.Assignment;
import com.plagiarism.domain.ComparisonResult;
import com.plagiarism.domain.Language;
import com.plagiarism.domain.SourceFile;
import com.plagiarism.domain.Submission;
import com.plagiarism.persistence.DatabaseConnection;
import com.plagiarism.persistence.dao.JdbcAnalysisRunDAO;
import com.plagiarism.persistence.dao.JdbcComparisonResultDAO;
import com.plagiarism.persistence.dao.JdbcFingerprintDAO;
import com.plagiarism.persistence.dao.JdbcSubmissionDAO;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JdbcComparisonResultDAOTest extends MySqlIntegrationSupport {
    private static final String FIRST_SOURCE = """
            class SumLeft {
                int sum(int[] values) {
                    int total = 0;
                    for (int value : values) {
                        total += value;
                    }
                    return total;
                }
            }
            """;

    private static final String SECOND_SOURCE = """
            class SumRight {
                int add(int[] numbers) {
                    if (numbers.length == 0) {
                        return 0;
                    }
                    int result = 0;
                    for (int item : numbers) {
                        result += item;
                    }
                    return result;
                }
            }
            """;

    @Test
    void savesAndReloadsComparisonsByRun() throws SQLException {
        try (Connection connection = DatabaseConnection.open()) {
            connection.setAutoCommit(false);

            try {
                Fixture fixture = createFixture(connection);
                JdbcAnalysisRunDAO runs = new JdbcAnalysisRunDAO();
                JdbcComparisonResultDAO results = new JdbcComparisonResultDAO();
                AnalysisRun pending = new AnalysisRun(0, fixture.assignment(), 5, 4, "1.0",
                        LocalDateTime.now(), AnalysisStatus.RUNNING);
                AnalysisRun firstRun = runs.save(pending, connection);
                AnalysisRun secondRun = runs.save(pending, connection);

                results.saveBatch(firstRun, List.of(fixture.result(42.0)), connection);
                results.saveBatch(secondRun, List.of(fixture.result(75.0)), connection);
                executeUpdate(connection, "UPDATE assignment SET title = ? WHERE id = ?",
                        "Renamed exercise", fixture.second().assignmentId());

                assertEquals(42.0, onlyResult(results.findByRun(firstRun, connection), fixture).similarity());
                assertEquals(75.0, onlyResult(results.findByRun(secondRun, connection), fixture).similarity());
            } finally {
                connection.rollback();
            }
        }
    }

    @Test
    void analyzesRealSourceAndReloadsItsResultsUsingJdbc() throws SQLException {
        Fixture fixture;
        try (Connection connection = DatabaseConnection.open()) {
            connection.setAutoCommit(false);
            try {
                fixture = createFixture(connection);
                connection.commit();
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        }

        try {
            JdbcFingerprintDAO fingerprintDAO = new JdbcFingerprintDAO();
            AnalysisService service = new AnalysisService(
                    new JdbcSubmissionDAO(),
                    new JdbcAnalysisRunDAO(),
                    fingerprintDAO,
                    new JdbcComparisonResultDAO()
            );

            AnalysisRun run = service.analyze(fixture.assignment(), 5, 4);

            assertEquals(AnalysisStatus.COMPLETED, run.status());
            assertEquals(AnalysisStatus.COMPLETED.name(), savedStatus(run.id()));

            ComparisonResult result = onlyResult(service.getResults(run, 0.0), fixture);
            assertEquals((11.0 / 19) * 100, result.similarity(), 1e-9);
            assertEquals(11, fingerprintDAO.findSharedHashes(run, fixture.first(), fixture.second()).size());
            assertEquals(List.of(result), service.getResults(run, 50.0));
            assertTrue(service.getResults(run, 60.0).isEmpty());
        } finally {
            removeFixture(fixture);
        }
    }
    private ComparisonResult onlyResult(List<ComparisonResult> results, Fixture fixture) {
        assertEquals(1, results.size());
        ComparisonResult result = results.get(0);
        assertTrue(result.id() > 0);
        assertEquals(fixture.first(), result.submissionA());
        assertEquals(fixture.second(), result.submissionB());
        return result;
    }

    private Fixture createFixture(Connection connection) throws SQLException {
        long courseId = insert(connection, "INSERT INTO course (name) VALUES (?)", "Comparison test");
        long currentId = insert(connection,
                "INSERT INTO assignment (course_id, title, academic_year) VALUES (?, ?, ?)",
                courseId, "Sum values", "2026-2027");
        long historicalId = insert(connection,
                "INSERT INTO assignment (course_id, title, academic_year) VALUES (?, ?, ?)",
                courseId, "Sum values", "2025-2026");

        Assignment assignment = new Assignment(currentId, courseId, "Sum values", "2026-2027");
        Submission first = createSubmission(connection, currentId, "SumLeft", FIRST_SOURCE);
        Submission second = createSubmission(connection, historicalId, "SumRight", SECOND_SOURCE);
        return new Fixture(assignment, first, second);
    }

    private Submission createSubmission(Connection connection, long assignmentId, String name, String source)
            throws SQLException {
        long studentId = insert(connection,
                "INSERT INTO student (first_name, last_name) VALUES (?, ?)", name, "Test");
        long submissionId = insert(connection,
                "INSERT INTO submission (assignment_id, student_id, language) VALUES (?, ?, ?)",
                assignmentId, studentId, "JAVA");
        String filename = name + ".java";
        long fileId = insert(connection,
                "INSERT INTO source_file (submission_id, relative_path, content) VALUES (?, ?, ?)",
                submissionId, filename, source);

        return new Submission(submissionId, assignmentId, studentId, Language.JAVA,
                List.of(new SourceFile(fileId, filename, source)));
    }

    private String savedStatus(long runId) throws SQLException {
        try (Connection connection = DatabaseConnection.open();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT status FROM analysis_run WHERE id = ?")) {
            statement.setLong(1, runId);
            try (ResultSet rows = statement.executeQuery()) {
                assertTrue(rows.next());
                return rows.getString("status");
            }
        }
    }

    private void removeFixture(Fixture fixture) throws SQLException {
        long current = fixture.assignment().id();
        long historical = fixture.second().assignmentId();

        try (Connection connection = DatabaseConnection.open()) {
            connection.setAutoCommit(false);
            try {
                executeUpdate(connection, """
                    DELETE c FROM comparison_result c JOIN analysis_run r ON r.id = c.run_id
                    WHERE r.assignment_id IN (?, ?)
                    """, current, historical);
                executeUpdate(connection, """
                    DELETE f FROM fingerprint f JOIN analysis_run r ON r.id = f.run_id
                    WHERE r.assignment_id IN (?, ?)
                    """, current, historical);
                executeUpdate(connection, "DELETE FROM analysis_run WHERE assignment_id IN (?, ?)",
                        current, historical);
                executeUpdate(connection, "DELETE FROM source_file WHERE submission_id IN (?, ?)",
                        fixture.first().id(), fixture.second().id());
                executeUpdate(connection, "DELETE FROM submission WHERE id IN (?, ?)",
                        fixture.first().id(), fixture.second().id());
                executeUpdate(connection, "DELETE FROM student WHERE id IN (?, ?)",
                        fixture.first().studentId(), fixture.second().studentId());
                executeUpdate(connection, "DELETE FROM assignment WHERE id IN (?, ?)", current, historical);
                executeUpdate(connection, "DELETE FROM course WHERE id = ?", fixture.assignment().courseId());
                connection.commit();
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    private int executeUpdate(Connection connection, String sql, Object... parameters) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, parameters);
            return statement.executeUpdate();
        }
    }

    private long insert(Connection connection, String sql, Object... parameters) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(statement, parameters);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
                throw new SQLException("The fixture insert did not return an ID");
            }
        }
    }

    private void bind(PreparedStatement statement, Object... parameters) throws SQLException {
        for (int i = 0; i < parameters.length; i++) {
            statement.setObject(i + 1, parameters[i]);
        }
    }

    private record Fixture(Assignment assignment, Submission first, Submission second) {
        ComparisonResult result(double similarity) {
            return new ComparisonResult(0, first, second, similarity);
        }
    }
}