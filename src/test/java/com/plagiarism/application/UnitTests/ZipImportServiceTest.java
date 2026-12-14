package com.plagiarism.application.UnitTests;

import com.plagiarism.application.ImportService;
import com.plagiarism.domain.Assignment;
import com.plagiarism.domain.Language;
import com.plagiarism.domain.SourceFile;
import com.plagiarism.domain.Student;
import com.plagiarism.domain.Submission;
import com.plagiarism.persistence.dao.StudentDAO;
import com.plagiarism.persistence.dao.SubmissionDAO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ZipImportServiceTest {
    private final Assignment assignment = new Assignment(10, 3, "Import", "2026-2027");
    private final List<Student> students = new ArrayList<>();
    private final List<Submission> submissions = new ArrayList<>();
    private int transactions;

    @TempDir
    Path directory;

    @Test
    void importsTheStudentFoldersAtTheZipRoot() throws IOException {
        Path archive = createArchive(Map.of(
                "Ada_Lovelace/Main.java", "class Main {}",
                "Ada_Lovelace/src/Helper.java", "class Helper {}",
                "Ada_Lovelace/readme.txt", "ignored",
                "Grace_Hopper/solution.py", "print('résultat')\n"
        ));

        importer().importSubmissions(archive, assignment);

        assertEquals(1, transactions);
        assertEquals(List.of(new Student(1, "Ada", "Lovelace"), new Student(2, "Grace", "Hopper")), students);
        assertEquals(List.of(Language.JAVA, Language.PYTHON), submissions.stream().map(Submission::language).toList());
        assertEquals(List.of("Main.java", "src/Helper.java"),
                submissions.get(0).files().stream().map(SourceFile::relativePath).toList());
        assertEquals("print('résultat')\n", submissions.get(1).files().get(0).content());
    }

    @Test
    void importsAnArchiveContainingTheParentSubmissionsFolder() throws IOException {
        Path archive = createArchive(Map.of(
                "submissions/Ada_Lovelace/src/Main.java", "class Main {}",
                "submissions/Grace_Hopper/Main.java", "class Main {}",
                "__MACOSX/._submissions", "ignored"
        ));

        importer().importSubmissions(archive, assignment);

        assertEquals(2, submissions.size());
        assertEquals("src/Main.java", submissions.get(0).files().get(0).relativePath());
    }

    @Test
    void rejectsAnInvalidArchiveBeforeOpeningATransaction() throws IOException {
        Path archive = directory.resolve("bad.ZIP");
        Files.writeString(archive, "This file is not a ZIP archive.");

        assertThrows(IOException.class, () -> importer().importSubmissions(archive, assignment));
        assertEquals(0, transactions);
        assertEquals(List.of(), submissions);
    }

    private Path createArchive(Map<String, String> entries) throws IOException {
        Path archive = directory.resolve("submissions.ZIP");
        try (ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(archive))) {
            for (Map.Entry<String, String> entry : entries.entrySet()) {
                output.putNextEntry(new ZipEntry(entry.getKey()));
                output.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
                output.closeEntry();
            }
        }
        return archive;
    }

    private ImportService importer() {
        return new ImportService(work -> {
            transactions++;
            work.accept(new StudentDAO() {
                @Override
                public List<Student> findByName(String firstName, String lastName) {
                    return List.of();
                }

                @Override
                public Student save(Student student) {
                    Student saved = new Student(students.size() + 1, student.firstName(), student.lastName());
                    students.add(saved);
                    return saved;
                }
            }, new SubmissionDAO() {
                @Override
                public void save(Submission submission, List<SourceFile> files) {
                    assertEquals(submission.files(), files);
                    submissions.add(submission);
                }

                @Override
                public List<Submission> findForAnalysis(Assignment assignment) {
                    throw new AssertionError("The importer should not load submissions for analysis");
                }
            });
        });
    }
}
