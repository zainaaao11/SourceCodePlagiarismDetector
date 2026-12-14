final class Distinct23 {
    static int evaluate(int[] values) {
        StringBuilder text = new StringBuilder(); for (int item : values) { text.append(item).append(","); } return text.reverse().length();
    }
}
