package com.plagiarism.persistence.dao;

import com.plagiarism.domain.AnalysisRun;
import com.plagiarism.persistence.DatabaseConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

public class JdbcAnalysisRunDAO implements AnalysisRunDAO {
    private static final String INSERT_RUN = """
            INSERT INTO analysis_run (assignment_id, k, w, algorithm_version, created_at, status)
            VALUES (?, ?, ?, ?, ?, ?)
            """;

    private static final String UPDATE_STATUS = """
            UPDATE analysis_run SET status = ? WHERE id = ?
            """;

    @Override
    public AnalysisRun save(AnalysisRun run) {
        try (Connection connection = DatabaseConnection.open()) {
            return save(run, connection);
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not save the analysis run", exception);
        }
    }

    @Override
    public void updateStatus(AnalysisRun run) {
        try (Connection connection = DatabaseConnection.open()) {
            updateStatus(run, connection);
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not update analysis run " + run.id(), exception);
        }
    }

    // A caller can supply a connection to include the insert in its transaction.
    public AnalysisRun save(AnalysisRun run, Connection connection) throws SQLException {
        LocalDateTime createdAt = run.createdAt().truncatedTo(ChronoUnit.MICROS);
        try (PreparedStatement statement =
                     connection.prepareStatement(INSERT_RUN, Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, run.assignment().id());
            statement.setInt(2, run.k());
            statement.setInt(3, run.w());
            statement.setString(4, run.algorithmVersion());
            statement.setObject(5, createdAt);
            statement.setString(6, run.status().name());
            statement.executeUpdate();

            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (keys.next()) {
                    return new AnalysisRun(keys.getLong(1), run.assignment(), run.k(), run.w(),
                            run.algorithmVersion(), createdAt, run.status());
                }
                throw new SQLException("MySQL did not return an ID for the analysis run");
            }
        }
    }

    public void updateStatus(AnalysisRun run, Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(UPDATE_STATUS)) {
            statement.setString(1, run.status().name());
            statement.setLong(2, run.id());

            if (statement.executeUpdate() != 1) {
                throw new SQLException("No analysis run found for ID " + run.id());
            }
        }
    }
}
