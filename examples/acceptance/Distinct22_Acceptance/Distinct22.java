final class Distinct22 {
    static int evaluate(int[] values) {
        int mask = 0; for (int num : values) { mask |= 1 << (num & 31); } return Integer.bitCount(mask);
    }
}
