package com.plagiarism.detection.UnitTests.fingerprinting;

import com.plagiarism.detection.fingerprinting.TokenEncoder;
import com.plagiarism.detection.tokenization.Token;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

class TokenEncoderTest {
    private final TokenEncoder encoder = new TokenEncoder();

    @Test
    void reusesIdsAcrossFilesAndPreservesTokenOrder() {
        List<Token> firstFile = List.of(
                new Token("ID", "ID", 0, 5),
                new Token("ADD", "+", 6, 7),
                new Token("ID", "ID", 8, 13)
        );
        List<Token> secondFile = List.of(
                new Token("ADD", "+", 3, 4),
                new Token("ID", "ID", 20, 24)
        );

        assertArrayEquals(new int[]{1, 2, 1}, encoder.encode(firstFile));
        assertArrayEquals(new int[]{2, 1}, encoder.encode(secondFile));
    }

    @Test
    void usesBothKindAndValueAsTheKey() {
        List<Token> tokens = List.of(
                new Token("OPERATOR", "+", 0, 1),
                new Token("OPERATOR", "-", 2, 3),
                new Token("SYMBOL", "+", 4, 5)
        );

        assertArrayEquals(new int[]{1, 2, 3}, encoder.encode(tokens));
    }

    @Test
    void returnsNoIdsForAnEmptyTokenList() {
        assertArrayEquals(new int[0], encoder.encode(List.of()));
    }
}