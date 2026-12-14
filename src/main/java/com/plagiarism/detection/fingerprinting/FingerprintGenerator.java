package com.plagiarism.detection.fingerprinting;

import com.plagiarism.detection.tokenization.Token;
import java.util.List;

public class FingerprintGenerator {
    private final TokenEncoder encoder = new TokenEncoder();
    private final KGramGenerator kGramGenerator = new KGramGenerator();
    private final RollingHash rollingHash = new RollingHash();
    private final Winnowing winnowing = new Winnowing();
    private final int k;
    private final int w;

    public FingerprintGenerator(int k, int w) {
        if (k <= 0 || w <= 0) {
            throw new IllegalArgumentException("k and w must be positive");
        }
        this.k = k;
        this.w = w;
    }

    public List<KGramHash> generate(List<Token> normalizedTokens) {
        int[] tokenIds = encoder.encode(normalizedTokens);
        List<KGram> grams = kGramGenerator.generate(normalizedTokens, k);
        List<KGramHash> hashes = rollingHash.hash(tokenIds, grams);
        return winnowing.select(hashes, w);
    }
}