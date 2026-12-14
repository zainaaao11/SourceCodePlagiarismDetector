final class Distinct19 {
    static int evaluate(int[] values) {
        long total = 0; for (int a : values) { for (int b : values) { total += Math.abs((long) a - b); } } return (int) total;
    }
}
