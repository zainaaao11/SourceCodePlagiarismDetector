package com.plagiarism.detection.fingerprinting;

import java.util.ArrayList;
import java.util.List;

public class RollingHash {
    private static final long BASE = 911_382_323L;
    private static final long MODULUS = 1_000_000_007L;

    public List<KGramHash> hash(int[] tokenIds, List<KGram> grams) {
        if (grams.isEmpty()) {
            return List.of();
        }

        int k = grams.get(0).length();
        if (k <= 0 || k > tokenIds.length || grams.size() != tokenIds.length - k + 1) {
            throw new IllegalArgumentException("Expected all consecutive k-grams");
        }

        long outgoingWeight = 1;
        for (int i = 1; i < k; i++) {
            outgoingWeight = (outgoingWeight * BASE) % MODULUS;
        }

        long currentHash = 0;
        for (int i = 0; i < k; i++) {
            currentHash = Math.floorMod(currentHash * BASE + tokenIds[i], MODULUS);
        }

        List<KGramHash> result = new ArrayList<>(grams.size());
        for (KGram gram : grams) {
            int start = gram.startTokenIndex();
            if (start != result.size() || gram.length() != k) {
                throw new IllegalArgumentException("Expected all consecutive k-grams");
            }
            result.add(new KGramHash(gram, currentHash));

            int incoming = start + k;
            if (incoming < tokenIds.length) {
                long outgoing = (tokenIds[start] * outgoingWeight) % MODULUS;
                currentHash = Math.floorMod(
                        (currentHash - outgoing) * BASE + tokenIds[incoming], MODULUS
                );
            }
        }
        return List.copyOf(result);
    }
}