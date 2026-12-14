package com.plagiarism.ui;

import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;

final class ForceDirectedLayout {
    private static final int ITERATIONS = 45;
    private static final double MARGIN = 0.06;
    private static final double EPSILON = 0.00001;

    private ForceDirectedLayout() {}

    static List<Point> place(int size, List<Link> links, BooleanSupplier cancelled) {
        if (size == 0) {
            return List.of();
        }
        if (size == 1) {
            return List.of(new Point(0.5, 0.5));
        }
        double[] x = new double[size];
        double[] y = new double[size];
        double[] dx = new double[size];
        double[] dy = new double[size];
        for (int i = 0; i < size; i++) {
            double angle = 2 * Math.PI * i / size;
            double radius = 0.28 + 0.025 * (i % 7);
            x[i] = 0.5 + radius * Math.cos(angle);
            y[i] = 0.5 + radius * Math.sin(angle);
        }

        double preferred = Math.sqrt(0.7 / size);
        int iterations = Math.max(5, Math.min(ITERATIONS, 12_000_000 / size / size));
        for (int iteration = 0; iteration < iterations && !cancelled.getAsBoolean(); iteration++) {
            Arrays.fill(dx, 0);
            Arrays.fill(dy, 0);
            for (int i = 0; i < size; i++) {
                for (int j = i + 1; j < size; j++) {
                    double horizontal = x[i] - x[j];
                    double vertical = y[i] - y[j];
                    double distanceSquared = Math.max(EPSILON, horizontal * horizontal + vertical * vertical);
                    double scale = preferred * preferred / distanceSquared;
                    dx[i] += horizontal * scale;
                    dy[i] += vertical * scale;
                    dx[j] -= horizontal * scale;
                    dy[j] -= vertical * scale;
                }
            }
            for (Link link : links) {
                int a = link.from();
                int b = link.to();
                double horizontal = x[a] - x[b];
                double vertical = y[a] - y[b];
                double distance = Math.hypot(horizontal, vertical);
                double scale = distance / preferred * link.weight();
                dx[a] -= horizontal * scale;
                dy[a] -= vertical * scale;
                dx[b] += horizontal * scale;
                dy[b] += vertical * scale;
            }
            double temperature = 0.09 * (1 - (double) iteration / iterations);
            for (int i = 0; i < size; i++) {
                dx[i] += (0.5 - x[i]) * 0.6;
                dy[i] += (0.5 - y[i]) * 0.6;
                double distance = Math.max(EPSILON, Math.hypot(dx[i], dy[i]));
                double step = Math.min(1, temperature / distance);
                x[i] = clamp(x[i] + dx[i] * step);
                y[i] = clamp(y[i] + dy[i] * step);
            }
        }

        var points = new java.util.ArrayList<Point>(size);
        for (int i = 0; i < size; i++) {
            points.add(new Point(x[i], y[i]));
        }
        return List.copyOf(points);
    }

    private static double clamp(double value) {
        return Math.max(MARGIN, Math.min(1 - MARGIN, value));
    }

    record Point(double x, double y) {}
    record Link(int from, int to, double weight) {}
}
