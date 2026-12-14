final class Distinct05 {
    static int evaluate(int[] values) {
        var list = new java.util.ArrayList<Integer>(); for (int num : values) { list.add(num); } java.util.Collections.reverse(list); return list.isEmpty() ? 0 : list.get(0);
    }
}
