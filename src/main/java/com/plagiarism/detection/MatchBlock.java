package com.plagiarism.detection;

public record MatchBlock(long fileAId, long fileBId,
                         int startOffsetA, int endOffsetA,
                         int startOffsetB, int endOffsetB) {}
