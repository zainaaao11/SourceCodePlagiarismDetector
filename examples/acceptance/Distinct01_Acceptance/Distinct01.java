final class Distinct01 {
    static int evaluate(int[] values) {
        return java.util.Arrays.stream(values).count() > 0 ? values[0] : 0;
    }
}
