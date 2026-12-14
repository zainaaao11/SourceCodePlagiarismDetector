package com.plagiarism.detection.UnitTests.fingerprinting;

import com.plagiarism.detection.fingerprinting.KGram;
import com.plagiarism.detection.fingerprinting.KGramHash;
import com.plagiarism.detection.fingerprinting.RollingHash;
import org.junit.jupiter.api.Test;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RollingHashTest {
    private final RollingHash rollingHash = new RollingHash();

    @Test
    void hashesConsecutiveWindowsAndPreservesTheirPositions() {
        int[] ids = {1, 2, 3, 1, 2, 3};
        List<KGram> grams = List.of(
                new KGram(0, 3), new KGram(1, 3),
                new KGram(2, 3), new KGram(3, 3)
        );

        assertEquals(List.of(
                new KGramHash(grams.get(0), 685_316_840L),
                new KGramHash(grams.get(1), 459_251_352L),
                new KGramHash(grams.get(2), 499_038_919L),
                new KGramHash(grams.get(3), 685_316_840L)
        ), rollingHash.hash(ids, grams));
    }

    @Test
    void returnsNoHashesWhenThereAreNoWindows() {
        assertEquals(List.of(), rollingHash.hash(new int[]{1, 2}, List.of()));
    }
}