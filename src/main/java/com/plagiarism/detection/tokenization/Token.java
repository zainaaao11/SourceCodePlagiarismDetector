package com.plagiarism.detection.tokenization;

import java.util.Objects;

public record Token(
        String kind,
        String value,
        int startOffset,
        int endOffset
) {

    public Token {
        Objects.requireNonNull(kind, "Token kind must not be null");
        Objects.requireNonNull(value, "Token value must not be null");

        if (startOffset < 0) {
            throw new IllegalArgumentException(
                    "startOffset must not be negative"
            );
        }

        if (endOffset < startOffset) {
            throw new IllegalArgumentException(
                    "endOffset must not be before startOffset"
            );
        }
    }
}