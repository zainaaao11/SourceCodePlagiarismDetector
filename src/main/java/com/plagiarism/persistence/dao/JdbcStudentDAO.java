package com.plagiarism.persistence.dao;

import com.plagiarism.domain.Student;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public class JdbcStudentDAO implements StudentDAO {
    private static final String FIND_BY_NAME = """
            SELECT id, first_name, last_name
            FROM student
            WHERE last_name = ? AND first_name = ?
            ORDER BY id
            """;

    private static final String INSERT_STUDENT = """
            INSERT INTO student (first_name, last_name) VALUES (?, ?)
            """;

    private final Connection transactionConnection;

    public JdbcStudentDAO() {
        this(null);
    }

    JdbcStudentDAO(Connection transactionConnection) {
        this.transactionConnection = transactionConnection;
    }

    @Override
    public List<Student> findByName(String firstName, String lastName) {
        try {
            return JdbcImportTransaction.withConnection(transactionConnection,
                    connection -> findByName(connection, firstName, lastName));
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not look up student " + firstName + " " + lastName, exception);
        }
    }

    private List<Student> findByName(Connection connection, String firstName, String lastName)
            throws SQLException {
        String sql = transactionConnection == null ? FIND_BY_NAME : FIND_BY_NAME + "FOR UPDATE";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, lastName);
            statement.setString(2, firstName);
            List<Student> matches = new ArrayList<>();
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    // MySQL's name collation also matches different case and accents.
                    if (firstName.equals(rows.getString("first_name"))
                            && lastName.equals(rows.getString("last_name"))) {
                        matches.add(new Student(rows.getLong("id"), firstName, lastName));
                    }
                }
            }
            return List.copyOf(matches);
        }
    }

    @Override
    public Student save(Student student) {
        try {
            return JdbcImportTransaction.withConnection(transactionConnection,
                    connection -> insertStudent(connection, student));
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not save student " + student.firstName()
                    + " " + student.lastName(), exception);
        }
    }

    private Student insertStudent(Connection connection, Student student) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(INSERT_STUDENT, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, student.firstName());
            statement.setString(2, student.lastName());
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("No ID returned for the inserted student");
                }
                return new Student(keys.getLong(1), student.firstName(), student.lastName());
            }
        }
    }
}
