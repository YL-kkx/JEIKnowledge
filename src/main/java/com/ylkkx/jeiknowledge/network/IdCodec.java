package com.ylkkx.jeiknowledge.network;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public final class IdCodec {

    public static final int MAX_IDS_PER_PACKET = 1 << 16;

    private IdCodec() {
    }

    public static void writeVarInt(ByteBuf buf, int value) {
        if (value < 0) {
            throw new IllegalArgumentException("VarInt must be non-negative: " + value);
        }
        while ((value & 0xFFFFFF80) != 0) {
            buf.writeByte((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        buf.writeByte(value);
    }

    public static int readVarInt(ByteBuf buf) {
        int value = 0;
        int shift = 0;
        while (true) {
            int b = buf.readUnsignedByte();
            value |= (b & 0x7F) << shift;
            if ((b & 0x80) == 0) {
                return value;
            }
            shift += 7;
            if (shift > 28) {
                throw new IllegalArgumentException("VarInt too long");
            }
        }
    }

    public static byte[] encodeDelta(int[] sortedIds) {
        if (sortedIds == null || sortedIds.length == 0) {
            return EMPTY;
        }
        ByteBuf buf = Unpooled.buffer(sortedIds.length * 2);
        int prev = 0;
        for (int id : sortedIds) {
            writeVarInt(buf, id - prev);
            prev = id;
        }
        byte[] bytes = new byte[buf.readableBytes()];
        buf.readBytes(bytes);
        return bytes;
    }

    public static int[] decodeDelta(byte[] payload, int count) {
        if (count <= 0 || payload == null || payload.length == 0) {
            return EMPTY_IDS;
        }
        if (count > MAX_IDS_PER_PACKET) {
            throw new IllegalArgumentException("Illegal id count: " + count);
        }
        ByteBuf buf = Unpooled.wrappedBuffer(payload);
        int[] out = new int[count];
        int prev = 0;
        for (int i = 0; i < count; i++) {
            prev += readVarInt(buf);
            out[i] = prev;
        }
        return out;
    }

    private static final byte[] EMPTY = new byte[0];
    private static final int[] EMPTY_IDS = new int[0];
}
