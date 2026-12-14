package com.plagiarism.application;

import com.plagiarism.domain.Assignment;
import com.plagiarism.domain.Language;
import com.plagiarism.domain.SourceFile;
import com.plagiarism.domain.Student;
import com.plagiarism.domain.Submission;
import com.plagiarism.persistence.dao.ImportTransaction;
import com.plagiarism.persistence.dao.StudentDAO;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.ProviderNotFoundException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipException;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

public class ImportService {
    private final ImportTransaction transaction;

    public ImportService(ImportTransaction transaction) {
        this.transaction = Objects.requireNonNull(transaction, "transaction");
    }

    public void importSubmissions(Path input, Assignment assignment) throws IOException {
        validateAssignment(assignment);
        List<ImportEntry> entries = readInput(input, true);
        transaction.run((students, submissions) -> {
            for (ImportEntry entry : entries) {
                Student student = findOrCreateStudent(students, entry.proposedStudent());
                submissions.save(submission(assignment, entry, student), entry.files());
            }
        });
    }

    public List<ImportEntry> prepareImport(Path input) throws IOException {
        return List.copyOf(readInput(input, false));
    }

    public void importReviewed(List<ImportEntry> entries, List<Student> decisions, Assignment assignment) {
        validateAssignment(assignment);
        if (entries.isEmpty() || entries.size() != decisions.size()) {
            throw new IllegalArgumentException("Confirm a student for every imported folder");
        }
        List<Student> reviewed = decisions.stream().map(this::validateStudent).toList();
        transaction.run((students, submissions) -> {
            Set<Long> assignedStudents = new HashSet<>();
            for (int i = 0; i < entries.size(); i++) {
                ImportEntry entry = entries.get(i);
                Student chosen = reviewed.get(i);
                Student student = chosen.id() == 0 ? students.save(chosen)
                        : findConfirmedStudent(students, chosen);
                if (!assignedStudents.add(student.id())) {
                    throw new IllegalArgumentException("More than one folder was assigned to student #" + student.id());
                }
                submissions.save(submission(assignment, entry, student), entry.files());
            }
        });
    }

    private static void validateAssignment(Assignment assignment) {
        Objects.requireNonNull(assignment, "assignment");
        if (assignment.id() <= 0) {
            throw new IllegalArgumentException("Select a saved assignment before importing submissions");
        }
    }

    private Submission submission(Assignment assignment, ImportEntry entry, Student student) {
        return new Submission(0, assignment.id(), student.id(), entry.language(), entry.files());
    }

    private Student findConfirmedStudent(StudentDAO students, Student chosen) {
        return students.findByName(chosen.firstName(), chosen.lastName()).stream()
                .filter(student -> student.id() == chosen.id())
                .findFirst().orElseThrow(() -> new IllegalArgumentException(
                        "Student #" + chosen.id() + " has changed. Review the import again."));
    }

    private List<ImportEntry> readInput(Path input, boolean requireNames) throws IOException {
        Objects.requireNonNull(input, "input");
        if (Files.isDirectory(input)) {
            return readSubmissions(studentFolders(input.toRealPath()), input, requireNames);
        }
        if (Files.isRegularFile(input) && input.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip")) {
            return readZip(input, requireNames);
        }
        throw new IllegalArgumentException("Select a folder or ZIP containing student folders: " + input);
    }

    private List<ImportEntry> readZip(Path input, boolean requireNames) throws IOException {
        try (FileSystem archive = FileSystems.newFileSystem(input.toRealPath())) {
            List<Path> folders = studentFolders(archive.getPath("/"));
            if (folders.size() == 1 && nameParts(folders.get(0)) == null) {
                List<Path> nested = studentFolders(folders.get(0));
                if (nested.stream().anyMatch(folder -> nameParts(folder) != null)) {
                    folders = nested;
                }
            }
            return readSubmissions(folders, input, requireNames);
        } catch (ZipException | ProviderNotFoundException exception) {
            throw new IOException("Could not read ZIP archive " + input, exception);
        }
    }

