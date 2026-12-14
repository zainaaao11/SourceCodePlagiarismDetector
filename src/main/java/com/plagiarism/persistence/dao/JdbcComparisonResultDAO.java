package com.plagiarism.persistence.dao;

import com.plagiarism.domain.AnalysisRun;
import com.plagiarism.domain.ComparisonResult;
import com.plagiarism.domain.Submission;
import com.plagiarism.persistence.DatabaseConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class JdbcComparisonResultDAO implements ComparisonResultDAO {
    private static final String INSERT_RESULT = """
            INSERT INTO comparison_result (run_id, submission_a_id, submission_b_id, similarity)
            VALUES (?, ?, ?, ?)
            """;

    private static final String FIND_BY_RUN = """
            SELECT id, submission_a_id, submission_b_id, similarity
            FROM comparison_result
            WHERE run_id = ?
            ORDER BY similarity DESC, id
            """;

    private final JdbcSubmissionDAO submissionDAO = new JdbcSubmissionDAO();

    @Override
    public void saveBatch(AnalysisRun run, List<ComparisonResult> results) {
        if (results.isEmpty()) {
            return;
        }

        try (Connection connection = DatabaseConnection.open()) {
            connection.setAutoCommit(false);
            try {
                saveBatch(run, results, connection);
                connection.commit();
            } catch (SQLException | RuntimeException failure) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
                throw failure;
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not save results for run " + run.id(), exception);
        }
    }

    @Override
    public List<ComparisonResult> findByRun(AnalysisRun run) {
        try (Connection connection = DatabaseConnection.open()) {
            connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            connection.setAutoCommit(false);
            List<ComparisonResult> results = findByRun(run, connection);
            connection.commit();
            return results;
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not load results for run " + run.id(), exception);
        }
    }

    public void saveBatch(AnalysisRun run, List<ComparisonResult> results, Connection connection)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(INSERT_RESULT)) {
            for (ComparisonResult result : results) {
                statement.setLong(1, run.id());
                statement.setLong(2, result.submissionA().id());
                statement.setLong(3, result.submissionB().id());
                statement.setDouble(4, result.similarity());
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    public List<ComparisonResult> findByRun(AnalysisRun run, Connection connection) throws SQLException {
        Map<Long, Submission> submissions = submissionDAO.findComparedSubmissions(run.id(), connection);
        List<ComparisonResult> results = new ArrayList<>();

        try (PreparedStatement statement = connection.prepareStatement(FIND_BY_RUN)) {
            statement.setLong(1, run.id());

            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    long resultId = rows.getLong("id");
                    Submission first = submissions.get(rows.getLong("submission_a_id"));
                    Submission second = submissions.get(rows.getLong("submission_b_id"));
                    if (first == null || second == null) {
                        throw new SQLException("Could not load both submissions for result " + resultId);
                    }
                    results.add(new ComparisonResult(resultId, first, second, rows.getDouble("similarity")));
                }
            }
        }

        return List.copyOf(results);
    }
}
