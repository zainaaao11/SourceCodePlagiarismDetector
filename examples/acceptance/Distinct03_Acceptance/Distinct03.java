final class Distinct03 {
    static int evaluate(int[] values) {
        return java.util.Arrays.stream(values).max().orElse(-1);
    }
}
