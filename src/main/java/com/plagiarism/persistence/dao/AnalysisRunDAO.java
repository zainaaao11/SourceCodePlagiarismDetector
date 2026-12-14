package com.plagiarism.persistence.dao;

import com.plagiarism.domain.AnalysisRun;

public interface AnalysisRunDAO {
    // Return the saved run with its assigned ID.
    AnalysisRun save(AnalysisRun run);

    void updateStatus(AnalysisRun run);
}
