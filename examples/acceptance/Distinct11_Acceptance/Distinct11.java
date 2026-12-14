final class Distinct11 {
    static int evaluate(int[] values) {
        return switch (values.length % 3) { case 0 -> 5; case 1 -> 9; default -> 1; };
    }
}
