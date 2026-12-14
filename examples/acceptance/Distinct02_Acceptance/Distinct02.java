final class Distinct02 {
    static int evaluate(int[] values) {
        java.util.Arrays.sort(values); return values.length == 0 ? 0 : values[values.length / 2];
    }
}
