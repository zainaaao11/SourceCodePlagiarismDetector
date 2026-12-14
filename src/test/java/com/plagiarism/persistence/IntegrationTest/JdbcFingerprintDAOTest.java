package com.plagiarism.persistence.IntegrationTest;

import com.plagiarism.persistence.MySqlIntegrationSupport;
import com.plagiarism.domain.AnalysisRun;
import com.plagiarism.domain.AnalysisStatus;
import com.plagiarism.domain.Assignment;
import com.plagiarism.domain.Fingerprint;
import com.plagiarism.domain.Language;
import com.plagiarism.domain.SourceFile;
import com.plagiarism.domain.Submission;
import com.plagiarism.persistence.DatabaseConnection;
import com.plagiarism.persistence.dao.JdbcAnalysisRunDAO;
import com.plagiarism.persistence.dao.JdbcFingerprintDAO;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JdbcFingerprintDAOTest extends MySqlIntegrationSupport {
    @Test
    void savesPositionsAndFindsDistinctSharedHashesWithinOneRun() throws SQLException {
        try (Connection connection = DatabaseConnection.open()) {
            connection.setAutoCommit(false);

            try {
                long courseId = insert(connection, "INSERT INTO course (name) VALUES (?)", "Fingerprint test");
                long assignmentId = insert(connection, """
                        INSERT INTO assignment (course_id, title, academic_year) VALUES (?, ?, ?)
                        """, courseId, "Sum values", "2026-2027");
                Assignment assignment = new Assignment(assignmentId, courseId, "Sum values", "2026-2027");

                Submission first = createSubmission(connection, assignment, "First");
                Submission second = createSubmission(connection, assignment, "Second");
                Submission other = createSubmission(connection, assignment, "Other");

                JdbcAnalysisRunDAO runs = new JdbcAnalysisRunDAO();
                AnalysisRun pending = new AnalysisRun(0, assignment, 5, 4, "1.0",
                        LocalDateTime.now(), AnalysisStatus.RUNNING);
                AnalysisRun run = runs.save(pending, connection);
                AnalysisRun anotherRun = runs.save(pending, connection);

                JdbcFingerprintDAO dao = new JdbcFingerprintDAO();
                dao.saveBatch(run, List.of(
                        fingerprint(first, 77, 2),
                        fingerprint(first, 77, 6),
                        fingerprint(first, 99, 12),
                        fingerprint(second, 77, 4),
                        fingerprint(second, 77, 8),
                        fingerprint(other, 99, 2)
                ), connection);
                dao.saveBatch(anotherRun, List.of(fingerprint(second, 99, 4)), connection);

                assertEquals(Set.of(77L), dao.findSharedHashes(run, first, second, connection));
                assertEquals(Set.of(99L), dao.findSharedHashes(run, first, other, connection));
                assertEquals(Set.of(), dao.findSharedHashes(anotherRun, first, second, connection));
                assertEquals(List.of(2, 6), positions(connection, run, first, 77L));
            } finally {
                connection.rollback();
            }
        }
    }

    private List<Integer> positions(Connection connection, AnalysisRun run, Submission submission,
                                    long hash) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT token_position FROM fingerprint
                WHERE run_id = ? AND source_file_id = ? AND hash = ?
                ORDER BY token_position
                """)) {
            statement.setLong(1, run.id());
            statement.setLong(2, submission.files().get(0).id());
            statement.setLong(3, hash);

            List<Integer> positions = new ArrayList<>();
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    positions.add(rows.getInt("token_position"));
                }
            }
            return positions;
        }
    }

    private Fingerprint fingerprint(Submission submission, long hash, int position) {
        return new Fingerprint(0, submission.id(), submission.files().get(0).id(), hash, position);
    }

    private Submission createSubmission(Connection connection, Assignment assignment, String name)
            throws SQLException {
        long studentId = insert(connection,
                "INSERT INTO student (first_name, last_name) VALUES (?, ?)", name, "Test");
        long submissionId = insert(connection,
                "INSERT INTO submission (assignment_id, student_id, language) VALUES (?, ?, ?)",
                assignment.id(), studentId, "JAVA");
        String path = name + ".java";
        String content = "class " + name + " {}";
        long fileId = insert(connection,
                "INSERT INTO source_file (submission_id, relative_path, content) VALUES (?, ?, ?)",
                submissionId, path, content);

        return new Submission(submissionId, assignment.id(), studentId, Language.JAVA,
                List.of(new SourceFile(fileId, path, content)));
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
