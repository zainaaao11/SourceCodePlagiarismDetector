package com.plagiarism.detection.fingerprinting;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public class Winnowing {
    public List<KGramHash> select(List<KGramHash> hashes, int w) {
        if (w <= 0) {
            throw new IllegalArgumentException("w must be positive");
        }
        if (hashes.size() < w) {
            return List.of();
        }

        Deque<Candidate> candidates = new ArrayDeque<>();
        List<KGramHash> fingerprints = new ArrayList<>();
        int index = 0;
        int lastSelectedIndex = -1;

        for (KGramHash incoming : hashes) {
            int windowStart = index - w + 1;

            if (!candidates.isEmpty() && candidates.getFirst().index() < windowStart) {
                candidates.removeFirst();
            }
            while (!candidates.isEmpty() && candidates.getLast().entry().hash() >= incoming.hash()) {
                candidates.removeLast();
            }
            candidates.addLast(new Candidate(index, incoming));

            if (windowStart >= 0) {
                Candidate minimum = candidates.getFirst();
                if (minimum.index() != lastSelectedIndex) {
                    fingerprints.add(minimum.entry());
                    lastSelectedIndex = minimum.index();
                }
            }

            index++;
        }

        return List.copyOf(fingerprints);
    }

    private record Candidate(int index, KGramHash entry) {}
}