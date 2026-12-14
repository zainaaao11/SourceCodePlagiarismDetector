final class Distinct24 {
    static int evaluate(int[] values) {
        int bound = values.length - 1; for (int i = 0; i < bound; i++) { if (values[i] == values[i + 1]) return i; } return -1;
    }
}
