package com.plagiarism.detection.tokenization;

import com.plagiarism.generated.Python3Lexer;
import org.antlr.v4.runtime.CharStreams;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class PythonTokenizer implements Tokenizer {

    @Override
    public List<Token> tokenize(String source) {
        Objects.requireNonNull(source, "source must not be null");

        Python3Lexer lexer = new Python3Lexer(CharStreams.fromString(source));
        lexer.removeErrorListeners();
        lexer.addErrorListener(new FailFastLexerErrorListener());

        int[] offsets = buildUtf16Offsets(source);
        List<Token> tokens = new ArrayList<>();
        int previousEnd = 0;

        for (org.antlr.v4.runtime.Token raw : lexer.getAllTokens()) {
            int type = raw.getType();

            if (type == Python3Lexer.UNKNOWN_CHAR) {
                throw new IllegalArgumentException(
                        "Unrecognized character at line " + raw.getLine()
                                + ", column " + (raw.getCharPositionInLine() + 1)
                                + ": " + raw.getText()
                );
            }

            String kind = lexer.getVocabulary().getSymbolicName(type);
            int end = offsets[raw.getStopIndex() + 1];

            if (type == Python3Lexer.NEWLINE) {
                tokens.add(new Token(kind, "\n", previousEnd, previousEnd));
            } else if (type == Python3Lexer.DEDENT) {
                tokens.add(new Token(kind, "", end, end));
            } else {
                int start = offsets[raw.getStartIndex()];
                tokens.add(new Token(kind, raw.getText(), start, end));
                previousEnd = end;
            }
        }

        return List.copyOf(tokens);
    }

    private int[] buildUtf16Offsets(String source) {
        int count = source.codePointCount(0, source.length());
        int[] offsets = new int[count + 1];
        int stringIndex = 0;

        for (int i = 0; i < count; i++) {
            offsets[i] = stringIndex;
            int codePoint = source.codePointAt(stringIndex);
            stringIndex += Character.charCount(codePoint);
        }

        offsets[count] = source.length();
        return offsets;
    }
}