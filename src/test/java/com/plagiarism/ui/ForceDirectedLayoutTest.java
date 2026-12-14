package com.plagiarism.ui;

import org.junit.jupiter.api.Test;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ForceDirectedLayoutTest {
    @Test
    void attractsConnectedNodesAndKeepsPositionsInsideTheViewport() {
        var links = List.of(new ForceDirectedLayout.Link(0, 1, 1.0),
                new ForceDirectedLayout.Link(2, 3, 1.0));
        var points = ForceDirectedLayout.place(4, links, () -> false);
        assertEquals(points, ForceDirectedLayout.place(4, links, () -> false));
        for (var point : points) {
            assertTrue(point.x() >= 0 && point.x() <= 1 && point.y() >= 0 && point.y() <= 1);
        }
        assertTrue(distance(points.get(0), points.get(1)) < distance(points.get(0), points.get(2)));
    }

    private double distance(ForceDirectedLayout.Point a, ForceDirectedLayout.Point b) {
        return Math.hypot(a.x() - b.x(), a.y() - b.y());
    }
}
