final class PairBDisguised {
    static int evaluate(int[] readings) {
        if (readings.length == 0) { return 0; } int next = 0; int minimum = readings[0]; // visit the remaining readings
        while (++next < readings.length) { if (readings[next] < minimum) { minimum = readings[next]; } } return minimum;
    }
}
