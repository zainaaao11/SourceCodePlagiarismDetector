final class PairADisguised {
    static int evaluate(int[] readings) {
        int score = 0; /* count selected values */ for (int item : readings) { if (item > 0) { score += item * item; } } return score;
    }
}
