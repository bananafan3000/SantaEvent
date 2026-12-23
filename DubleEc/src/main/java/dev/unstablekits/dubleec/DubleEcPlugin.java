package dev.unstablekits.dubleec;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.InventoryView;
import org.bukkit.plugin.java.JavaPlugin;

public final class DubleEcPlugin extends JavaPlugin {

    static final String PERMISSION = "dubleec.command";

    private PlayerDataFiles playerData;
    private ChestStore store;
    private final ChestLids lids = new ChestLids();

    @Override
    public void onEnable() {
        playerData = new PlayerDataFiles(findPlayerDataDirectory());
        store = new ChestStore(getDataFolder().toPath().resolve("chests"), playerData, getLogger());

        EcCommand executor = new EcCommand(this);
        PluginCommand command = getCommand("ec");
        command.setExecutor(executor);
        command.setTabCompleter(executor);
        getServer().getPluginManager().registerEvents(new ChestListener(this), this);

        getServer().getScheduler().runTaskTimer(this, this::closeOutOfReach, 5, 5);
        getServer().getScheduler().runTaskTimer(this, this::saveOpenChests, 100, 100);
        getServer().getOnlinePlayers().forEach(this::takeOver);
        // Needed when a plugin manager loads this plugin into a server that is already running.
        getServer().getScheduler().runTask(this, this::claimCommands);
    }

    /** Makes sure these names lead here and not to another plugin, e.g. EssentialsX. */
    void claimCommands() {
        PluginCommand command = getCommand("ec");
        Map<String, Command> commands = getServer().getCommandMap().getKnownCommands();
        for (String label : List.of("ec", "enderchest", "echest")) {
            commands.put(label, command);
        }
        getServer().getOnlinePlayers().forEach(Player::updateCommands);
    }

    @Override
    public void onDisable() {
        if (store == null) {
            return;
        }
        for (BigChest chest : store.loadedChests()) {
            // Closing puts an item held on the cursor back into the player's inventory.
            for (HumanEntity viewer : List.copyOf(chest.getInventory().getViewers())) {
                viewer.closeInventory();
            }
            store.save(chest);
        }
        lids.players().forEach(lids::close);
    }

    private Path findPlayerDataDirectory() {
        Path world = Bukkit.getWorlds().get(0).getWorldFolder().toPath();
        Path newer = world.resolve("players").resolve("data");
        return Files.isDirectory(newer) ? newer : world.resolve("playerdata");
    }

    PlayerDataFiles playerData() {
        return playerData;
    }

    boolean isKnown(UUID id) {
        return Bukkit.getPlayer(id) != null || store.hasChest(id) || playerData.exists(id);
    }

    void takeOver(Player player) {
        try {
            store.takeOver(player);
        } catch (IOException | RuntimeException e) {
            getLogger().log(Level.SEVERE, "Could not move over the ender chest of " + player.getName(), e);
        }
    }

    /** Opens the owner's chest; block is the clicked ender chest, or null when opened by command. */
    void open(Player viewer, UUID owner, String ownerName, Block block) {
        BigChest chest;
        try {
            chest = store.get(owner);
        } catch (IOException | RuntimeException e) {
            getLogger().log(Level.SEVERE, "Could not open the ender chest of " + owner, e);
            viewer.sendMessage(Component.text("That ender chest could not be loaded. Check the server console.", NamedTextColor.RED));
            return;
        }
        InventoryView view = viewer.openInventory(chest.getInventory());
        if (view == null) {
            store.unloadIfUnused(chest);
            return;
        }
        chest.touchedBy.add(viewer.getUniqueId());
        if (!viewer.getUniqueId().equals(owner)) {
            view.setTitle(ownerName + "'s Ender Chest");
        }
        if (block != null) {
            lids.open(viewer, block);
        } else {
            viewer.playSound(viewer.getLocation(), Sound.BLOCK_ENDER_CHEST_OPEN, 0.5f, 1f);
        }
    }

    void closed(Player viewer, BigChest chest) {
        lids.close(viewer.getUniqueId());
        // A tick later the item on the cursor is back in the player's inventory.
        getServer().getScheduler().runTask(this, () -> saveAndUnload(chest));
    }

    /** The server saves the leaving player itself, right after the quit event. */
    void quit(Player player) {
        lids.close(player.getUniqueId());
        for (BigChest chest : store.loadedChests()) {
            if (chest.touchedBy.contains(player.getUniqueId())) {
                store.save(chest);
            }
        }
    }

    private void saveAndUnload(BigChest chest) {
        if (store.save(chest)) {
            store.unloadIfUnused(chest);
        }
    }

    private void saveOpenChests() {
        for (BigChest chest : store.loadedChests()) {
            // An item on the cursor is in neither save, so wait until it has been put down.
            boolean holding = chest.getInventory().getViewers().stream().anyMatch(viewer -> !viewer.getItemOnCursor().isEmpty());
            if (!holding) {
                saveAndUnload(chest);
            }
        }
    }

    private void closeOutOfReach() {
        for (UUID id : lids.players()) {
            Player player = Bukkit.getPlayer(id);
            if (player != null && lids.isOutOfReach(player)) {
                player.closeInventory();
            }
        }
    }

    static String nameOf(OfflinePlayer player, String fallback) {
        return player.getName() == null ? fallback : player.getName();
    }
}
