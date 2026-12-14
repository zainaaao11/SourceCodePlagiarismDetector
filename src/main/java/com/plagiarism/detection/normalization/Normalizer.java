package com.plagiarism.detection.normalization;

import com.plagiarism.detection.tokenization.Token;

import java.util.ArrayList;
import java.util.List;

public class Normalizer {
    public List<Token> normalize(List<Token> tokens) {
        List<Token> normalized = new ArrayList<>(tokens.size());

        for (Token token : tokens) {
            normalized.add(normalizeToken(token));
        }

        return List.copyOf(normalized);
    }

    private Token normalizeToken(Token token) {
        return switch (token.kind()) {
            case "IDENTIFIER", "NAME" -> withLabel(token, "ID");
            case "DECIMAL_LITERAL", "HEX_LITERAL", "OCT_LITERAL", "BINARY_LITERAL",
                 "FLOAT_LITERAL", "HEX_FLOAT_LITERAL", "NUMBER" ->
                    withLabel(token, "NUMBER_LITERAL");
            case "STRING_LITERAL", "TEXT_BLOCK", "STRING" ->
                    withLabel(token, "STRING_LITERAL");
            case "CHAR_LITERAL" -> withLabel(token, "CHAR_LITERAL");
            case "BOOL_LITERAL", "TRUE", "FALSE" -> withLabel(token, "BOOL_LITERAL");
            case "NULL_LITERAL", "NONE" -> withLabel(token, "NULL_LITERAL");
            case "NEWLINE", "INDENT", "DEDENT" -> withLabel(token, token.kind());
            default -> token;
        };
    }

    private Token withLabel(Token token, String label) {
        return new Token(label, label, token.startOffset(), token.endOffset());
    }
}