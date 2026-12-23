package dev.unstablekits.dubleec;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.zip.GZIPInputStream;
import org.bukkit.inventory.ItemStack;

/** Reads (never writes) the server's own player files, for players who are offline. */
final class PlayerDataFiles {

    private final Path directory;

    PlayerDataFiles(Path directory) {
        this.directory = directory;
    }

    boolean exists(UUID id) {
        return Files.isRegularFile(file(id));
    }

    /** The normal 27-slot ender chest of an offline player, by slot. */
    Map<Integer, ItemStack> readEnderChest(UUID id) throws IOException {
        Map<Integer, ItemStack> items = new HashMap<>();
        if (!exists(id)) {
            return items;
        }
        Map<String, Nbt.Tag> root = read(file(id));
        Nbt.Tag list = root.get("EnderItems");
        if (list == null || !(list.value() instanceof Nbt.TagList enderItems) || enderItems.items().isEmpty()) {
            return items;
        }
        Nbt.Tag dataVersion = root.get("DataVersion");
        if (dataVersion == null) {
            throw new IOException("No DataVersion in " + file(id));
        }
        for (Nbt.Tag entry : enderItems.items()) {
            Map<String, Nbt.Tag> item = new LinkedHashMap<>(entry.compound());
            Nbt.Tag slot = item.remove("Slot");
            if (slot == null) {
                throw new IOException("Ender chest item without a slot in " + file(id));
            }
            item.put("DataVersion", dataVersion);
            try {
                items.put(((Number) slot.value()).intValue() & 0xFF, ItemStack.deserializeBytes(Nbt.writeCompressed(item)));
            } catch (RuntimeException e) {
                throw new IOException("Unreadable ender chest item in " + file(id), e);
            }
        }
        return items;
    }

    /** Slow: opens every player file. Call it off the main thread. */
    UUID findByName(String name) throws IOException {
        if (!Files.isDirectory(directory)) {
            return null;
        }
        UUID best = null;
        long bestTime = Long.MIN_VALUE;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, "*.dat")) {
            for (Path file : files) {
                try {
                    String fileName = file.getFileName().toString();
                    UUID id = UUID.fromString(fileName.substring(0, fileName.length() - 4));
                    Nbt.Tag bukkit = read(file).get("bukkit");
                    if (bukkit == null || bukkit.type() != Nbt.COMPOUND) {
                        continue;
                    }
                    Nbt.Tag lastName = bukkit.compound().get("lastKnownName");
                    long time = Files.getLastModifiedTime(file).toMillis();
                    if (lastName != null && name.equalsIgnoreCase(String.valueOf(lastName.value())) && time > bestTime) {
                        best = id;
                        bestTime = time;
                    }
                } catch (IOException | IllegalArgumentException ignored) {
                    // One broken or unrelated file must not stop the search.
                }
            }
        }
        return best;
    }

    private Path file(UUID id) {
        return directory.resolve(id + ".dat");
    }

    private static Map<String, Nbt.Tag> read(Path file) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(file))))) {
            return Nbt.readRoot(in).compound();
        }
    }
}
