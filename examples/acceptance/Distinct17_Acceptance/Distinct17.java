final class Distinct17 {
    static int evaluate(int[] values) {
        return Math.toIntExact(java.util.Arrays.stream(values).filter(n -> n % 3 == 0).count());
    }
}
