package com.plagiarism.detection;

import com.plagiarism.detection.normalization.Normalizer;
import com.plagiarism.detection.tokenization.JavaTokenizer;
import com.plagiarism.detection.tokenization.PythonTokenizer;
import com.plagiarism.detection.tokenization.Token;
import com.plagiarism.detection.tokenization.Tokenizer;
import com.plagiarism.domain.AnalysisRun;
import com.plagiarism.domain.Fingerprint;
import com.plagiarism.domain.Language;
import com.plagiarism.domain.SourceFile;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class MatchLocator {
    private final Normalizer normalizer = new Normalizer();

    public List<MatchBlock> locate(SourceFile fileA, Language languageA, SourceFile fileB, Language languageB,
                                   AnalysisRun run, List<Fingerprint> shared) {
        if (shared.isEmpty()) {
            return List.of();
        }
        List<Token> tokensA = tokenize(fileA.content(), languageA);
        List<Token> tokensB = tokenize(fileB.content(), languageB);
        List<TokenKey> keysA = keys(tokensA);
        List<TokenKey> keysB = keys(tokensB);
        int k = run.k();
        Map<Gram, List<Integer>> positionsA = index(fileA.id(), shared, keysA, k);
        Map<Gram, List<Integer>> positionsB = index(fileB.id(), shared, keysB, k);
        List<Seed> seeds = sharedSeeds(positionsA, positionsB);
        seeds.sort(Comparator.comparingInt(Seed::delta).thenComparingInt(Seed::startA));

        List<MatchBlock> blocks = new ArrayList<>();
        int previousDelta = Integer.MIN_VALUE;
        int previousEndA = 0;
        for (Seed seed : seeds) {
            int delta = seed.delta();
            if (delta == previousDelta && seed.startA() + k <= previousEndA) {
                continue;
            }

            int startA = seed.startA();
            int startB = seed.startB();
            int endA = startA + k;
            int endB = startB + k;
            while (startA > 0 && startB > 0 && keysA.get(startA - 1).equals(keysB.get(startB - 1))) {
                startA--;
                startB--;
            }
            while (endA < keysA.size() && endB < keysB.size() && keysA.get(endA).equals(keysB.get(endB))) {
                endA++;
                endB++;
            }
            previousDelta = delta;
            previousEndA = endA;

            OffsetRange rangeA = offsets(tokensA.subList(startA, endA));
            OffsetRange rangeB = offsets(tokensB.subList(startB, endB));
            if (rangeA.start() < rangeA.end() && rangeB.start() < rangeB.end()) {
                blocks.add(new MatchBlock(fileA.id(), fileB.id(), rangeA.start(), rangeA.end(),
                        rangeB.start(), rangeB.end()));
            }
        }
        return blocks.stream().distinct()
                .sorted(Comparator.comparingInt(MatchBlock::startOffsetA).thenComparingInt(MatchBlock::startOffsetB))
                .toList();
    }

    private List<Token> tokenize(String source, Language language) {
        Tokenizer tokenizer = switch (language) {
            case JAVA -> new JavaTokenizer();
            case PYTHON -> new PythonTokenizer();
        };
        return normalizer.normalize(tokenizer.tokenize(source));
    }

    private List<TokenKey> keys(List<Token> tokens) {
        return tokens.stream().map(token -> new TokenKey(token.kind(), token.value())).toList();
    }

    private Map<Gram, List<Integer>> index(long fileId, List<Fingerprint> shared, List<TokenKey> keys, int k) {
        Map<Gram, List<Integer>> grams = new LinkedHashMap<>();
        for (Fingerprint fingerprint : shared) {
            int start = fingerprint.position();
            if (fingerprint.sourceFileId() == fileId && start >= 0 && start <= keys.size() - k) {
                Gram gram = new Gram(fingerprint.hash(), keys.subList(start, start + k));
                grams.computeIfAbsent(gram, ignored -> new ArrayList<>()).add(start);
            }
        }
        return grams;
    }

    private List<Seed> sharedSeeds(Map<Gram, List<Integer>> first, Map<Gram, List<Integer>> second) {
        List<Seed> seeds = new ArrayList<>();
        first.forEach((gram, left) -> {
            List<Integer> right = second.get(gram);
            if (right == null) {
                return;
            }
            left.sort(Integer::compareTo);
            right.sort(Integer::compareTo);
            // Pair occurrences in source order so repeated k-grams do not form a Cartesian product.
            for (int i = 0; i < Math.max(left.size(), right.size()); i++) {
                seeds.add(new Seed(left.get(Math.min(i, left.size() - 1)), right.get(Math.min(i, right.size() - 1))));
            }
        });
        return seeds;
    }

    private OffsetRange offsets(List<Token> tokens) {
        int start = Integer.MAX_VALUE;
        int end = 0;
        for (Token token : tokens) {
            // Python indentation and newline tokens may have zero-width source offsets.
            if (token.startOffset() < token.endOffset()) {
                start = Math.min(start, token.startOffset());
                end = Math.max(end, token.endOffset());
            }
        }
        return new OffsetRange(start, end);
    }

    private record TokenKey(String kind, String value) {}
    private record Gram(long hash, List<TokenKey> tokens) {}
    private record Seed(int startA, int startB) {
        int delta() {
            return startB - startA;
        }
    }
    private record OffsetRange(int start, int end) {}
}
