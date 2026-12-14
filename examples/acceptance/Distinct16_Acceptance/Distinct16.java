final class Distinct16 {
    static int evaluate(int[] values) {
        var buffer = java.nio.IntBuffer.wrap(values); int out = 0; while (buffer.hasRemaining()) { out = Integer.rotateLeft(out, 1) ^ buffer.get(); } return out;
    }
}
