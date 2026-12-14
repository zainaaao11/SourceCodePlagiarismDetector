package com.plagiarism.detection.UnitTests.tokenization;

import com.plagiarism.detection.tokenization.PythonTokenizer;
import com.plagiarism.detection.tokenization.Token;
import com.plagiarism.detection.tokenization.Tokenizer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PythonTokenizerTest {

    private final Tokenizer tokenizer = new PythonTokenizer();

    @Test
    void recognizesAnAssignment() {
        List<Token> tokens = tokenizer.tokenize("total = 42\n");

        assertEquals(
                List.of("NAME", "ASSIGN", "NUMBER", "NEWLINE"),
                kindsOf(tokens)
        );
        assertEquals("total", tokens.get(0).value());
        assertEquals("42", tokens.get(2).value());
    }

    @Test
    void ignoresCommentsButKeepsHashInsideStrings() {
        String source = "message = \"hello # world\"  # actual comment\n";

        List<Token> tokens = tokenizer.tokenize(source);

        assertEquals(
                List.of("NAME", "ASSIGN", "STRING", "NEWLINE"),
                kindsOf(tokens)
        );
        assertEquals("\"hello # world\"", tokens.get(2).value());
    }

    @Test
    void preservesBlockBoundaries() {
        String source = "if ready:\n    pass\npass\n";

        assertEquals(
                List.of("IF", "NAME", "COLON", "NEWLINE", "INDENT",
                        "PASS", "NEWLINE", "DEDENT", "PASS", "NEWLINE"),
                kindsOf(tokenizer.tokenize(source))
        );
    }

    @Test
    void preservesUtf16OffsetsAfterAnEmoji() {
        String source = "message = \"😀\"\ntotal = 42\n";

        Token total = tokenizer.tokenize(source).stream()
                .filter(token -> token.value().equals("total"))
                .findFirst()
                .orElseThrow();

        int expectedStart = source.indexOf("total");

        assertEquals(expectedStart, total.startOffset());
        assertEquals(expectedStart + "total".length(), total.endOffset());
    }

    @Test
    void rejectsAnUnrecognizedCharacter() {
        assertThrows(
                IllegalArgumentException.class,
                () -> tokenizer.tokenize("total = $\n")
        );
    }

    private List<String> kindsOf(List<Token> tokens) {
        return tokens.stream().map(Token::kind).toList();
    }
}