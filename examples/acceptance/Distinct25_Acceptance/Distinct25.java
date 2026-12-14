final class Distinct25 {
    static int evaluate(int[] values) {
        var median = java.util.Arrays.copyOfRange(values, 0, values.length); java.util.Arrays.sort(median); return median.length > 1 ? median[1] : 0;
    }
}
