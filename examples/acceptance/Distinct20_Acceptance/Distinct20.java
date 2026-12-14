final class Distinct20 {
    static int evaluate(int[] values) {
        var copy = values.clone(); int found = java.util.Arrays.binarySearch(copy, 0); return Integer.signum(found);
    }
}
