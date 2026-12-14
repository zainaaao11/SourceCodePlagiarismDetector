final class Distinct14 {
    static int evaluate(int[] values) {
        var bits = new java.util.BitSet(); for (int item : values) { bits.flip(Math.floorMod(item, 1024)); } return bits.cardinality();
    }
}
