package com.plagiarism.detection.UnitTests.fingerprinting;

import com.plagiarism.detection.fingerprinting.KGram;
import com.plagiarism.detection.fingerprinting.KGramHash;
import com.plagiarism.detection.fingerprinting.Winnowing;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WinnowingTest {
    private final Winnowing winnowing = new Winnowing();

    @Test
    void selectsRightmostMinimumAndKeepsEachPositionOnce() {
        List<KGramHash> hashes = hashes(8, 3, 5, 3, 7);

        assertEquals(List.of(hashes.get(1), hashes.get(3)),
                winnowing.select(hashes, 3));
    }

    @Test
    void selectsFromTheOnlyCompleteWindow() {
        List<KGramHash> hashes = hashes(8, 3, 5);

        assertEquals(List.of(hashes.get(1)), winnowing.select(hashes, 3));
    }

    @Test
    void returnsEmptyWhenThereIsNoCompleteWindow() {
        assertEquals(List.of(), winnowing.select(hashes(8, 3), 3));
        assertEquals(List.of(), winnowing.select(List.of(), 3));
    }

    @Test
    void rejectsNonPositiveWindowSize() {
        assertThrows(IllegalArgumentException.class,
                () -> winnowing.select(hashes(8, 3), 0));
        assertThrows(IllegalArgumentException.class,
                () -> winnowing.select(hashes(8, 3), -1));
    }

    private List<KGramHash> hashes(long... values) {
        List<KGramHash> hashes = new ArrayList<>();
        for (int i = 0; i < values.length; i++) {
            hashes.add(new KGramHash(new KGram(i, 5), values[i]));
        }
        return hashes;
    }
}