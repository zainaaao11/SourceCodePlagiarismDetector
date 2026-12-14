package com.plagiarism.detection.tokenization;

import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;

public class FailFastLexerErrorListener extends BaseErrorListener {

    @Override
    public void syntaxError(
            Recognizer<?, ?> recognizer,
            Object offendingSymbol,
            int line,
            int charPositionInLine,
            String message,
            RecognitionException cause
    ) {
        throw new IllegalArgumentException(
                "Cannot tokenize source at line " + line
                        + ", column " + (charPositionInLine + 1)
                        + ": " + message,
                cause
        );
    }
}