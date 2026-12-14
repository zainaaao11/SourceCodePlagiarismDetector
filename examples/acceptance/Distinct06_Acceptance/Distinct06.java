final class Distinct06 {
    static int evaluate(int[] values) {
        int parity = 0; for (int num : values) { parity ^= num; } return parity;
    }
}
