package dev.unstablekits.railgun;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CrossbowMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** Creates railguns and recognises them and the arrows they fire. */
final class RailgunItem {

    private final NamespacedKey key;

    RailgunItem(Plugin plugin) {
        this.key = new NamespacedKey(plugin, "railgun");
    }

    /** A crossbow comes loaded; a bow uses the player's own arrows. */
    ItemStack create(Material type) {
        ItemStack item = new ItemStack(type);
        item.editMeta(meta -> {
            meta.displayName(Component.text("Railgun", NamedTextColor.AQUA, TextDecoration.BOLD)
                    .decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(Component.text("One shot, then it breaks", NamedTextColor.GRAY)
                    .decoration(TextDecoration.ITALIC, false)));
            meta.addEnchant(Enchantment.VANISHING_CURSE, 1, true);
            meta.setEnchantmentGlintOverride(true);
            if (meta instanceof CrossbowMeta crossbow) {
                crossbow.addChargedProjectile(new ItemStack(Material.ARROW));
            }
            meta.getPersistentDataContainer().set(key, PersistentDataType.BOOLEAN, true);
        });
        return item;
    }

    boolean isRailgun(ItemStack item) {
        return item != null && item.getPersistentDataContainer().has(key);
    }

    void markShot(Entity projectile) {
        projectile.getPersistentDataContainer().set(key, PersistentDataType.BOOLEAN, true);
    }

    /** Called once a shot has hit, so it can't hit again. */
    void clearShot(Entity projectile) {
        projectile.getPersistentDataContainer().remove(key);
    }

    boolean isShot(Entity entity) {
        return entity != null && entity.getPersistentDataContainer().has(key);
    }
}
