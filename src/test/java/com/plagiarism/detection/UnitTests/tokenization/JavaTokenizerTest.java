package com.plagiarism.detection.UnitTests.tokenization;

import com.plagiarism.detection.tokenization.JavaTokenizer;
import com.plagiarism.detection.tokenization.Token;
import com.plagiarism.detection.tokenization.Tokenizer;
import org.antlr.v4.runtime.LexerNoViableAltException;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class JavaTokenizerTest {

    private final Tokenizer tokenizer = new JavaTokenizer();

    @Test
    void tokenizesACompleteClass() {
        String source = "class Demo { int total = 42; }";

        List<Token> tokens = tokenizer.tokenize(source);

        assertEquals(
                List.of(
                        "class", "Demo", "{", "int", "total",
                        "=", "42", ";", "}"
                ),
                valuesOf(tokens)
        );

        assertEquals("IDENTIFIER", tokens.get(4).kind());
        assertEquals("DECIMAL_LITERAL", tokens.get(6).kind());
    }

    @Test
    void preservesStringsAndIgnoresComments() {
        String source =
                "String text = \"hello // world\"; /* comment */";

        assertEquals(
                List.of(
                        "String", "text", "=",
                        "\"hello // world\"", ";"
                ),
                valuesOf(tokenizer.tokenize(source))
        );
    }

    @Test
    void preservesSourceOffsetsWithUnicode() {
        String source = "String text = \"😀\"; int total = 42;";

        for (Token token : tokenizer.tokenize(source)) {
            assertEquals(
                    token.value(),
                    source.substring(
                            token.startOffset(),
                            token.endOffset()
                    )
            );
        }
    }

    @Test
    void rejectsAnUnrecognizedCharacter() {
        assertThrows(
                IllegalArgumentException.class,
                () -> tokenizer.tokenize("int # = 42;")
        );
    }

    private List<String> valuesOf(List<Token> tokens) {
        List<String> values = new ArrayList<>();

        for (Token token : tokens) {
            values.add(token.value());
        }

        return values;
    }
    @Test
    void reportsLocationAndCauseOfLexicalError() {
        String source = "class Demo {\n    int # = 42;\n}";

        IllegalArgumentException error = assertThrows(
                IllegalArgumentException.class,
                () -> tokenizer.tokenize(source)
        );

        assertTrue(
                error.getMessage().contains("line 2, column 9"),
                error.getMessage()
        );

        assertInstanceOf(
                LexerNoViableAltException.class,
                error.getCause()
        );
    }
}