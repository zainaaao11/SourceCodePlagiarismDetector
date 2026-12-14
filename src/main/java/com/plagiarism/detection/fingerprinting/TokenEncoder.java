package com.plagiarism.detection.fingerprinting;

import com.plagiarism.detection.tokenization.Token;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TokenEncoder {
    private final Map<TokenKey, Integer> ids = new HashMap<>();

    public int[] encode(List<Token> tokens) {
        int[] encoded = new int[tokens.size()];
        int index = 0;

        for (Token token : tokens) {
            TokenKey key = new TokenKey(token.kind(), token.value());
            encoded[index] = ids.computeIfAbsent(key, unused -> ids.size() + 1);
            index++;
        }

        return encoded;
    }

    private record TokenKey(String kind, String value) {}
}