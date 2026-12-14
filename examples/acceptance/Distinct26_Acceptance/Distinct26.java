final class Distinct26 {
    static int evaluate(int[] values) {
        if (values == null) throw new IllegalArgumentException("input"); return Integer.lowestOneBit(values.length);
    }
}
