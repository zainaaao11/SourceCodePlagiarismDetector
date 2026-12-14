package com.plagiarism.persistence.dao;

import com.plagiarism.domain.Assignment;
import com.plagiarism.domain.Language;
import com.plagiarism.domain.SourceFile;
import com.plagiarism.domain.Submission;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class JdbcSubmissionDAO implements SubmissionDAO {
    private static final String FIND_FOR_ANALYSIS = """
            SELECT s.id AS submission_id, s.assignment_id, s.student_id, s.language,
                   f.id AS file_id, f.relative_path, f.content
            FROM assignment selected
            JOIN assignment eligible ON eligible.course_id = selected.course_id
                                    AND eligible.title = selected.title
                                    AND eligible.academic_year <= selected.academic_year
            JOIN submission s ON s.assignment_id = eligible.id
            JOIN source_file f ON f.submission_id = s.id
            WHERE selected.id = ?
              AND s.id = (
                  SELECT MAX(candidate.id)
                  FROM submission candidate
                  WHERE candidate.assignment_id = s.assignment_id
                    AND candidate.student_id = s.student_id
              )
            ORDER BY s.id, f.relative_path, f.id
            """;

    private static final String FIND_COMPARED_SUBMISSIONS = """
            SELECT s.id AS submission_id, s.assignment_id, s.student_id, s.language,
                   f.id AS file_id, f.relative_path, f.content
            FROM (
                SELECT submission_a_id AS id FROM comparison_result WHERE run_id = ?
                UNION
                SELECT submission_b_id FROM comparison_result WHERE run_id = ?
            ) compared
            JOIN submission s ON s.id = compared.id
            LEFT JOIN source_file f ON f.submission_id = s.id
            ORDER BY s.id, f.relative_path, f.id
            """;

    private static final String LOCK_STUDENT =
            "SELECT id FROM student WHERE id = ? FOR UPDATE";

    private static final String FIND_EXISTING = """
            SELECT id FROM submission
            WHERE assignment_id = ? AND student_id = ?
            LIMIT 1 FOR UPDATE
            """;

    private static final String INSERT_SUBMISSION = """
            INSERT INTO submission (assignment_id, student_id, language)
            VALUES (?, ?, ?)
            """;

    private static final String INSERT_SOURCE_FILE = """
            INSERT INTO source_file (submission_id, relative_path, content)
            VALUES (?, ?, ?)
            """;

    private final Connection transactionConnection;

    public JdbcSubmissionDAO() {
        this(null);
    }

    JdbcSubmissionDAO(Connection transactionConnection) {
        this.transactionConnection = transactionConnection;
    }

    @Override
    public void save(Submission submission, List<SourceFile> files) {
        if (files.isEmpty()) {
            throw new IllegalArgumentException("A submission must contain at least one source file");
        }

        try {
            if (transactionConnection == null) {
                JdbcImportTransaction.inTransaction(connection -> {
                    saveOnce(connection, submission, files);
                    return null;
                });
            } else {
                saveOnce(transactionConnection, submission, files);
            }
        } catch (SQLException exception) {
            throw new IllegalStateException(
                    "Could not save submission for student " + submission.studentId()
                            + " in assignment " + submission.assignmentId(), exception);
        }
    }

    private void saveOnce(Connection connection, Submission submission, List<SourceFile> files)
            throws SQLException {
        // Hold the student lock until the import transaction finishes.
        try (PreparedStatement statement = connection.prepareStatement(LOCK_STUDENT)) {
            statement.setLong(1, submission.studentId());
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) {
                    throw new SQLException("Student " + submission.studentId() + " does not exist");
                }
            }
        }

        try (PreparedStatement statement = connection.prepareStatement(FIND_EXISTING)) {
            statement.setLong(1, submission.assignmentId());
            statement.setLong(2, submission.studentId());
            try (ResultSet rows = statement.executeQuery()) {
                if (rows.next()) {
                    throw new IllegalArgumentException(
                            "Student #" + submission.studentId() + " already has a submission for this assignment.");
                }
            }
        }
        insertSubmissionWithFiles(connection, submission, files);
    }

    private void insertSubmissionWithFiles(Connection connection, Submission submission,
                                           List<SourceFile> files) throws SQLException {
        long submissionId;
        try (PreparedStatement statement = connection.prepareStatement(
                INSERT_SUBMISSION, Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, submission.assignmentId());
            statement.setLong(2, submission.studentId());
            statement.setString(3, submission.language().name());
            statement.executeUpdate();

            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("No ID returned for the inserted submission");
                }
                submissionId = keys.getLong(1);
            }
        }

        try (PreparedStatement statement = connection.prepareStatement(INSERT_SOURCE_FILE)) {
            for (SourceFile file : files) {
                statement.setLong(1, submissionId);
                statement.setString(2, file.relativePath());
                statement.setString(3, file.content());
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    @Override
    public List<Submission> findForAnalysis(Assignment assignment) {
        try {
            return JdbcImportTransaction.withConnection(transactionConnection,
                    connection -> findForAnalysis(assignment, connection));
        } catch (SQLException exception) {
            throw new IllegalStateException(
                    "Could not load submissions for assignment " + assignment.id(), exception);
        }
    }

    public List<Submission> findForAnalysis(Assignment assignment, Connection connection)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(FIND_FOR_ANALYSIS)) {
            statement.setLong(1, assignment.id());
            return List.copyOf(readSubmissions(statement).values());
        }
    }

    Map<Long, Submission> findComparedSubmissions(long runId, Connection connection)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(FIND_COMPARED_SUBMISSIONS)) {
            statement.setLong(1, runId);
            statement.setLong(2, runId);
            return readSubmissions(statement);
        }
    }

    private Map<Long, Submission> readSubmissions(PreparedStatement statement) throws SQLException {
        Map<Long, SubmissionFiles> submissions = new LinkedHashMap<>();

        try (ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                long id = rows.getLong("submission_id");
                SubmissionFiles submission = submissions.get(id);
                if (submission == null) {
                    submission = new SubmissionFiles(
                            id,
                            rows.getLong("assignment_id"),
                            rows.getLong("student_id"),
                            Language.valueOf(rows.getString("language")),
                            new ArrayList<>()
                    );
                    submissions.put(id, submission);
                }

                long fileId = rows.getLong("file_id");
                if (!rows.wasNull()) {
                    submission.files().add(new SourceFile(
                            fileId,
                            rows.getString("relative_path"),
                            rows.getString("content")
                    ));
                }
            }
        }

        Map<Long, Submission> result = new LinkedHashMap<>();
        submissions.forEach((id, submission) -> result.put(id, submission.toSubmission()));
        return result;
    }

    private record SubmissionFiles(long id, long assignmentId, long studentId,
                                   Language language, List<SourceFile> files) {
        Submission toSubmission() {
            return new Submission(id, assignmentId, studentId, language, files);
        }
    }
}