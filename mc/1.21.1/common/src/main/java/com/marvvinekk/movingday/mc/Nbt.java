package com.marvvinekk.movingday.mc;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CollectionTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

/** NBT helpers that do not depend on {@code CompoundTag}'s hash order. */
public final class Nbt {
    private Nbt() {
    }

    /** Deterministic text form: compound keys sorted, recursively. Used for stack keys and hashes. */
    public static String canonical(Tag tag) {
        StringBuilder sb = new StringBuilder();
        append(sb, tag);
        return sb.toString();
    }

    private static void append(StringBuilder sb, Tag tag) {
        if (tag instanceof CompoundTag c) {
            List<String> keys = new ArrayList<>(c.getAllKeys());
            keys.sort(null);
            sb.append('{');
            for (int i = 0; i < keys.size(); i++) {
                if (i > 0) {
                    sb.append(',');
                }
                sb.append(StringTag.quoteAndEscape(keys.get(i))).append(':');
                append(sb, c.get(keys.get(i)));
            }
            sb.append('}');
        } else if (tag instanceof CollectionTag<?> list) {
            sb.append('[').append(tag.getId()).append(';');
            for (int i = 0; i < list.size(); i++) {
                if (i > 0) {
                    sb.append(',');
                }
                append(sb, list.get(i));
            }
            sb.append(']');
        } else {
            sb.append(tag.toString());
        }
    }

    public static byte[] toBytes(CompoundTag tag) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            NbtIo.write(tag, new DataOutputStream(bytes));
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static CompoundTag fromBytes(byte[] data) throws IOException {
        return NbtIo.read(new DataInputStream(new ByteArrayInputStream(data)), NbtAccounter.unlimitedHeap());
    }

    /** Serialized size in bytes (network/storage budgets). */
    public static int size(CompoundTag tag) {
        return toBytes(tag).length;
    }
}
