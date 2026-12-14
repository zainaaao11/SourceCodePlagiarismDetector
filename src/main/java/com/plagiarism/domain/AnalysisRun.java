package com.plagiarism.domain;

import java.time.LocalDateTime;

public record AnalysisRun(long id, Assignment assignment, int k, int w,
                          String algorithmVersion, LocalDateTime createdAt, AnalysisStatus status) {
    public AnalysisRun withStatus(AnalysisStatus newStatus) {
        return new AnalysisRun(id, assignment, k, w, algorithmVersion, createdAt, newStatus);
    }
}
