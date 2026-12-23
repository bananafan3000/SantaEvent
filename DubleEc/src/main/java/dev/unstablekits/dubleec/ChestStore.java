package dev.unstablekits.dubleec;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/** Loads, saves and hands out the big ender chests. Main thread only. */
final class ChestStore {

    private final Path directory;
    private final PlayerDataFiles playerData;
    private final Logger logger;
    private final Map<UUID, BigChest> loaded = new HashMap<>();

    ChestStore(Path directory, PlayerDataFiles playerData, Logger logger) {
        this.directory = directory;
        this.playerData = playerData;
        this.logger = logger;
    }

    boolean hasChest(UUID owner) {
        return loaded.containsKey(owner) || Files.exists(file(owner));
    }

    List<BigChest> loadedChests() {
        return new ArrayList<>(loaded.values());
    }

    /** Fails instead of returning an empty chest when a file can't be read, so nothing gets overwritten. */
    BigChest get(UUID owner) throws IOException {
        BigChest chest = loaded.get(owner);
        if (chest == null) {
            chest = Files.exists(file(owner)) ? read(owner) : create(owner);
            loaded.put(owner, chest);
        }
        Player player = Bukkit.getPlayer(owner);
        if (player != null) {
            takeOverNormalChest(player, chest);
        }
        return chest;
    }

    /** Moves whatever is in the player's normal ender chest into the big one. */
    void takeOver(Player player) throws IOException {
        if (!player.getEnderChest().isEmpty() || hasChest(player.getUniqueId())) {
            BigChest chest = get(player.getUniqueId());
            unloadIfUnused(chest);
        }
    }

    private BigChest create(UUID owner) throws IOException {
        BigChest chest = new BigChest(owner);
        if (Bukkit.getPlayer(owner) == null) {
            Map<Integer, ItemStack> items = playerData.readEnderChest(owner);
            if (!items.isEmpty()) {
                items.forEach((slot, item) -> {
                    chest.getInventory().setItem(slot, item.clone());
                    chest.imported.put(slot, item);
                });
                // Remember the import before anyone can take an item out.
                write(chest);
            }
        }
        return chest;
    }

    private void takeOverNormalChest(Player player, BigChest chest) throws IOException {
        Inventory normal = player.getEnderChest();
        if (chest.hasUnsavedItems()) {
            save(chest); // Someone is using it right now; save them together with the chest first.
        }
        boolean hadImports = !chest.imported.isEmpty();
        boolean playerChanged = false;

        // Already copied while the player was offline (or right before a crash): only remove them.
        for (Map.Entry<Integer, ItemStack> entry : chest.imported.entrySet()) {
            if (entry.getValue().equals(normal.getItem(entry.getKey()))) {
                normal.setItem(entry.getKey(), null);
                playerChanged = true;
            }
        }
        chest.imported.clear();

        Map<Integer, ItemStack> before = new HashMap<>();
        Map<Integer, ItemStack> remaining = new HashMap<>();
        List<Integer> filled = new ArrayList<>();
        for (int slot = 0; slot < normal.getSize(); slot++) {
            ItemStack item = normal.getItem(slot);
            if (item == null || item.isEmpty()) {
                continue;
            }
            int target = chest.getInventory().getItem(slot) == null ? slot : chest.getInventory().firstEmpty();
            if (target < 0) {
                remaining.put(slot, item);
                continue;
            }
            before.put(slot, item.clone());
            chest.getInventory().setItem(target, item.clone());
            filled.add(target);
        }

        if (!before.isEmpty()) {
            // Written before the normal chest is emptied. If the server dies in between, the note
            // in the file stops the same items from being added a second time.
            chest.imported.putAll(before);
            try {
                write(chest);
            } catch (IOException e) {
                filled.forEach(slot -> chest.getInventory().setItem(slot, null));
                chest.imported.clear();
                throw e;
            }
            before.keySet().forEach(slot -> normal.setItem(slot, null));
            playerChanged = true;
        }
        if (playerChanged) {
            player.saveData();
        }
        chest.imported.clear();
        if (hadImports || !before.isEmpty()) {
            write(chest);
        }
        if (!remaining.isEmpty()) {
            logger.warning(player.getName() + "'s big ender chest is full; " + remaining.size()
                + " stack(s) stay in the normal one until there is room.");
        }
    }

    /**
     * Saves the chest together with the players who used it, so a crash can't bring back an old
     * inventory next to a new chest. Returns false if the save failed.
     */
    boolean save(BigChest chest) {
        try {
            if (chest.hasUnsavedItems()) {
                write(chest);
                for (UUID id : chest.touchedBy) {
                    Player player = Bukkit.getPlayer(id);
                    if (player != null) {
                        player.saveData();
                    }
                }
            }
            chest.touchedBy.clear();
            chest.getInventory().getViewers().forEach(viewer -> chest.touchedBy.add(viewer.getUniqueId()));
            return true;
        } catch (IOException | RuntimeException e) {
            logger.log(Level.SEVERE, "Could not save the ender chest of " + chest.owner + ", will try again", e);
            return false;
        }
    }

    void unloadIfUnused(BigChest chest) {
        if (chest.getInventory().getViewers().isEmpty() && !chest.hasUnsavedItems()) {
            loaded.remove(chest.owner, chest);
        }
    }

    private BigChest read(UUID owner) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(Files.readString(file(owner), StandardCharsets.UTF_8));
            BigChest chest = new BigChest(owner);
            readItems(yaml, "items").forEach(chest.getInventory()::setItem);
            chest.imported.putAll(readItems(yaml, "imported"));
            chest.markSaved();
            return chest;
        } catch (InvalidConfigurationException | RuntimeException e) {
            throw new IOException("Unreadable ender chest file " + file(owner), e);
        }
    }

    private static Map<Integer, ItemStack> readItems(YamlConfiguration yaml, String key) {
        Map<Integer, ItemStack> items = new HashMap<>();
        ConfigurationSection section = yaml.getConfigurationSection(key);
        if (section != null) {
            for (String slot : section.getKeys(false)) {
                byte[] bytes = Base64.getDecoder().decode(section.getString(slot, ""));
                items.put(Integer.parseInt(slot), ItemStack.deserializeBytes(bytes));
            }
        }
        return items;
    }

    private void write(BigChest chest) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        ItemStack[] contents = chest.getInventory().getContents();
        for (int slot = 0; slot < contents.length; slot++) {
            if (contents[slot] != null && !contents[slot].isEmpty()) {
                yaml.set("items." + slot, encode(contents[slot]));
            }
        }
        chest.imported.forEach((slot, item) -> yaml.set("imported." + slot, encode(item)));

        Files.createDirectories(directory);
        Path target = file(chest.owner);
        Path temp = directory.resolve(chest.owner + ".yml.tmp");
        Files.writeString(temp, yaml.saveToString(), StandardCharsets.UTF_8);
        try {
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        }
        chest.markSaved();
    }

    private static String encode(ItemStack item) {
        return Base64.getEncoder().encodeToString(item.serializeAsBytes());
    }

    private Path file(UUID owner) {
        return directory.resolve(owner + ".yml");
    }
}
