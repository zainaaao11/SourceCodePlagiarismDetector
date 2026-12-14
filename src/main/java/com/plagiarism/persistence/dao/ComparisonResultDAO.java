package com.plagiarism.persistence.dao;

import com.plagiarism.domain.AnalysisRun;
import com.plagiarism.domain.ComparisonResult;

import java.util.List;

public interface ComparisonResultDAO {
    void saveBatch(AnalysisRun run, List<ComparisonResult> results);

    List<ComparisonResult> findByRun(AnalysisRun run);
}