final class Distinct07 {
    static int evaluate(int[] values) {
        int a = 1; int b = 1; for (int n : values) { int next = a + b + n; a = b; b = next; } return b;
    }
}
