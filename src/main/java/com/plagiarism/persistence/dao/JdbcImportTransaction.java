package com.plagiarism.persistence.dao;

import com.plagiarism.persistence.DatabaseConnection;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.function.BiConsumer;

public class JdbcImportTransaction implements ImportTransaction {
    @Override
    public void run(BiConsumer<StudentDAO, SubmissionDAO> work) {
        try {
            inTransaction(connection -> {
                work.accept(new JdbcStudentDAO(connection), new JdbcSubmissionDAO(connection));
                return null;
            });
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not commit the submission import", exception);
        }
    }

    static <T> T withConnection(Connection existing, SqlOperation<T> operation) throws SQLException {
        if (existing != null) {
            return operation.execute(existing);
        }
        try (Connection connection = DatabaseConnection.open()) {
            return operation.execute(connection);
        }
    }

    static <T> T inTransaction(SqlOperation<T> operation) throws SQLException {
        try (Connection connection = DatabaseConnection.open()) {
            connection.setAutoCommit(false);
            try {
                T value = operation.execute(connection);
                connection.commit();
                return value;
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

    @FunctionalInterface
    interface SqlOperation<T> {
        T execute(Connection connection) throws SQLException;
    }
}
