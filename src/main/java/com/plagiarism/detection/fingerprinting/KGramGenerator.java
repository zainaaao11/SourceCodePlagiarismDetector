package com.plagiarism.detection.fingerprinting;

import com.plagiarism.detection.tokenization.Token;

import java.util.ArrayList;
import java.util.List;

public class KGramGenerator {
    public List<KGram> generate(List<Token> tokens, int k) {
        if (k <= 0) {
            throw new IllegalArgumentException("k must be positive");
        }

        int windowCount = tokens.size() - k + 1;
        if (windowCount <= 0) {
            return List.of();
        }

        List<KGram> grams = new ArrayList<>(windowCount);
        for (int start = 0; start < windowCount; start++) {
            grams.add(new KGram(start, k));
        }

        return List.copyOf(grams);
    }
}