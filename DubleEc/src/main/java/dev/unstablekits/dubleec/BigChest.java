package dev.unstablekits.dubleec;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/**
 * One player's 54-slot ender chest. There is only ever one of these per player in memory,
 * and everyone looking at it shares the same inventory, so two viewers can't duplicate items.
 */
final class BigChest implements InventoryHolder {

    static final int SIZE = 54;

    final UUID owner;
    /** Players whose inventory may have changed together with this chest since the last save. */
    final Set<UUID> touchedBy = new HashSet<>();
    /**
     * Items already copied here from the normal ender chest, but possibly still present there.
     * They are removed from the normal one the next time the owner is online.
     */
    final Map<Integer, ItemStack> imported = new HashMap<>();

    private final Inventory inventory;
    private ItemStack[] savedContents = new ItemStack[SIZE];

    BigChest(UUID owner) {
        this.owner = owner;
        this.inventory = Bukkit.createInventory(this, SIZE, Component.translatable("container.enderchest"));
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    boolean hasUnsavedItems() {
        return !Arrays.equals(savedContents, inventory.getContents());
    }

    void markSaved() {
        ItemStack[] contents = inventory.getContents();
        savedContents = new ItemStack[contents.length];
        for (int i = 0; i < contents.length; i++) {
            savedContents[i] = contents[i] == null ? null : contents[i].clone();
        }
    }
}
