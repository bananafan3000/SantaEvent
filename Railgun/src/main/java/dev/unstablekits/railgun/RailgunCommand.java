package dev.unstablekits.railgun;

import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** /railgun &lt;bow|crossbow&gt; [amount] */
final class RailgunCommand implements TabExecutor {

    private static final int MAX_AMOUNT = 64;

    private final RailgunItem railgun;

    RailgunCommand(RailgunItem railgun) {
        this.railgun = railgun;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only players can use this.", NamedTextColor.RED));
            return true;
        }
        Material type = args.length == 0 ? null : parseType(args[0]);
        int amount = args.length < 2 ? 1 : parseAmount(args[1]);
        if (type == null || args.length > 2 || amount < 1 || amount > MAX_AMOUNT) {
            sender.sendMessage(Component.text("Usage: /railgun <bow|crossbow> <1-" + MAX_AMOUNT + ">", NamedTextColor.RED));
            return true;
        }
        for (int i = 0; i < amount; i++) {
            for (ItemStack left : player.getInventory().addItem(railgun.create(type)).values()) {
                player.getWorld().dropItem(player.getLocation(), left);
            }
        }
        sender.sendMessage(Component.text(
                "You got " + amount + " railgun " + type.name().toLowerCase(Locale.ROOT) + (amount == 1 ? "." : "s."),
                NamedTextColor.AQUA));
        return true;
    }

    private static Material parseType(String text) {
        return switch (text.toLowerCase(Locale.ROOT)) {
            case "bow" -> Material.BOW;
            case "crossbow" -> Material.CROSSBOW;
            default -> null;
        };
    }

    private static int parseAmount(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        Stream<String> options = switch (args.length) {
            case 1 -> Stream.of("bow", "crossbow");
            case 2 -> Stream.of("1", "16", "64");
            default -> Stream.empty();
        };
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.filter(option -> option.startsWith(typed)).toList();
    }
}
