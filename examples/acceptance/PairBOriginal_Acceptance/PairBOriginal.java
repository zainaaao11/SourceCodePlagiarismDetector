final class PairBOriginal {
    static int evaluate(int[] values) {
        if (values.length == 0) { return 0; } int position = 0; int smallest = values[0]; while (++position < values.length) { if (values[position] < smallest) { smallest = values[position]; } } return smallest;
    }
}
