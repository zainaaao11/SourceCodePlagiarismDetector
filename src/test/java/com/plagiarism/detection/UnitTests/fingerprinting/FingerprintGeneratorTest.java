package com.plagiarism.detection.UnitTests.fingerprinting;

import com.plagiarism.detection.fingerprinting.FingerprintGenerator;
import com.plagiarism.detection.fingerprinting.KGramHash;
import com.plagiarism.detection.tokenization.Token;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FingerprintGeneratorTest {
    private final FingerprintGenerator generator = new FingerprintGenerator(2, 3);

    @Test
    void findsASharedFingerprintAtDifferentPositions() {
        List<KGramHash> first = generator.generate(tokens("A", "B", "C", "D"));
        List<KGramHash> second = generator.generate(tokens("X", "A", "B", "C", "D"));

        assertEquals(1, first.size());

        KGramHash shared = first.get(0);
        int expectedPosition = shared.gram().startTokenIndex() + 1;

        assertTrue(second.stream().anyMatch(fingerprint ->
                fingerprint.hash() == shared.hash()
                        && fingerprint.gram().startTokenIndex() == expectedPosition));
    }

    @Test
    void returnsNoFingerprintsWhenNoCompleteWindowFits() {
        assertTrue(generator.generate(tokens("A", "B", "C")).isEmpty());
    }

    private List<Token> tokens(String... values) {
        List<Token> tokens = new ArrayList<>();
        for (int i = 0; i < values.length; i++) {
            tokens.add(new Token("TEST", values[i], i, i + 1));
        }
        return tokens;
    }
}