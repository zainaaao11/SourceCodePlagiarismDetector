package com.plagiarism.domain;

import java.util.List;

public record Submission(
        long id,
        long assignmentId,
        long studentId,
        Language language,
        List<SourceFile> files
) {
    public Submission {
        files = List.copyOf(files);
    }
}