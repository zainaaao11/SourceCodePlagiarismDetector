final class Distinct13 {
    static int evaluate(int[] values) {
        var unique = new java.util.TreeSet<Integer>(); for (int num : values) { unique.add(num); } return unique.isEmpty() ? 0 : unique.last();
    }
}
