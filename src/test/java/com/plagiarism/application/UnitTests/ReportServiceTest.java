package com.plagiarism.application.UnitTests;

import com.plagiarism.application.ReportService;
import com.plagiarism.domain.AnalysisRun;
import com.plagiarism.domain.AnalysisStatus;
import com.plagiarism.domain.Assignment;
import com.plagiarism.domain.ComparisonResult;
import com.plagiarism.domain.Language;
import com.plagiarism.domain.Submission;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportServiceTest {
    private final ReportService reports = new ReportService();
    private final AnalysisRun run = new AnalysisRun(23, new Assignment(10, 4, "Résumé des tableaux", "2026-2027"),
            5, 4, "1.0", LocalDateTime.of(2026, 12, 13, 8, 10), AnalysisStatus.COMPLETED);

    @TempDir
    Path directory;

    @Test
    void writesNamesThresholdAndScoresAndPaginatesTheComparisonList() throws IOException {
        List<ComparisonResult> pairs = IntStream.rangeClosed(1, 43)
                .mapToObj(index -> new ComparisonResult(index, submission(index, 1), submission(43 + index, 2),
                        index == 43 ? 77.42 : 82.0))
                .toList();
        Path file = directory.resolve("analysis.pdf");
        reports.exportPdf(run, pairs, file, Map.of(1L, "Zoë Laurent", 2L, "Álvaro Núñez"), 75.0);

        try (PDDocument result = Loader.loadPDF(file.toFile())) {
            PDFTextStripper text = new PDFTextStripper();
            String contents = text.getText(result);
            assertTrue(result.getNumberOfPages() >= 3);
            assertTrue(contents.contains("Résumé des tableaux"));
            assertTrue(contents.contains("Zoë Laurent"));
            assertTrue(contents.contains("Álvaro Núñez"));
            assertTrue(contents.contains("Comparisons shown 43"));
            assertTrue(contents.contains("Minimum similarity 75.00%"));
            assertTrue(contents.contains("Submission #86"));
            assertTrue(contents.contains("77.42%"));
        }
    }

    @Test
    void exportsACompletedRunWithNoVisiblePairs() throws IOException {
        Path file = directory.resolve("empty.pdf");
        reports.exportPdf(run, List.of(), file);

        try (PDDocument result = Loader.loadPDF(file.toFile())) {
            assertEquals(1, result.getNumberOfPages());
            assertTrue(new PDFTextStripper().getText(result).contains("No comparisons in this report."));
        }
    }

    @Test
    void preservesADestinationWhenTheRunIsNotComplete() throws IOException {
        Path file = directory.resolve("existing.pdf");
        Files.writeString(file, "existing content");

        assertThrows(IllegalArgumentException.class,
                () -> reports.exportPdf(run.withStatus(AnalysisStatus.FAILED), List.of(), file));
        assertEquals("existing content", Files.readString(file));
    }

    private Submission submission(long id, long studentId) {
        return new Submission(id, run.assignment().id(), studentId, Language.JAVA, List.of());
    }
}
