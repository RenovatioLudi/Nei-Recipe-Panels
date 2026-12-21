package gtnhqol.neirecipepanels.recipe;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;

/** Bounded, uncompressed NBT validation and serialization matching GTNH BoundedNbt limits. */
public final class BoundedNbt {

    public static final int MAX_BYTES = 262144;
    private static final int MAX_DEPTH = 16;
    private static final int MAX_NODES = 4096;

    private BoundedNbt() {}

    public static byte[] encode(CompoundTag tag, int limit) throws IOException {
        if (tag == null || limit <= 0 || limit > MAX_BYTES) {
            throw new IOException("Invalid NBT limit");
        }
        validateTree(tag, 0, new int[] { MAX_NODES });
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        OutputStream bounded = new OutputStream() {
            @Override
            public void write(int value) throws IOException {
                if (bytes.size() >= limit) throw new IOException("NBT byte limit exceeded");
                bytes.write(value);
            }

            @Override
            public void write(byte[] values, int offset, int length) throws IOException {
                if (length > limit - bytes.size()) throw new IOException("NBT byte limit exceeded");
                bytes.write(values, offset, length);
            }
        };
        NbtIo.write(tag, new DataOutputStream(bounded));
        return bytes.toByteArray();
    }

    public static CompoundTag decode(byte[] bytes, int limit) {
        if (bytes == null || bytes.length == 0 || bytes.length > Math.min(limit, MAX_BYTES)) {
            return null;
        }
        try {
            DataInputStream validation = new DataInputStream(new ByteArrayInputStream(bytes));
            if (validation.readUnsignedByte() != Tag.TAG_COMPOUND) return null;
            validation.readUTF();
            validatePayload(validation, Tag.TAG_COMPOUND, 0, new int[] { MAX_NODES });
            if (validation.available() != 0) return null;
            //#if >=1.21.1
            return NbtIo.read(new DataInputStream(new ByteArrayInputStream(bytes)), NbtAccounter.create(limit * 16L));
            //#else
            return NbtIo.read(new DataInputStream(new ByteArrayInputStream(bytes)), new NbtAccounter(limit * 16L));
            //#endif
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    public static boolean isWithinLimit(CompoundTag tag, int limit) {
        try {
            encode(tag, limit);
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    private static void validateTree(Tag tag, int depth, int[] nodes) throws IOException {
        if (depth > MAX_DEPTH || --nodes[0] < 0) throw new IOException("NBT complexity limit exceeded");
        if (tag instanceof CompoundTag compound) {
            //#if >=26.1.2
            for (String key : compound.keySet()) {
            //#else
            for (String key : compound.getAllKeys()) {
            //#endif
                Tag child = compound.get(key);
                if (child != null) validateTree(child, depth + 1, nodes);
            }
        } else if (tag instanceof ListTag list) {
            if (list.size() > nodes[0]) throw new IOException("NBT list limit exceeded");
            for (Tag element : list) {
                validateTree(element, depth + 1, nodes);
            }
        }
    }

    private static void validatePayload(DataInputStream input, int type, int depth, int[] nodes) throws IOException {
        if (depth > MAX_DEPTH || --nodes[0] < 0) throw new IOException("NBT complexity limit exceeded");
        switch (type) {
            case Tag.TAG_BYTE -> skip(input, 1);
            case Tag.TAG_SHORT -> skip(input, 2);
            case Tag.TAG_INT, Tag.TAG_FLOAT -> skip(input, 4);
            case Tag.TAG_LONG, Tag.TAG_DOUBLE -> skip(input, 8);
            case Tag.TAG_BYTE_ARRAY -> skipArray(input, 1);
            case Tag.TAG_STRING -> input.readUTF();
            case Tag.TAG_LIST -> {
                int elementType = input.readUnsignedByte();
                int count = input.readInt();
                if (count < 0 || count > nodes[0] || (count > 0 && (elementType < 1 || elementType > 12))) {
                    throw new IOException("Invalid NBT list");
                }
                for (int i = 0; i < count; i++) {
                    validatePayload(input, elementType, depth + 1, nodes);
                }
            }
            case Tag.TAG_COMPOUND -> {
                int childType;
                while ((childType = input.readUnsignedByte()) != Tag.TAG_END) {
                    input.readUTF();
                    validatePayload(input, childType, depth + 1, nodes);
                }
            }
            case Tag.TAG_INT_ARRAY -> skipArray(input, 4);
            case Tag.TAG_LONG_ARRAY -> skipArray(input, 8);
            default -> throw new IOException("Unknown NBT type: " + type);
        }
    }

    private static void skipArray(DataInputStream input, int elementBytes) throws IOException {
        int length = input.readInt();
        if (length < 0 || length > input.available() / elementBytes) {
            throw new IOException("Invalid NBT array");
        }
        skip(input, length * elementBytes);
    }

    private static void skip(DataInputStream input, int bytes) throws IOException {
        if (bytes > input.available() || input.skipBytes(bytes) != bytes) {
            throw new IOException("Truncated NBT");
        }
    }
}
