package com.plagiarism.domain;

public record Fingerprint(long id, long submissionId, long sourceFileId, long hash, int position) {}