    private List<Path> studentFolders(Path input) throws IOException {
        try (Stream<Path> children = Files.list(input)) {
            return children.filter(path -> Files.isDirectory(path, NOFOLLOW_LINKS))
                    .filter(path -> !path.getFileName().toString().startsWith("."))
                    .filter(path -> !path.getFileName().toString().equals("__MACOSX"))
                    .sorted()
                    .toList();
        } catch (UncheckedIOException exception) {
            throw exception.getCause();
        }
    }

    private List<ImportEntry> readSubmissions(List<Path> folders, Path input, boolean requireNames) throws IOException {
        if (folders.isEmpty()) {
            throw new IllegalArgumentException("No student folders found in " + input);
        }
        List<ImportEntry> pending = new ArrayList<>();
        Set<Student> seenStudents = new HashSet<>();
        for (Path folder : folders) {
            String[] parts = nameParts(folder);
            if (requireNames && parts == null) {
                throw new IllegalArgumentException("Expected a First name_Last name folder: " + folder);
            }
            Student student = parts == null ? new Student(0, "", "") : new Student(0, parts[0].strip(), parts[1].strip());
            if (requireNames && !seenStudents.add(validateStudent(student))) {
                throw new IllegalArgumentException("Multiple folders name the same student: " + folder);
            }
            pending.add(readSubmission(folder, student));
        }
        return pending;
    }

    private Student validateStudent(Student student) {
        String firstName = student.firstName().strip();
        String lastName = student.lastName().strip();
        if (firstName.isBlank() || lastName.isBlank()
                || firstName.codePointCount(0, firstName.length()) > 120
                || lastName.codePointCount(0, lastName.length()) > 120) {
            throw new IllegalArgumentException("Student names must have 1 to 120 characters each");
        }
        return new Student(student.id(), firstName, lastName);
    }

    private String[] nameParts(Path folder) {
        String[] parts = folder.getFileName().toString().split("_", -1);
        return parts.length == 2 && !parts[0].isBlank() && !parts[1].isBlank() ? parts : null;
    }

    private ImportEntry readSubmission(Path folder, Student student) throws IOException {
        List<SourceFile> files = new ArrayList<>();
        Language language = null;
        int skippedFiles = 0;

        try (Stream<Path> paths = Files.walk(folder)) {
            for (Path path : paths.filter(file -> Files.isRegularFile(file, NOFOLLOW_LINKS))
                    .sorted().toList()) {
                Language fileLanguage = detectLanguage(path);
                if (fileLanguage == null) {
                    skippedFiles++;
                    continue;
                }
                if (language != null && language != fileLanguage) {
                    throw new IllegalArgumentException("A submission must use one language: " + folder);
                }

                language = fileLanguage;
                String relativePath = folder.relativize(path).toString().replace(folder.getFileSystem().getSeparator(), "/");
                if (relativePath.codePointCount(0, relativePath.length()) > 512) {
                    throw new IllegalArgumentException("Source path is longer than 512 characters: " + relativePath);
                }
                files.add(new SourceFile(0, relativePath, readSourceFile(path)));
            }
        } catch (UncheckedIOException exception) {
            throw exception.getCause();
        }
        if (files.isEmpty()) {
            throw new IllegalArgumentException("No .java or .py files found in " + folder);
        }
        return new ImportEntry(folder.getFileName().toString(), student, language, files, skippedFiles);
    }

    private Language detectLanguage(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.endsWith(".java")) {
            return Language.JAVA;
        }
        if (name.endsWith(".py")) {
            return Language.PYTHON;
        }
        return null;
    }

    private String readSourceFile(Path file) throws IOException {
        try {
            return Files.readString(file);
        } catch (IOException exception) {
            throw new IOException("Could not read UTF-8 source file " + file, exception);
        }
    }

    private Student findOrCreateStudent(StudentDAO students, Student candidate) {
        List<Student> matches = students.findByName(candidate.firstName(), candidate.lastName());
        if (matches.size() > 1) {
            throw new IllegalStateException("More than one student matches "
                    + candidate.firstName() + " " + candidate.lastName());
        }
        return matches.isEmpty() ? students.save(candidate) : matches.get(0);
    }

    public record ImportEntry(String folder, Student proposedStudent, Language language,
                              List<SourceFile> files, int skippedFiles) {
        public ImportEntry {
            files = List.copyOf(files);
        }
    }
}
