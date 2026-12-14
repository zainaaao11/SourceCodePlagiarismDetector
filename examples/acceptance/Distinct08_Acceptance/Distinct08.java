final class Distinct08 {
    static int evaluate(int[] values) {
        try { return values[0] / values[1]; } catch (RuntimeException failure) { return -1; }
    }
}
