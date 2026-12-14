package com.plagiarism.detection.similarity;

import java.util.Set;

public class JaccardSimilarity {
    public double score(Set<Long> first, Set<Long> second) {
        Set<Long> smaller = first;
        Set<Long> larger = second;

        if (first.size() > second.size()) {
            smaller = second;
            larger = first;
        }

        int shared = 0;
        for (long hash : smaller) {
            if (larger.contains(hash)) {
                shared++;
            }
        }

        long union = (long) first.size() + second.size() - shared;
        return union == 0 ? 0.0 : (double) shared / union;
    }
}