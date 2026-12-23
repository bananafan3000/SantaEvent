package dev.unstablekits.dubleec;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

final class EcCommand implements TabExecutor {

    private final DubleEcPlugin plugin;

    EcCommand(DubleEcPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(DubleEcPlugin.PERMISSION)) {
            error(sender, "Only ops can use this command.");
            return true;
        }
        if (!(sender instanceof Player viewer)) {
            error(sender, "Only players can open an ender chest.");
            return true;
        }
        if (args.length > 1) {
            return false;
        }
        if (args.length == 0) {
            plugin.open(viewer, viewer.getUniqueId(), viewer.getName(), null);
            return true;
        }

        String name = args[0];
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            plugin.open(viewer, online.getUniqueId(), online.getName(), null);
            return true;
        }
        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(name);
        if (cached != null && plugin.isKnown(cached.getUniqueId())) {
            plugin.open(viewer, cached.getUniqueId(), DubleEcPlugin.nameOf(cached, name), null);
            return true;
        }
        searchPlayerFiles(viewer, name);
        return true;
    }

    /** The server forgets names after a while, so look through the player files themselves. */
    private void searchPlayerFiles(Player viewer, String name) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            UUID found = null;
            try {
                found = plugin.playerData().findByName(name);
            } catch (IOException e) {
                plugin.getLogger().log(Level.WARNING, "Could not search the player files", e);
            }
            UUID owner = found;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!viewer.isOnline() || !viewer.hasPermission(DubleEcPlugin.PERMISSION)) {
                    return;
                }
                if (owner == null) {
                    error(viewer, name + " has never joined this server.");
                } else {
                    plugin.open(viewer, owner, name, null);
                }
            });
        });
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length != 1 || !sender.hasPermission(DubleEcPlugin.PERMISSION)) {
            return List.of();
        }
        String typed = args[0].toLowerCase(Locale.ROOT);
        return Bukkit.getOnlinePlayers().stream().map(Player::getName)
            .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(typed)).sorted().toList();
    }

    private static void error(CommandSender to, String message) {
        to.sendMessage(Component.text(message, NamedTextColor.RED));
    }
}
