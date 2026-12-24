package com.luatweaker.network;

/** ZigZag 64-bit varint helpers shared by {@link BinaryWriter} and {@link BinaryReader}. */
final class BinaryVarLong {

    private static final long VINT_CONTINUATION = 0x80L;
    private static final long VINT_PAYLOAD = 0x7FL;
    private static final int MAX_SHIFT = 63;
    private static final int PAYLOAD_BITS = 7;
    private static final int MAX_FINAL_PAYLOAD = 1;

    private BinaryVarLong() {
    }

    static void writeVarLong(BinaryWriter out, long value) {
        long remaining = value;
        while ((remaining & ~VINT_PAYLOAD) != 0L) {
            out.writeByte((int) ((remaining & VINT_PAYLOAD) | VINT_CONTINUATION));
            remaining >>>= PAYLOAD_BITS;
        }
        out.writeByte((int) remaining);
    }

    static void writeZigZagLong(BinaryWriter out, long value) {
        writeVarLong(out, (value << 1) ^ (value >> MAX_SHIFT));
    }

    static long readVarLong(BinaryReader in) {
        long result = 0L;
        int shift = 0;
        while (true) {
            if (shift > MAX_SHIFT) {
                throw new IllegalArgumentException("Malformed varint: more than 10 bytes");
            }
            int current = in.readByte();
            if (shift == MAX_SHIFT && (current & VINT_PAYLOAD) > MAX_FINAL_PAYLOAD) {
                throw new IllegalArgumentException("Malformed varint: 64-bit overflow");
            }
            result |= (current & VINT_PAYLOAD) << shift;
            if ((current & VINT_CONTINUATION) == 0) {
                return result;
            }
            shift += PAYLOAD_BITS;
        }
    }

    static long readZigZagLong(BinaryReader in) {
        long raw = readVarLong(in);
        return (raw >>> 1) ^ -(raw & 1L);
    }
}
