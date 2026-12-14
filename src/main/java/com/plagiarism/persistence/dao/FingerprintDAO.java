package com.plagiarism.persistence.dao;

import com.plagiarism.domain.AnalysisRun;
import com.plagiarism.domain.Fingerprint;
import com.plagiarism.domain.Submission;

import java.util.List;
import java.util.Set;

public interface FingerprintDAO {
    void saveBatch(AnalysisRun run, List<Fingerprint> fingerprints);

    Set<Long> findSharedHashes(AnalysisRun run, Submission first, Submission second);
}
