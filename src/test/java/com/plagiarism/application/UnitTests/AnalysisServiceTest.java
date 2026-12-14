package com.plagiarism.application.UnitTests;

import com.plagiarism.application.AnalysisService;
import com.plagiarism.domain.AnalysisRun;
import com.plagiarism.domain.AnalysisStatus;
import com.plagiarism.domain.Assignment;
import com.plagiarism.domain.ComparisonResult;
import com.plagiarism.domain.Fingerprint;
import com.plagiarism.domain.Language;
import com.plagiarism.domain.SourceFile;
import com.plagiarism.domain.Submission;
import com.plagiarism.persistence.dao.AnalysisRunDAO;
import com.plagiarism.persistence.dao.ComparisonResultDAO;
import com.plagiarism.persistence.dao.FingerprintDAO;
import com.plagiarism.persistence.dao.SubmissionDAO;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnalysisServiceTest {
    private static final String FIRST_SOURCE = """
            class SumLeft {
                int sum(int[] values) {
                    int total = 0;
                    for (int value : values) {
                        total += value;
                    }
                    return total;
                }
            }
            """;

    private static final String SECOND_SOURCE = """
            class SumRight {
                int add(int[] numbers) {
                    if (numbers.length == 0) {
                        return 0;
                    }
                    int result = 0;
                    for (int item : numbers) {
                        result += item;
                    }
                    return result;
                }
            }
            """;

    private final Assignment assignment = new Assignment(1, 3, "Sum an array", "2026–2027");
    private final Submission first = submission(10, "SumLeft.java", FIRST_SOURCE);
    private final Submission second = submission(20, "SumRight.java", SECOND_SOURCE);
    private final RecordingRunDAO runs = new RecordingRunDAO();
    private final RecordingResultDAO results = new RecordingResultDAO();
    private final Map<Long, List<Fingerprint>> savedFingerprints = new HashMap<>();

    @Test
    void savesOneRunAndOneComparisonForTwoSubmissions() {
        AnalysisService service = service(List.of(second, first));

        AnalysisRun run = service.analyze(assignment, 5, 4);

        assertEquals(1, runs.created.size());
        assertEquals(AnalysisStatus.RUNNING, runs.created.get(0).status());
        assertEquals(AnalysisStatus.COMPLETED, run.status());
        assertEquals(run, runs.byId.get(run.id()));
        assertEquals(assignment, run.assignment());
        assertEquals(5, run.k());
        assertEquals(4, run.w());

        List<ComparisonResult> saved = results.findByRun(run);
        assertEquals(1, saved.size());
        ComparisonResult result = saved.get(0);
        assertEquals(first, result.submissionA());
        assertEquals(second, result.submissionB());
        assertEquals((11.0 / 19) * 100, result.similarity(), 1e-9);
        assertEquals(saved, service.getResults(run, 50.0));
        assertTrue(service.getResults(run, 60.0).isEmpty());

        List<Fingerprint> fingerprints = savedFingerprints.get(run.id());
        assertTrue(fingerprints.stream().anyMatch(fingerprint ->
                fingerprint.submissionId() == first.id()
                        && fingerprint.sourceFileId() == first.files().get(0).id()));
        assertTrue(fingerprints.stream().anyMatch(fingerprint ->
                fingerprint.submissionId() == second.id()
                        && fingerprint.sourceFileId() == second.files().get(0).id()));
    }

    @Test
    void rerunningAnAssignmentPreservesThePreviousRun() {
        AnalysisService service = service(List.of(first, second));

        AnalysisRun firstRun = service.analyze(assignment, 5, 4);
        AnalysisRun secondRun = service.analyze(assignment, 5, 4);

        assertNotEquals(firstRun.id(), secondRun.id());
        assertEquals(1, service.getResults(firstRun, 0.0).size());
        assertEquals(service.getResults(firstRun, 0.0), service.getResults(secondRun, 0.0));
    }

    @Test
    void marksARunFailedWhenTokenizationFails() {
        Submission invalid = submission(30, "Invalid.java", "class Invalid { ` }");
        AnalysisService service = service(List.of(first, invalid));

        assertThrows(IllegalArgumentException.class, () -> service.analyze(assignment, 5, 4));

        assertEquals(1, runs.byId.size());
        AnalysisRun failed = runs.byId.values().iterator().next();
        assertEquals(AnalysisStatus.FAILED, failed.status());
        assertFalse(savedFingerprints.containsKey(failed.id()));
        assertTrue(service.getResults(failed, 0.0).isEmpty());
    }

    @Test
    void comparesOnlySubmissionsWrittenInTheSameLanguage() {
        Submission python = new Submission(30, assignment.id(), 900, Language.PYTHON,
                List.of(new SourceFile(930, "sum.py", "def add(a, b):\n    return a + b\n")));
        AnalysisService service = service(List.of(first, second, python));
        AnalysisRun run = service.analyze(assignment, 5, 4);
        List<ComparisonResult> pairs = service.getResults(run, 0);
        assertEquals(1, pairs.size());
        assertEquals(first, pairs.get(0).submissionA());
        assertEquals(second, pairs.get(0).submissionB());
    }

    private AnalysisService service(List<Submission> submissions) {
        return new AnalysisService(
                new SubmissionDAO() {
                    @Override
                    public void save(Submission submission, List<SourceFile> files) {
                        throw new AssertionError("Analysis should not save submissions");
                    }

                    @Override
                    public List<Submission> findForAnalysis(Assignment assignment) {
                        return submissions;
                    }
                },
                runs,
                new RecordingFingerprintDAO(),
                results
        );
    }

    private Submission submission(long id, String name, String source) {
        return new Submission(id, assignment.id(), id + 100, Language.JAVA,
                List.of(new SourceFile(id + 1_000, name, source)));
    }

    private class RecordingFingerprintDAO implements FingerprintDAO {
        @Override
        public void saveBatch(AnalysisRun run, List<Fingerprint> fingerprints) {
            savedFingerprints.put(run.id(), List.copyOf(fingerprints));
        }

        @Override
        public Set<Long> findSharedHashes(AnalysisRun run, Submission first, Submission second) {
            Set<Long> firstHashes = new HashSet<>();
            Set<Long> secondHashes = new HashSet<>();
            for (Fingerprint fingerprint : savedFingerprints.getOrDefault(run.id(), List.of())) {
                if (fingerprint.submissionId() == first.id()) {
                    firstHashes.add(fingerprint.hash());
                }
                if (fingerprint.submissionId() == second.id()) {
                    secondHashes.add(fingerprint.hash());
                }
            }
            firstHashes.retainAll(secondHashes);
            return firstHashes;
        }
    }

    private static class RecordingRunDAO implements AnalysisRunDAO {
        private final List<AnalysisRun> created = new ArrayList<>();
        private final Map<Long, AnalysisRun> byId = new HashMap<>();

        @Override
        public AnalysisRun save(AnalysisRun run) {
            AnalysisRun saved = new AnalysisRun(created.size() + 1L, run.assignment(),
                    run.k(), run.w(), run.algorithmVersion(), run.createdAt(), run.status());
            created.add(saved);
            byId.put(saved.id(), saved);
            return saved;
        }

        @Override
        public void updateStatus(AnalysisRun run) {
            byId.put(run.id(), run);
        }
    }

    private static class RecordingResultDAO implements ComparisonResultDAO {
        private final Map<Long, List<ComparisonResult>> byRun = new HashMap<>();

        @Override
        public void saveBatch(AnalysisRun run, List<ComparisonResult> results) {
            byRun.put(run.id(), List.copyOf(results));
        }

        @Override
        public List<ComparisonResult> findByRun(AnalysisRun run) {
            return byRun.getOrDefault(run.id(), List.of());
        }
    }
}
