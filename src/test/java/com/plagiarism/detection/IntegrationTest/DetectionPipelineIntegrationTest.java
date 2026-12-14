package com.plagiarism.detection.IntegrationTest;

import com.plagiarism.detection.fingerprinting.FingerprintGenerator;
import com.plagiarism.detection.fingerprinting.KGram;
import com.plagiarism.detection.fingerprinting.KGramHash;
import com.plagiarism.detection.normalization.Normalizer;
import com.plagiarism.detection.similarity.JaccardSimilarity;
import com.plagiarism.detection.tokenization.JavaTokenizer;
import com.plagiarism.detection.tokenization.PythonTokenizer;
import com.plagiarism.detection.tokenization.Token;
import com.plagiarism.detection.tokenization.Tokenizer;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DetectionPipelineIntegrationTest {
    private static final String JAVA_ORIGINAL = """
            class SumLeft {
                int sum(int[] values) {
                    int total = 0;
                    for (int value : values) {
                        total += value;
                    }
                    return total;
                }
            }
            """;

    private static final String JAVA_PARTIAL_COPY = """
            class SumRight {
                int add(int[] numbers) {
                    if (numbers.length == 0) {
                        return 0;
                    }
                    int result = 0;
                    for (int item : numbers) {
                        result += item;
                    }
                    return result;
                }
            }
            """;

    private static final String JAVA_UNRELATED = """
            interface Status {
                boolean ready();
            }
            """;

    private static final String PYTHON_ORIGINAL = """
            def sum_values(values):
                total = 0
                for value in values:
                    total += value
                return total
            """;

    private static final String PYTHON_RENAMED = """
            def add_numbers(numbers):
                # Use a different name for the accumulator.
                result = 0
                for item in numbers:
                    result += item
                return result
            """;

    private final Normalizer normalizer = new Normalizer();
    private final JaccardSimilarity similarity = new JaccardSimilarity();

    @Test
    void scoresAPartialJavaCopyAboveAnUnrelatedFile() {
        Tokenizer tokenizer = new JavaTokenizer();
        FingerprintGenerator generator = new FingerprintGenerator(5, 4);

        Set<Long> original = fingerprint(JAVA_ORIGINAL, tokenizer, generator).hashes();
        Set<Long> partialCopy = fingerprint(JAVA_PARTIAL_COPY, tokenizer, generator).hashes();
        Set<Long> unrelated = fingerprint(JAVA_UNRELATED, tokenizer, generator).hashes();

        assertFalse(unrelated.isEmpty(), "The control must produce fingerprints");
        double partialScore = similarity.score(original, partialCopy);
        assertTrue(partialScore > 0.0 && partialScore < 1.0);
        assertTrue(partialScore > similarity.score(original, unrelated));
    }

    @Test
    void recoversMatchingJavaExcerptsAtDifferentOffsets() {
        Tokenizer tokenizer = new JavaTokenizer();
        FingerprintGenerator generator = new FingerprintGenerator(5, 4);
        FingerprintedSource first = fingerprint(JAVA_ORIGINAL, tokenizer, generator);
        FingerprintedSource second = fingerprint(JAVA_PARTIAL_COPY, tokenizer, generator);

        KGramHash firstMatch = first.findFingerprint("int total = 0;");
        KGramHash secondMatch = second.findFingerprint("int result = 0;");

        assertEquals(firstMatch.hash(), secondMatch.hash());
        assertNotEquals(firstMatch.gram().startTokenIndex(), secondMatch.gram().startTokenIndex());
        assertEquals(first.tokenKeys(firstMatch.gram()), second.tokenKeys(secondMatch.gram()));
    }

    @Test
    void scoresRenamedPythonFunctionsAsIdentical() {
        Tokenizer tokenizer = new PythonTokenizer();
        FingerprintGenerator generator = new FingerprintGenerator(5, 4);

        Set<Long> original = fingerprint(PYTHON_ORIGINAL, tokenizer, generator).hashes();
        Set<Long> renamed = fingerprint(PYTHON_RENAMED, tokenizer, generator).hashes();

        assertFalse(original.isEmpty());
        assertEquals(1.0, similarity.score(original, renamed));
    }

    @Test
    void reorderedJavaMethodsScoreAboveAnUnrelatedFile() {
        String sum = """
                int sum(int[] values) {
                    int total = 0;
                    for (int item : values) { total += item; }
                    return total;
                }
                """;
        String count = """
                int positiveCount(int[] values) {
                    int count = 0;
                    for (int item : values) {
                        if (item > 0) { count++; }
                    }
                    return count;
                }
                """;
        var tokenizer = new JavaTokenizer();
        var generator = new FingerprintGenerator(5, 4);
        var original = fingerprint("class Before {" + sum + count + "}", tokenizer, generator).hashes();
        var reordered = fingerprint("class After {" + count + sum + "}", tokenizer, generator).hashes();
        var unrelated = fingerprint(JAVA_UNRELATED, tokenizer, generator).hashes();

        assertTrue(similarity.score(original, reordered) > 0.5);
        assertTrue(similarity.score(original, reordered) > similarity.score(original, unrelated));
    }

    private FingerprintedSource fingerprint(
            String source, Tokenizer tokenizer, FingerprintGenerator generator) {
        List<Token> tokens = normalizer.normalize(tokenizer.tokenize(source));
        return new FingerprintedSource(source, tokens, generator.generate(tokens));
    }

    private record TokenKey(String kind, String value) {}

    private record FingerprintedSource(String source, List<Token> tokens,
                                       List<KGramHash> fingerprints) {

        Set<Long> hashes() {
            return fingerprints.stream()
                    .map(KGramHash::hash)
                    .collect(Collectors.toCollection(HashSet::new));
        }

        KGramHash findFingerprint(String expectedExcerpt) {
            return fingerprints.stream()
                    .filter(fingerprint -> excerpt(fingerprint.gram()).equals(expectedExcerpt))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError(
                            "No fingerprint points to excerpt: " + expectedExcerpt));
        }

        String excerpt(KGram gram) {
            int start = gram.startTokenIndex();
            int last = start + gram.length() - 1;
            return source.substring(tokens.get(start).startOffset(), tokens.get(last).endOffset());
        }

        List<TokenKey> tokenKeys(KGram gram) {
            int start = gram.startTokenIndex();
            return tokens.subList(start, start + gram.length()).stream()
                    .map(token -> new TokenKey(token.kind(), token.value()))
                    .toList();
        }
    }
}

