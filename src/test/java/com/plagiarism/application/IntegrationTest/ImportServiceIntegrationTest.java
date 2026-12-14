package com.plagiarism.application.IntegrationTest;

import com.plagiarism.persistence.MySqlIntegrationSupport;
import com.plagiarism.application.AnalysisService;
import com.plagiarism.application.ImportService;
import com.plagiarism.domain.AnalysisRun;
import com.plagiarism.domain.AnalysisStatus;
import com.plagiarism.domain.Assignment;
import com.plagiarism.domain.ComparisonResult;
import com.plagiarism.domain.Language;
import com.plagiarism.domain.SourceFile;
import com.plagiarism.domain.Student;
import com.plagiarism.domain.Submission;
import com.plagiarism.persistence.DatabaseConnection;
import com.plagiarism.persistence.dao.JdbcAnalysisRunDAO;
import com.plagiarism.persistence.dao.JdbcComparisonResultDAO;
import com.plagiarism.persistence.dao.JdbcFingerprintDAO;
import com.plagiarism.persistence.dao.JdbcImportTransaction;
import com.plagiarism.persistence.dao.JdbcStudentDAO;
import com.plagiarism.persistence.dao.JdbcSubmissionDAO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ImportServiceIntegrationTest extends MySqlIntegrationSupport {
    private static final String JAVA_SOURCE = """
            class Sum {
                int total(int[] values) {
                    int result = 0;
                    for (int value : values) {
                        result += value;
                    }
                    return result;
                }
            }
            """;

    private final JdbcStudentDAO students = new JdbcStudentDAO();
    private final JdbcSubmissionDAO submissions = new JdbcSubmissionDAO();
    private final ImportService importer = new ImportService(new JdbcImportTransaction());
    private final String lastName = "Import Test " + UUID.randomUUID();
    private Assignment assignment;

    @TempDir
    Path input;

    @BeforeEach
    void createAssignment() throws SQLException {
        try (Connection connection = DatabaseConnection.open()) {
            connection.setAutoCommit(false);
            long courseId = insert(connection, "INSERT INTO course (name) VALUES (?)", lastName);
            long assignmentId = insert(connection,
                    "INSERT INTO assignment (course_id, title, academic_year) VALUES (?, ?, ?)",
                    courseId, "Import test", "2026-2027");
            connection.commit();
            assignment = new Assignment(assignmentId, courseId, "Import test", "2026-2027");
        }
    }

    @AfterEach
    void removeTestData() throws SQLException {
        if (assignment == null) {
            return;
        }
        try (Connection connection = DatabaseConnection.open()) {
            connection.setAutoCommit(false);
            long id = assignment.id();
            delete(connection, """
                    DELETE c FROM comparison_result c JOIN analysis_run r ON r.id = c.run_id
                    WHERE r.assignment_id = ?
                    """, id);
            delete(connection, """
                    DELETE f FROM fingerprint f JOIN analysis_run r ON r.id = f.run_id
                    WHERE r.assignment_id = ?
                    """, id);
            delete(connection, "DELETE FROM analysis_run WHERE assignment_id = ?", id);
            delete(connection, """
                    DELETE f FROM source_file f JOIN submission s ON s.id = f.submission_id
                    WHERE s.assignment_id = ?
                    """, id);
            delete(connection, "DELETE FROM submission WHERE assignment_id = ?", id);
            delete(connection, "DELETE FROM student WHERE last_name = ?", lastName);
            delete(connection, "DELETE FROM assignment WHERE id = ?", id);
            delete(connection, "DELETE FROM course WHERE id = ?", assignment.courseId());
            connection.commit();
        }
    }

    @Test
    void importsNestedFilesAndAnalyzesTheSavedSubmissions() throws IOException {
        write("Ada", "src/Sum.java", JAVA_SOURCE);
        write("Ada", "src/Helper.java", "class Helper {}\n");
        write("Ada", "README.md", "Submission notes");
        write("Grace", "app/Sum.java", JAVA_SOURCE);

        importer.importSubmissions(input, assignment);

        List<Submission> saved = submissions.findForAnalysis(assignment);
        assertEquals(2, saved.size());
        Submission ada = saved.get(0);
        assertEquals(students.findByName("Ada", lastName).get(0).id(), ada.studentId());
        assertEquals(Language.JAVA, ada.language());
        assertEquals(List.of("src/Helper.java", "src/Sum.java"),
                ada.files().stream().map(SourceFile::relativePath).toList());
        assertEquals(JAVA_SOURCE, ada.files().get(1).content());
        assertTrue(ada.files().stream().allMatch(file -> file.id() > 0));

        JdbcFingerprintDAO fingerprintDAO = new JdbcFingerprintDAO();
        AnalysisService analysis = new AnalysisService(submissions, new JdbcAnalysisRunDAO(),
                fingerprintDAO, new JdbcComparisonResultDAO());
        AnalysisRun run = analysis.analyze(assignment, 5, 4);

        assertEquals(AnalysisStatus.COMPLETED, run.status());
        List<ComparisonResult> results = analysis.getResults(run, 100.0);
        assertEquals(1, results.size());
        assertEquals(100.0, results.get(0).similarity());
        assertEquals(ada, results.get(0).submissionA());
        assertEquals(saved.get(1), results.get(0).submissionB());
        assertFalse(fingerprintDAO.findSharedHashes(run, ada, saved.get(1)).isEmpty());
    }

    @Test
    void preservesUtf8PythonAndReusesTheMatchingStudent() throws IOException {
        Student existing = students.save(new Student(0, "Zoë", lastName));
        students.save(new Student(0, "Zoe", lastName));
        String source = "def saluer():\n    return \"Bonjour, Zoë\"\n";
        write("Zoë", "package/greeting.PY", source);

        importer.importSubmissions(input, assignment);

        assertEquals(List.of(existing), students.findByName("Zoë", lastName));
        List<Submission> saved = submissions.findForAnalysis(assignment);
        assertEquals(1, saved.size());
        assertEquals(existing.id(), saved.get(0).studentId());
        assertEquals(Language.PYTHON, saved.get(0).language());
        assertEquals("package/greeting.PY", saved.get(0).files().get(0).relativePath());
        assertEquals(source, saved.get(0).files().get(0).content());
    }

    @Test
    void rejectsMixedLanguagesWithoutSavingAnySubmissions() throws IOException, SQLException {
        write("Ada", "Sum.java", JAVA_SOURCE);
        write("Grace", "Sum.java", JAVA_SOURCE);
        write("Grace", "sum.py", "print(1)\n");

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> importer.importSubmissions(input, assignment));

        assertTrue(error.getMessage().contains("one language"));
        assertEquals(0, submissionCount());
        assertTrue(students.findByName("Ada", lastName).isEmpty());
    }

    @Test
    void rollsBackEarlierStudentsAndFilesWhenALaterStudentIsAmbiguous() throws IOException, SQLException {
        Student ambiguous = new Student(0, "Grace", lastName);
        students.save(ambiguous);
        students.save(ambiguous);
        write("Ada", "Sum.java", JAVA_SOURCE);
        write("Grace", "Sum.java", JAVA_SOURCE);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> importer.importSubmissions(input, assignment));

        assertTrue(error.getMessage().contains("More than one student matches"));
        assertEquals(0, submissionCount());
        assertTrue(students.findByName("Ada", lastName).isEmpty());
        assertEquals(2, students.findByName("Grace", lastName).size());
    }

    @Test
    void rollsBackAStandaloneSubmissionWhenASourceFileInsertFails() throws SQLException {
        Student ada = students.save(new Student(0, "Ada", lastName));
        SourceFile file = new SourceFile(0, "Sum.java", JAVA_SOURCE);
        List<SourceFile> files = List.of(file, file);
        Submission submission = new Submission(0, assignment.id(), ada.id(), Language.JAVA, files);

        assertThrows(IllegalStateException.class, () -> submissions.save(submission, files));

        assertEquals(0, submissionCount());
    }

    @Test
    void confirmsAnExistingStudentIdAfterCorrectingAnInvalidFolderName() throws Exception {
        Student one = students.save(new Student(0, "Ada", lastName));
        Student two = students.save(new Student(0, "Ada", lastName));
        Path folder = Files.createDirectory(input.resolve("Unknown"));
        Files.writeString(folder.resolve("Sum.java"), JAVA_SOURCE);
        var review = importer.prepareImport(input);
        assertEquals("", review.get(0).proposedStudent().firstName());
        importer.importReviewed(review, List.of(two), assignment);
        assertEquals(two.id(), submissions.findForAnalysis(assignment).get(0).studentId());
        assertTrue(one.id() != two.id());
    }

    @Test
    void rejectsReimportWithoutReplacingStoredContent() throws Exception {
        write("Ada", "Sum.java", JAVA_SOURCE);
        importer.importSubmissions(input, assignment);
        write("Ada", "Sum.java", "class NewVersion {}");
        var failure = assertThrows(IllegalArgumentException.class, () -> importer.importSubmissions(input, assignment));
        assertTrue(failure.getMessage().contains("already has a submission"));
        assertEquals(1, submissionCount());
        assertEquals(JAVA_SOURCE, submissions.findForAnalysis(assignment).get(0).files().get(0).content());
    }

    private void write(String firstName, String relativePath, String content) throws IOException {
        Path path = input.resolve(firstName + "_" + lastName).resolve(relativePath);
        Files.createDirectories(path.getParent());
        Files.writeString(path, content);
    }

    private int submissionCount() throws SQLException {
        try (Connection connection = DatabaseConnection.open();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT COUNT(*) FROM submission WHERE assignment_id = ?")) {
            statement.setLong(1, assignment.id());
            try (ResultSet rows = statement.executeQuery()) {
                assertTrue(rows.next());
                return rows.getInt(1);
            }
        }
    }

    private long insert(Connection connection, String sql, Object... values) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            for (int i = 0; i < values.length; i++) {
                statement.setObject(i + 1, values[i]);
            }
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                assertTrue(keys.next());
                return keys.getLong(1);
            }
        }
    }

    private void delete(Connection connection, String sql, Object value) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, value);
            statement.executeUpdate();
        }
    }
}
