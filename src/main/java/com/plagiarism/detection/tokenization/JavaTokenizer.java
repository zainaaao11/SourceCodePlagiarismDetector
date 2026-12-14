package com.plagiarism.detection.tokenization;

import com.plagiarism.generated.JavaLexer;
import org.antlr.v4.runtime.CharStreams;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class JavaTokenizer implements Tokenizer {

    @Override
    public List<Token> tokenize(String source) {
        Objects.requireNonNull(source, "source must not be null");

        JavaLexer lexer = new JavaLexer(
                CharStreams.fromString(source)
        );

        lexer.removeErrorListeners();
        lexer.addErrorListener(new FailFastLexerErrorListener());

        int[] offsets = buildUtf16Offsets(source);

        List<Token> result = new ArrayList<>();

        for (org.antlr.v4.runtime.Token antlrToken
                : lexer.getAllTokens()) {

            if (antlrToken.getChannel()
                    != org.antlr.v4.runtime.Token.DEFAULT_CHANNEL) {
                continue;
            }

            String kind = lexer.getVocabulary()
                    .getSymbolicName(antlrToken.getType());

            int start = offsets[antlrToken.getStartIndex()];
            int end = offsets[antlrToken.getStopIndex() + 1];

            result.add(
                    new Token(
                            kind,
                            antlrToken.getText(),
                            start,
                            end
                    )
            );
        }

        return List.copyOf(result);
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