final class Distinct09 {
    static int evaluate(int[] values) {
        var queue = new java.util.PriorityQueue<Integer>(); for (int item : values) { queue.offer(item); } return queue.isEmpty() ? -1 : queue.remove();
    }
}
