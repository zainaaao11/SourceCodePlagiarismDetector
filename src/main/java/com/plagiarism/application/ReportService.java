package com.plagiarism.application;

import com.plagiarism.domain.AnalysisRun;
import com.plagiarism.domain.AnalysisStatus;
import com.plagiarism.domain.ComparisonResult;
import com.plagiarism.domain.Submission;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;

import java.awt.Color;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ReportService {
    private static final float MARGIN = 42;
    private static final float WIDTH = PDRectangle.A4.getWidth() - 2 * MARGIN;
    private static final float SCORE_WIDTH = 118;
    private static final float PAIR_WIDTH = (WIDTH - SCORE_WIDTH) / 2;
    private static final float X_SECOND = MARGIN + PAIR_WIDTH;
    private static final float X_SCORE = X_SECOND + PAIR_WIDTH;
    private static final float ROW_FONT = 10;
    private static final float LINE_HEIGHT = 13;
    private static final Color NAVY = new Color(0x172538);
    private static final Color MUTED = new Color(0x4B5D73);
    private static final Color TEAL = new Color(0x116C62);
    private static final Color TRACK = new Color(0xDCE8E5);
    private static final Color STRIPE = new Color(0xF2F6FA);
    private static final DateTimeFormatter RUN_TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm", Locale.ROOT);

    public void exportPdf(AnalysisRun run, List<ComparisonResult> results, Path destination) throws IOException {
        exportPdf(run, results, destination, Map.of(), null);
    }

    public void exportPdf(AnalysisRun run, List<ComparisonResult> results, Path destination,
                          Map<Long, String> studentNames, Double minimumSimilarity) throws IOException {
        if (run.status() != AnalysisStatus.COMPLETED) {
            throw new IllegalArgumentException("Select a completed analysis run to export a report");
        }

        Path target = destination.toAbsolutePath().normalize();
        Path staging = Files.createTempFile(target.getParent(), ".similarity-report-", ".pdf");
        try {
            writePdf(run, results, staging, studentNames, minimumSimilarity);
            try {
                Files.move(staging, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(staging, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(staging);
        }
    }

    private void writePdf(AnalysisRun run, List<ComparisonResult> results, Path file,
                          Map<Long, String> names, Double minimum) throws IOException {
        try (PDDocument document = new PDDocument()) {
            PDType0Font regular = loadFont(document, "/fonts/DejaVuSans.ttf");
            PDType0Font bold = loadFont(document, "/fonts/DejaVuSans-Bold.ttf");
            document.getDocumentInformation().setTitle("Source code similarity report - " + run.assignment().title());
            int index = 0;
            do {
                PDPage page = new PDPage(PDRectangle.A4);
                document.addPage(page);
                try (PDPageContentStream canvas = new PDPageContentStream(document, page)) {
                    float top = header(canvas, regular, bold, run, results.size(), minimum);
                    if (results.isEmpty()) {
                        text(canvas, regular, 11, MUTED, MARGIN, top - 22, "No comparisons in this report.");
                    }
                    while (index < results.size()) {
                        ComparisonResult result = results.get(index);
                        List<String> left = wrap(regular, studentName(result.submissionA(), names), ROW_FONT, PAIR_WIDTH - 20, 5);
                        List<String> right = wrap(regular, studentName(result.submissionB(), names), ROW_FONT, PAIR_WIDTH - 20, 5);
                        float height = 25 + LINE_HEIGHT * Math.max(left.size(), right.size());
                        if (top - height < 62) {
                            break;
                        }
                        row(canvas, regular, bold, top, height, index, result, left, right);
                        top -= height;
                        index++;
                    }
                    text(canvas, regular, 9, MUTED, MARGIN, 35, "Run #" + run.id());
                    text(canvas, regular, 9, MUTED, MARGIN + WIDTH - 58, 35, "Page " + document.getNumberOfPages());
                }
            } while (index < results.size());
            document.save(file.toFile());
        }
    }

    private PDType0Font loadFont(PDDocument document, String path) throws IOException {
        try (InputStream file = ReportService.class.getResourceAsStream(path)) {
            if (file == null) {
                throw new IOException("Missing report font " + path + ". Copy src/main/resources from the update ZIP.");
            }
            return PDType0Font.load(document, file);
        }
    }

    private float header(PDPageContentStream canvas, PDType0Font regular, PDType0Font bold, AnalysisRun run,
                         int count, Double minimum) throws IOException {
        float top = PDRectangle.A4.getHeight() - MARGIN;
        fill(canvas, TEAL, MARGIN, top - 4, WIDTH, 4);
        text(canvas, bold, 22, NAVY, MARGIN, top - 41, "Source code similarity report");
        float y = top - 71;
        for (String line : wrap(bold, run.assignment().title(), 15, WIDTH, 4)) {
            text(canvas, bold, 15, NAVY, MARGIN, y, line);
            y -= 19;
        }
        text(canvas, regular, 10, MUTED, MARGIN, y,
                "Academic year " + renderable(regular, run.assignment().academicYear()) + "    /    Run #" + run.id()
                        + "    /    " + RUN_TIME.format(run.createdAt()));
        text(canvas, regular, 10, MUTED, MARGIN, y - 18,
                "k = " + run.k() + "    /    w = " + run.w() + "    /    Comparisons shown " + count
                        + (minimum == null ? "" : "    /    Minimum similarity " + percentage(minimum)));
        y -= 55;
        fill(canvas, NAVY, MARGIN, y, WIDTH, 25);
        text(canvas, bold, 10, Color.WHITE, MARGIN + 10, y + 8, "Submission A");
        text(canvas, bold, 10, Color.WHITE, X_SECOND + 10, y + 8, "Submission B");
        text(canvas, bold, 10, Color.WHITE, X_SCORE + 10, y + 8, "Similarity");
        return y;
    }

    private void row(PDPageContentStream canvas, PDType0Font regular, PDType0Font bold, float top, float height,
                     int index, ComparisonResult comparison, List<String> left, List<String> right) throws IOException {
        if (index % 2 == 0) {
            fill(canvas, STRIPE, MARGIN, top - height, WIDTH, height);
        }
        submission(canvas, regular, MARGIN + 10, top, left, comparison.submissionA().id());
        submission(canvas, regular, X_SECOND + 10, top, right, comparison.submissionB().id());
        double score = comparison.similarity();
        text(canvas, bold, 11, TEAL, X_SCORE + 10, top - 16, percentage(score));
        float barWidth = SCORE_WIDTH - 20;
        fill(canvas, TRACK, X_SCORE + 10, top - 29, barWidth, 5);
        if (score > 0) {
            fill(canvas, TEAL, X_SCORE + 10, top - 29, (float) (barWidth * Math.min(score, 100) / 100), 5);
        }
    }

    private void submission(PDPageContentStream canvas, PDType0Font font, float x, float top,
                            List<String> lines, long id) throws IOException {
        float y = top - 16;
        for (String line : lines) {
            text(canvas, font, ROW_FONT, NAVY, x, y, line);
            y -= LINE_HEIGHT;
        }
        text(canvas, font, 8, MUTED, x, y, "Submission #" + id);
    }

    private String studentName(Submission submission, Map<Long, String> names) {
        return names.getOrDefault(submission.studentId(), "Student #" + submission.studentId());
    }

    private String percentage(double percentage) {
        return String.format(Locale.ROOT, "%.2f%%", percentage);
    }

    private List<String> wrap(PDType0Font font, String value, float size, float width, int maxLines) throws IOException {
        List<String> lines = new ArrayList<>();
        String remaining = renderable(font, value);
        while (!remaining.isEmpty()) {
            if (measure(font, remaining, size) <= width) {
                lines.add(remaining);
                break;
            }
            if (lines.size() == maxLines - 1) {
                int end = fittingPrefix(font, remaining, size, width - measure(font, "…", size));
                lines.add(remaining.substring(0, end).stripTrailing() + "…");
                break;
            }
            int end = fittingPrefix(font, remaining, size, width);
            int wordEnd = remaining.lastIndexOf(' ', end);
            int split = wordEnd > 0 ? wordEnd : end;
            lines.add(remaining.substring(0, split).stripTrailing());
            remaining = remaining.substring(split).stripLeading();
        }
        return lines;
    }

    private int fittingPrefix(PDType0Font font, String text, float size, float width) throws IOException {
        int end = 0;
        float used = 0;
        while (end < text.length()) {
            int next = text.offsetByCodePoints(end, 1);
            used += measure(font, text.substring(end, next), size);
            if (used > width && end > 0) {
                break;
            }
            end = next;
        }
        return end;
    }

    private String renderable(PDType0Font font, String text) throws IOException {
        String clean = text.replaceAll("[\\p{Cntrl}\\s]+", " ").strip();
        try {
            font.getStringWidth(clean);
            return clean;
        } catch (IllegalArgumentException unsupported) {
            StringBuilder result = new StringBuilder();
            for (int offset = 0; offset < clean.length();) {
                int point = clean.codePointAt(offset);
                String character = new String(Character.toChars(point));
                try {
                    font.getStringWidth(character);
                    result.append(character);
                } catch (IllegalArgumentException missingGlyph) {
                    result.append("[U+").append(Integer.toHexString(point).toUpperCase(Locale.ROOT)).append(']');
                }
                offset += Character.charCount(point);
            }
            return result.toString();
        }
    }

    private float measure(PDType0Font font, String text, float size) throws IOException {
        return font.getStringWidth(text) * size / 1000;
    }

    private void fill(PDPageContentStream canvas, Color color, float x, float y, float width, float height)
            throws IOException {
        canvas.setNonStrokingColor(color);
        canvas.addRect(x, y, width, height);
        canvas.fill();
    }

    private void text(PDPageContentStream canvas, PDType0Font font, float size, Color color,
                      float x, float y, String text) throws IOException {
        canvas.beginText();
        canvas.setFont(font, size);
        canvas.setNonStrokingColor(color);
        canvas.newLineAtOffset(x, y);
        canvas.showText(text);
        canvas.endText();
    }
}
