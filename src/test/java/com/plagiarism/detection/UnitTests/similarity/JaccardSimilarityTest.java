package com.plagiarism.detection.UnitTests.similarity;

import com.plagiarism.detection.similarity.JaccardSimilarity;
import org.junit.jupiter.api.Test;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JaccardSimilarityTest {
    private final JaccardSimilarity jaccard = new JaccardSimilarity();

    @Test
    void dividesSharedHashesByUnionSize() {
        Set<Long> first = Set.of(11L, 22L, 33L);
        Set<Long> second = Set.of(22L, 33L, 44L, 55L);

        assertEquals(0.4, jaccard.score(first, second), 1e-9);
        assertEquals(0.4, jaccard.score(second, first), 1e-9);
    }

    @Test
    void returnsOneForIdenticalNonemptySets() {
        assertEquals(1.0, jaccard.score(Set.of(11L, 22L), Set.of(22L, 11L)));
    }

    @Test
    void returnsZeroForDisjointSets() {
        assertEquals(0.0, jaccard.score(Set.of(11L), Set.of(22L)));
    }

    @Test
    void returnsZeroWhenEitherSetIsEmpty() {
        assertEquals(0.0, jaccard.score(Set.of(), Set.of(11L)));
        assertEquals(0.0, jaccard.score(Set.of(11L), Set.of()));
        assertEquals(0.0, jaccard.score(Set.of(), Set.of()));
    }
}