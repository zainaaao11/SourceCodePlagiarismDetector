package com.plagiarism.demo;

import com.plagiarism.application.ImportService;
import com.plagiarism.domain.Assignment;
import com.plagiarism.persistence.DatabaseConnection;
import com.plagiarism.persistence.dao.JdbcImportTransaction;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public final class ImportDemo {
    private static final Path SAMPLE_FOLDER = Path.of("examples", "import-demo", "submissions");

    private static final String FIND_ASSIGNMENT = """
            SELECT id, course_id, title, academic_year
            FROM assignment
            WHERE id = ?
            """;

    private ImportDemo() {}

    public static void main(String[] args) throws IOException, SQLException {
        if (args.length < 1 || args.length > 2) {
            throw new IllegalArgumentException("Usage: ImportDemo <assignment-id> [submissions-folder]");
        }

        long assignmentId = parseAssignmentId(args[0]);
        Path input = args.length == 2 ? Path.of(args[1]) : SAMPLE_FOLDER;
        Assignment assignment = findAssignment(assignmentId);

        ImportService importer = new ImportService(new JdbcImportTransaction());
        importer.importSubmissions(input, assignment);
        System.out.printf("Imported submissions for assignment %d (%s) from %s.%n",
                assignment.id(), assignment.title(), input.toAbsolutePath().normalize());
    }

    private static long parseAssignmentId(String input) {
        try {
            long id = Long.parseLong(input);
            if (id > 0) {
                return id;
            }
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("The assignment ID must be a positive whole number", exception);
        }
        throw new IllegalArgumentException("The assignment ID must be a positive whole number");
    }

    private static Assignment findAssignment(long id) throws SQLException {
        try (Connection connection = DatabaseConnection.open();
             PreparedStatement statement = connection.prepareStatement(FIND_ASSIGNMENT)) {
            statement.setLong(1, id);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) {
                    throw new IllegalArgumentException("No assignment exists with ID " + id);
                }
                return new Assignment(rows.getLong("id"), rows.getLong("course_id"),
                        rows.getString("title"), rows.getString("academic_year"));
            }
        }
    }
}
