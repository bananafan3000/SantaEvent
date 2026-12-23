package dev.unstablekits.dubleec;

import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Statistic;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.command.Command;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.inventory.EquipmentSlot;

final class ChestListener implements Listener {

    private final DubleEcPlugin plugin;
    private final PluginCommand command;

    ChestListener(DubleEcPlugin plugin, PluginCommand command) {
        this.plugin = plugin;
        this.command = command;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        Player player = event.getPlayer();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND
            || block == null || block.getType() != Material.ENDER_CHEST
            || event.useInteractedBlock() == Event.Result.DENY
            || player.getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        boolean holdingSomething = !player.getInventory().getItemInMainHand().isEmpty()
            || !player.getInventory().getItemInOffHand().isEmpty();
        if (player.isSneaking() && holdingSomething) {
            return; // Sneaking places a block against the chest, like normal.
        }
        if (block.getRelative(BlockFace.UP).getType().isOccluding()) {
            return; // A solid block on top keeps the chest shut, like normal.
        }
        event.setCancelled(true);
        player.incrementStatistic(Statistic.ENDERCHEST_OPENED);
        plugin.open(player, player.getUniqueId(), player.getName(), block);
    }

    /** Catches other plugins that open the normal ender chest directly. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        if (event.getInventory().getType() != InventoryType.ENDER_CHEST
            || !(event.getPlayer() instanceof Player viewer)
            || !(event.getInventory().getHolder() instanceof Player owner)) {
            return;
        }
        if (!viewer.equals(owner) && !viewer.hasPermission(DubleEcPlugin.PERMISSION)) {
            return;
        }
        event.setCancelled(true);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (viewer.isOnline()) {
                plugin.open(viewer, owner.getUniqueId(), owner.getName(), null);
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder(false) instanceof BigChest chest && event.getPlayer() instanceof Player viewer) {
            plugin.closed(viewer, chest);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        plugin.takeOver(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        plugin.quit(event.getPlayer());
    }

    /** Once every plugin has loaded, make sure these names lead here and not to e.g. EssentialsX. */
    @EventHandler
    public void onServerLoad(ServerLoadEvent event) {
        Map<String, Command> commands = Bukkit.getCommandMap().getKnownCommands();
        for (String label : List.of("ec", "enderchest", "echest")) {
            commands.put(label, command);
        }
        Bukkit.getOnlinePlayers().forEach(Player::updateCommands);
    }
}
