final class PairAOriginal {
    static int evaluate(int[] values) {
        int result = 0; for (int element : values) { if (element > 0) { result += element * element; } } return result;
    }
}
