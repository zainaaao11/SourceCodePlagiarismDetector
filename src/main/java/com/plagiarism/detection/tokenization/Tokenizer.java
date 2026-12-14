package com.plagiarism.detection.tokenization;

import java.util.List;

public interface Tokenizer {
    /**
     * Tokenizes the complete source text of one file.
     *
     * Tokens are returned in source order.
     * Comments and insignificant whitespace are excluded.
     * Language-significant structure is preserved.
     *
     * Offsets refer to the unchanged input string and use
     * Java String UTF-16 positions.
     *
     * @param source complete source text
     * @return an unmodifiable list of tokens;
     *         an empty list for empty input
     * @throws NullPointerException if source is null
     * @throws IllegalArgumentException if a lexical error occurs
     */
    List<Token> tokenize(String source);
}