package com.plagiarism.persistence.dao;

import com.plagiarism.domain.AnalysisRun;
import com.plagiarism.domain.Fingerprint;
import com.plagiarism.domain.Submission;
import com.plagiarism.persistence.DatabaseConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class JdbcFingerprintDAO implements FingerprintDAO {
    private static final String INSERT_FINGERPRINT = """
            INSERT INTO fingerprint (run_id, submission_id, source_file_id, hash, token_position)
            VALUES (?, ?, ?, ?, ?)
            """;

    private static final String FIND_SHARED_HASHES = """
            SELECT DISTINCT a.hash
            FROM fingerprint a
            JOIN fingerprint b ON b.run_id = a.run_id AND b.hash = a.hash
            WHERE a.run_id = ? AND a.submission_id = ? AND b.submission_id = ?
            """;

    @Override
    public void saveBatch(AnalysisRun run, List<Fingerprint> fingerprints) {
        if (fingerprints.isEmpty()) {
            return;
        }

        try (Connection connection = DatabaseConnection.open()) {
            connection.setAutoCommit(false);
            try {
                saveBatch(run, fingerprints, connection);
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
            throw new IllegalStateException("Could not save fingerprints for run " + run.id(), exception);
        }
    }

    @Override
    public Set<Long> findSharedHashes(AnalysisRun run, Submission first, Submission second) {
        try (Connection connection = DatabaseConnection.open()) {
            return findSharedHashes(run, first, second, connection);
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not load shared hashes for run " + run.id(), exception);
        }
    }

    // The caller owns the connection and the transaction for these overloads.
    public void saveBatch(AnalysisRun run, List<Fingerprint> fingerprints, Connection connection)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(INSERT_FINGERPRINT)) {
            for (Fingerprint fingerprint : fingerprints) {
                statement.setLong(1, run.id());
                statement.setLong(2, fingerprint.submissionId());
                statement.setLong(3, fingerprint.sourceFileId());
                statement.setLong(4, fingerprint.hash());
                statement.setInt(5, fingerprint.position());
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    public Set<Long> findSharedHashes(AnalysisRun run, Submission first, Submission second,
                                      Connection connection) throws SQLException {
        Set<Long> hashes = new HashSet<>();

        try (PreparedStatement statement = connection.prepareStatement(FIND_SHARED_HASHES)) {
            statement.setLong(1, run.id());
            statement.setLong(2, first.id());
            statement.setLong(3, second.id());

            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    hashes.add(rows.getLong("hash"));
                }
            }
        }

        return Set.copyOf(hashes);
    }
}
