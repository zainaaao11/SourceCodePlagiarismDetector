package com.plagiarism.detection.UnitTests.normalization;

import com.plagiarism.detection.normalization.Normalizer;
import com.plagiarism.detection.tokenization.JavaTokenizer;
import com.plagiarism.detection.tokenization.PythonTokenizer;
import com.plagiarism.detection.tokenization.Token;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NormalizerTest {
    private final Normalizer normalizer = new Normalizer();

    @Test
    void normalizesRenamedJavaIdentifiersAndNumbers() {
        var tokenizer = new JavaTokenizer();
        var first = tokenizer.tokenize("int total = price + 42; // first");
        var second = tokenizer.tokenize("int result = cost + 0x63; // second");

        assertEquals(
                List.of("int", "ID", "=", "ID", "+", "NUMBER_LITERAL", ";"),
                normalizedValues(first)
        );
        assertEquals(normalizedValues(first), normalizedValues(second));
    }

    @Test
    void preservesPythonBlocksAcrossIndentationWidths() {
        var tokenizer = new PythonTokenizer();
        var first = tokenizer.tokenize("if ready:\n    print(\"Hello\")\nprint(\"Done\")\n");
        var second = tokenizer.tokenize("if active:\n  print(\"Hi\")\nprint(\"Bye\")\n");

        assertEquals(
                List.of("if", "ID", ":", "NEWLINE", "INDENT", "ID", "(",
                        "STRING_LITERAL", ")", "NEWLINE", "DEDENT", "ID", "(",
                        "STRING_LITERAL", ")", "NEWLINE"),
                normalizedValues(first)
        );
        assertEquals(normalizedValues(first), normalizedValues(second));
    }

    @Test
    void keepsOriginalSourceOffsets() {
        var original = new JavaTokenizer().tokenize("int total = 42;");
        var normalized = normalizer.normalize(original);

        assertEquals(new Token("ID", "ID", 4, 9), normalized.get(1));
        assertEquals("total", original.get(1).value());
    }

    private List<String> normalizedValues(List<Token> tokens) {
        return normalizer.normalize(tokens).stream().map(Token::value).toList();
    }
}