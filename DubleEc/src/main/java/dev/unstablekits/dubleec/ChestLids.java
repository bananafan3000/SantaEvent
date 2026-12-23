package dev.unstablekits.dubleec;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.Lidded;
import org.bukkit.entity.Player;

/** Remembers who opened which ender chest block, to animate its lid and close it at a distance. */
final class ChestLids {

    private static final double MAX_DISTANCE_SQUARED = 8 * 8;

    private final Map<UUID, Block> openedBlocks = new HashMap<>();

    void open(Player player, Block block) {
        boolean first = !openedBlocks.containsValue(block);
        openedBlocks.put(player.getUniqueId(), block);
        if (first && block.getState() instanceof Lidded lidded) {
            lidded.open();
        }
    }

    void close(UUID player) {
        Block block = openedBlocks.remove(player);
        if (block != null && !openedBlocks.containsValue(block)
            && block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
            && block.getState() instanceof Lidded lidded) {
            lidded.close();
        }
    }

    Set<UUID> players() {
        return new HashSet<>(openedBlocks.keySet());
    }

    boolean isOutOfReach(Player player) {
        Block block = openedBlocks.get(player.getUniqueId());
        if (block == null) {
            return false;
        }
        Location center = block.getLocation().add(0.5, 0.5, 0.5);
        return !player.getWorld().equals(block.getWorld())
            || player.getEyeLocation().distanceSquared(center) > MAX_DISTANCE_SQUARED
            || block.getType() != Material.ENDER_CHEST;
    }
}
