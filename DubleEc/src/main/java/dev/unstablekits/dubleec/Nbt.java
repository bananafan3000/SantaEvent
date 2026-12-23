package dev.unstablekits.dubleec;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPOutputStream;

/** Just enough NBT to read a player's .dat file and hand single items back to Paper. */
final class Nbt {

    /** A value plus its NBT type id, so it can be written back unchanged. */
    record Tag(byte type, Object value) {
        @SuppressWarnings("unchecked")
        Map<String, Tag> compound() {
            return (Map<String, Tag>) value;
        }
    }

    record TagList(byte elementType, List<Tag> items) {
    }

    static final byte INT = 3;
    static final byte STRING = 8;
    static final byte LIST = 9;
    static final byte COMPOUND = 10;

    private Nbt() {
    }

    static Tag readRoot(DataInputStream in) throws IOException {
        byte type = in.readByte();
        if (type != COMPOUND) {
            throw new IOException("Not a player data file (root tag " + type + ")");
        }
        in.readUTF();
        return read(in, type);
    }

    private static Tag read(DataInputStream in, byte type) throws IOException {
        Object value = switch (type) {
            case 1 -> in.readByte();
            case 2 -> in.readShort();
            case INT -> in.readInt();
            case 4 -> in.readLong();
            case 5 -> in.readFloat();
            case 6 -> in.readDouble();
            case 7 -> {
                byte[] bytes = new byte[in.readInt()];
                in.readFully(bytes);
                yield bytes;
            }
            case STRING -> in.readUTF();
            case LIST -> {
                byte elementType = in.readByte();
                int size = in.readInt();
                List<Tag> items = new ArrayList<>();
                for (int i = 0; i < size; i++) {
                    items.add(read(in, elementType));
                }
                yield new TagList(elementType, items);
            }
            case COMPOUND -> {
                Map<String, Tag> map = new LinkedHashMap<>();
                for (byte t = in.readByte(); t != 0; t = in.readByte()) {
                    String name = in.readUTF();
                    map.put(name, read(in, t));
                }
                yield map;
            }
            case 11 -> {
                int[] ints = new int[in.readInt()];
                for (int i = 0; i < ints.length; i++) {
                    ints[i] = in.readInt();
                }
                yield ints;
            }
            case 12 -> {
                long[] longs = new long[in.readInt()];
                for (int i = 0; i < longs.length; i++) {
                    longs[i] = in.readLong();
                }
                yield longs;
            }
            default -> throw new IOException("Unknown NBT tag type " + type);
        };
        return new Tag(type, value);
    }

    /** Gzipped NBT with an unnamed root, the format ItemStack.deserializeBytes reads. */
    static byte[] writeCompressed(Map<String, Tag> root) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(bytes))) {
            out.writeByte(COMPOUND);
            out.writeUTF("");
            write(out, new Tag(COMPOUND, root));
        }
        return bytes.toByteArray();
    }

    private static void write(DataOutputStream out, Tag tag) throws IOException {
        switch (tag.type()) {
            case 1 -> out.writeByte((Byte) tag.value());
            case 2 -> out.writeShort((Short) tag.value());
            case INT -> out.writeInt((Integer) tag.value());
            case 4 -> out.writeLong((Long) tag.value());
            case 5 -> out.writeFloat((Float) tag.value());
            case 6 -> out.writeDouble((Double) tag.value());
            case 7 -> {
                byte[] bytes = (byte[]) tag.value();
                out.writeInt(bytes.length);
                out.write(bytes);
            }
            case STRING -> out.writeUTF((String) tag.value());
            case LIST -> {
                TagList list = (TagList) tag.value();
                out.writeByte(list.elementType());
                out.writeInt(list.items().size());
                for (Tag item : list.items()) {
                    write(out, item);
                }
            }
            case COMPOUND -> {
                for (Map.Entry<String, Tag> entry : tag.compound().entrySet()) {
                    out.writeByte(entry.getValue().type());
                    out.writeUTF(entry.getKey());
                    write(out, entry.getValue());
                }
                out.writeByte(0);
            }
            case 11 -> {
                int[] ints = (int[]) tag.value();
                out.writeInt(ints.length);
                for (int i : ints) {
                    out.writeInt(i);
                }
            }
            case 12 -> {
                long[] longs = (long[]) tag.value();
                out.writeInt(longs.length);
                for (long l : longs) {
                    out.writeLong(l);
                }
            }
            default -> throw new IOException("Unknown NBT tag type " + tag.type());
        }
    }
}
