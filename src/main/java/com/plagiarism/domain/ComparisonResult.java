package com.plagiarism.domain;

public record ComparisonResult(
        long id,
        Submission submissionA,
        Submission submissionB,
        double similarity
) {}