final class Distinct10 {
    static int evaluate(int[] values) {
        int n = 0; do { n++; } while (n < values.length && values[n] != 0); return n;
    }
}
