final class Distinct15 {
    static int evaluate(int[] values) {
        int total = 1; for (int p = 0; p < values.length; p += 2) { total *= values[p]; } return total;
    }
}
