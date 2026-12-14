package com.plagiarism.detection.UnitTests.fingerprinting;

import com.plagiarism.detection.fingerprinting.KGram;
import com.plagiarism.detection.fingerprinting.KGramGenerator;
import com.plagiarism.detection.tokenization.Token;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class KGramGeneratorTest {
    private final KGramGenerator generator = new KGramGenerator();

    private final List<Token> tokens = List.of(
            new Token("INT", "int", 0, 3),
            new Token("ID", "ID", 4, 9),
            new Token("ASSIGN", "=", 10, 11),
            new Token("NUMBER_LITERAL", "NUMBER_LITERAL", 12, 14),
            new Token("SEMI", ";", 14, 15)
    );

    @Test
    void generatesOverlappingWindows() {
        assertEquals(
                List.of(new KGram(0, 3), new KGram(1, 3), new KGram(2, 3)),
                generator.generate(tokens, 3)
        );
    }

    @Test
    void returnsNoWindowsWhenKExceedsTokenCount() {
        assertEquals(List.of(), generator.generate(tokens, 6));
    }

    @Test
    void rejectsNonPositiveK() {
        assertThrows(IllegalArgumentException.class, () -> generator.generate(tokens, 0));
        assertThrows(IllegalArgumentException.class, () -> generator.generate(tokens, -1));
    }
}