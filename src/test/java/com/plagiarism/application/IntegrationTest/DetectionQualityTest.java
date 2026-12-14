package com.plagiarism.application.IntegrationTest;

import com.plagiarism.application.AnalysisService;
import com.plagiarism.application.ImportService;
import com.plagiarism.detection.MatchLocator;
import com.plagiarism.domain.AnalysisStatus;
import com.plagiarism.domain.Assignment;
import com.plagiarism.domain.ComparisonResult;
import com.plagiarism.persistence.DatabaseConnection;
import com.plagiarism.persistence.MySqlIntegrationSupport;
import com.plagiarism.persistence.dao.JdbcAnalysisRunDAO;
import com.plagiarism.persistence.dao.JdbcComparisonResultDAO;
import com.plagiarism.persistence.dao.JdbcFingerprintDAO;
import com.plagiarism.persistence.dao.JdbcImportTransaction;
import com.plagiarism.persistence.dao.JdbcSubmissionDAO;
import com.plagiarism.persistence.dao.JdbcWorkspaceDAO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DetectionQualityTest extends MySqlIntegrationSupport {
    @TempDir
    Path input;

    @Test
    void highlightsBothKnownPairsInTheTopFiveOfThirtySubmissions() throws Exception {
        Path fixture = Path.of("examples", "acceptance");
        String lastName = "Acceptance-" + UUID.randomUUID();
        try (var directories = Files.list(fixture)) {
            for (Path directory : directories.filter(Files::isDirectory).toList()) {
                String firstName = directory.getFileName().toString().split("_", 2)[0];
                Path copy = Files.createDirectories(input.resolve(firstName + "_" + lastName));
                try (var files = Files.list(directory)) {
                    for (Path file : files.toList()) {
                        Files.copy(file, copy.resolve(file.getFileName()));
                    }
                }
            }
        }

        JdbcWorkspaceDAO data = new JdbcWorkspaceDAO();
        Assignment assignment = data.createAssignment(0, lastName, "Known pairs", "2026-2027");
        try {
            var importer = new ImportService(new JdbcImportTransaction());
            var service = new AnalysisService(new JdbcSubmissionDAO(), new JdbcAnalysisRunDAO(),
                    new JdbcFingerprintDAO(), new JdbcComparisonResultDAO());
            importer.importSubmissions(input, assignment);
            assertEquals(30, data.countSubmissions(assignment.id()).submissions());

            var run = service.analyze(assignment, 5, 4);
            assertEquals(AnalysisStatus.COMPLETED, run.status());
            List<ComparisonResult> results = service.getResults(run, 0);
            assertEquals(435, results.size());
            Map<Long, String> names = data.findStudentNames(results.stream()
                    .flatMap(result -> java.util.stream.Stream.of(result.submissionA(), result.submissionB()))
                    .map(item -> item.studentId()).collect(java.util.stream.Collectors.toSet()));

            var locator = new MatchLocator();
            for (String line : Files.readAllLines(fixture.resolve("expected-pairs.tsv"))) {
                String[] expected = line.split("\t");
                Set<String> expectedNames = Set.of(expected[0] + " " + lastName, expected[1] + " " + lastName);
                var pair = results.stream().limit(5).filter(result -> expectedNames.equals(
                        Set.of(names.get(result.submissionA().studentId()), names.get(result.submissionB().studentId()))))
                        .findFirst().orElseThrow(() -> new AssertionError("Ruled-out known pair: " + line));
                var a = pair.submissionA();
                var b = pair.submissionB();
                var fileA = a.files().get(0);
                var fileB = b.files().get(0);
                var shared = data.findSharedFileFingerprints(run.id(), fileA.id(), fileB.id());
                var blocks = locator.locate(fileA, a.language(), fileB, b.language(), run, shared);
                assertFalse(blocks.isEmpty(), "Known copies must yield verified source ranges");
                assertTrue(blocks.stream().allMatch(block -> block.startOffsetA() < block.endOffsetA()
                        && block.startOffsetB() < block.endOffsetB()));
                System.out.printf(java.util.Locale.ROOT, "%s / %s: rank %d, %.2f%%, %d verified block(s)%n",
                        expected[0], expected[1], results.indexOf(pair) + 1, pair.similarity(), blocks.size());
            }
        } finally {
            clean(assignment, lastName);
        }
    }

    private void clean(Assignment assignment, String lastName) throws Exception {
        long id = assignment.id();
        try (Connection connection = DatabaseConnection.open()) {
            connection.setAutoCommit(false);
            execute(connection, "DELETE c FROM comparison_result c JOIN analysis_run r ON c.run_id=r.id WHERE r.assignment_id=?", id);
            execute(connection, "DELETE f FROM fingerprint f JOIN analysis_run r ON f.run_id=r.id WHERE r.assignment_id=?", id);
            execute(connection, "DELETE FROM analysis_run WHERE assignment_id=?", id);
            execute(connection, "DELETE f FROM source_file f JOIN submission s ON f.submission_id=s.id WHERE s.assignment_id=?", id);
            execute(connection, "DELETE FROM submission WHERE assignment_id=?", id);
            execute(connection, "DELETE FROM student WHERE last_name=?", lastName);
            execute(connection, "DELETE FROM assignment WHERE id=?", id);
            execute(connection, "DELETE FROM course WHERE id=?", assignment.courseId());
            connection.commit();
        }
    }

    private void execute(Connection connection, String sql, Object value) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, value);
            statement.executeUpdate();
        }
    }
}
