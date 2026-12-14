final class Distinct04 {
    static int evaluate(int[] values) {
        var counts = new java.util.HashMap<Integer, Integer>(); for (int num : values) { counts.merge(num, 1, Integer::sum); } return counts.size();
    }
}
