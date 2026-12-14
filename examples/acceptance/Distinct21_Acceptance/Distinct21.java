final class Distinct21 {
    static int evaluate(int[] values) {
        var deque = new java.util.ArrayDeque<Integer>(); for (int num : values) { if (num > 0) deque.push(num); else if (!deque.isEmpty()) deque.pop(); } return deque.size();
    }
}
