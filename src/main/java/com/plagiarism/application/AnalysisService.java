package com.plagiarism.application;

import com.plagiarism.detection.fingerprinting.FingerprintGenerator;
import com.plagiarism.detection.fingerprinting.KGramHash;
import com.plagiarism.detection.normalization.Normalizer;
import com.plagiarism.detection.similarity.JaccardSimilarity;
import com.plagiarism.detection.tokenization.JavaTokenizer;
import com.plagiarism.detection.tokenization.PythonTokenizer;
import com.plagiarism.detection.tokenization.Token;
import com.plagiarism.detection.tokenization.Tokenizer;
import com.plagiarism.domain.AnalysisRun;
import com.plagiarism.domain.AnalysisStatus;
import com.plagiarism.domain.Assignment;
import com.plagiarism.domain.ComparisonResult;
import com.plagiarism.domain.Fingerprint;
import com.plagiarism.domain.SourceFile;
import com.plagiarism.domain.Submission;
import com.plagiarism.persistence.dao.AnalysisRunDAO;
import com.plagiarism.persistence.dao.ComparisonResultDAO;
import com.plagiarism.persistence.dao.FingerprintDAO;
import com.plagiarism.persistence.dao.SubmissionDAO;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public class AnalysisService {
    private static final String ALGORITHM_VERSION = "1.0";

    private final SubmissionDAO submissionDAO;
    private final AnalysisRunDAO runDAO;
    private final FingerprintDAO fingerprintDAO;
    private final ComparisonResultDAO resultDAO;
    private final Normalizer normalizer = new Normalizer();
    private final JaccardSimilarity jaccard = new JaccardSimilarity();

    public AnalysisService(
            SubmissionDAO submissionDAO,
            AnalysisRunDAO runDAO,
            FingerprintDAO fingerprintDAO,
            ComparisonResultDAO resultDAO
    ) {
        this.submissionDAO = submissionDAO;
        this.runDAO = runDAO;
        this.fingerprintDAO = fingerprintDAO;
        this.resultDAO = resultDAO;
    }

    public AnalysisRun analyze(Assignment assignment, int k, int w) {
        Objects.requireNonNull(assignment, "assignment");
        FingerprintGenerator generator = new FingerprintGenerator(k, w);
        AnalysisRun run = runDAO.save(new AnalysisRun(
                0, assignment, k, w, ALGORITHM_VERSION,
                LocalDateTime.now(), AnalysisStatus.RUNNING
        ));

        try {
            List<Submission> submissions = submissionDAO.findForAnalysis(assignment)
                    .stream()
                    .sorted(Comparator.comparingLong(Submission::id))
                    .toList();

            List<Fingerprint> fingerprints = new ArrayList<>();
            List<PreparedSubmission> prepared = new ArrayList<>(submissions.size());

            for (Submission submission : submissions) {
                prepared.add(prepare(submission, generator, fingerprints));
            }

            List<ComparisonResult> results = comparePairs(prepared);
            fingerprintDAO.saveBatch(run, fingerprints);
            resultDAO.saveBatch(run, results);

            AnalysisRun completed = run.withStatus(AnalysisStatus.COMPLETED);
            runDAO.updateStatus(completed);
            return completed;
        } catch (RuntimeException failure) {
            try {
                runDAO.updateStatus(run.withStatus(AnalysisStatus.FAILED));
            } catch (RuntimeException statusFailure) {
                if (failure != statusFailure) {
                    failure.addSuppressed(statusFailure);
                }
            }
            throw failure;
        }
    }

    public List<ComparisonResult> getResults(AnalysisRun run, double threshold) {
        if (!(threshold >= 0.0 && threshold <= 100.0)) {
            throw new IllegalArgumentException("threshold must be between 0 and 100");
        }
        if (run.status() != AnalysisStatus.COMPLETED) {
            return List.of();
        }

        return resultDAO.findByRun(run).stream()
                .filter(result -> result.similarity() >= threshold)
                .toList();
    }

    private PreparedSubmission prepare(
            Submission submission,
            FingerprintGenerator generator,
            List<Fingerprint> fingerprints
    ) {
        Tokenizer tokenizer = switch (submission.language()) {
            case JAVA -> new JavaTokenizer();
            case PYTHON -> new PythonTokenizer();
        };

        List<SourceFile> files = submission.files().stream()
                .sorted(Comparator.comparing(SourceFile::relativePath)
                        .thenComparingLong(SourceFile::id))
                .toList();

        Set<Long> hashes = new HashSet<>();
        for (SourceFile file : files) {
            List<Token> tokens = normalizer.normalize(tokenizer.tokenize(file.content()));

            for (KGramHash fingerprint : generator.generate(tokens)) {
                hashes.add(fingerprint.hash());
                fingerprints.add(new Fingerprint(
                        0,
                        submission.id(),
                        file.id(),
                        fingerprint.hash(),
                        fingerprint.gram().startTokenIndex()
                ));
            }
        }

        return new PreparedSubmission(submission, hashes);
    }

    private List<ComparisonResult> comparePairs(List<PreparedSubmission> submissions) {
        List<ComparisonResult> results = new ArrayList<>();

        for (int i = 0; i < submissions.size(); i++) {
            PreparedSubmission first = submissions.get(i);

            for (int j = i + 1; j < submissions.size(); j++) {
                PreparedSubmission second = submissions.get(j);
                if (first.submission().studentId() == second.submission().studentId()
                        || first.submission().language() != second.submission().language()) {
                    continue;
                }
                double percentage = jaccard.score(first.hashes(), second.hashes()) * 100;

                results.add(new ComparisonResult(
                        0, first.submission(), second.submission(), percentage
                ));
            }
        }

        return results;
    }

    private record PreparedSubmission(Submission submission, Set<Long> hashes) {}
}