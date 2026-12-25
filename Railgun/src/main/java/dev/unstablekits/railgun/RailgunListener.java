package dev.unstablekits.railgun;

import net.kyori.adventure.text.Component;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.util.Vector;

final class RailgunListener implements Listener {

    /** Enough to kill through any amount of health, so a totem always pops. */
    private static final double DAMAGE = 10_000;
    private static final double ARMOR_WEAR = 0.40;
    private static final double SHIELDED_ARMOR_WEAR = 0.20;
    /** Landed arrows despawn at an age of 1200 ticks; starting at 1100 leaves them 5 seconds. */
    private static final int LANDED_AGE = 1100;
    private static final EquipmentSlot[] ARMOR = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private final RailgunItem railgun;
    private final SonicTrail trail;

    RailgunListener(RailgunItem railgun, SonicTrail trail) {
        this.railgun = railgun;
        this.trail = trail;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) {
        if (!railgun.isRailgun(event.getBow())) {
            return;
        }
        LivingEntity shooter = event.getEntity();
        Entity projectile = event.getProjectile();
        railgun.markShot(projectile);
        if (projectile instanceof AbstractArrow arrow) {
            arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
            arrow.setLifetimeTicks(LANDED_AGE);
        }
        trail.start(projectile);
        if (shooter.getEquipment() != null) {
            shooter.getEquipment().setItem(event.getHand(), null);
        }
        shooter.getWorld().playSound(shooter.getLocation(), Sound.ENTITY_ITEM_BREAK, SoundCategory.PLAYERS, 1f, 1f);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHit(ProjectileHitEvent event) {
        Projectile arrow = event.getEntity();
        if (!railgun.isShot(arrow) || !(event.getHitEntity() instanceof Player victim)
                || victim.getGameMode() == GameMode.CREATIVE || victim.getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        // Replace the arrow's own hit, which a shield would block.
        event.setCancelled(true);
        // Ignore the short immunity after another hit, but not the longer one after respawning.
        if (victim.getNoDamageTicks() <= victim.getMaximumNoDamageTicks()) {
            victim.setNoDamageTicks(0);
        }
        // Sonic boom damage goes through shields and armor and doesn't wear armor down by itself.
        DamageSource.Builder source = DamageSource.builder(DamageType.SONIC_BOOM).withDirectEntity(arrow);
        if (arrow.getShooter() instanceof Entity shooter) {
            source.withCausingEntity(shooter);
        }
        trail.finish(arrow, victim);
        victim.damage(DAMAGE, source.build());
        arrow.remove();
    }

    /** Wears gear only once the hit is certain, so protected areas and disabled PvP are respected. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim) || !railgun.isShot(event.getDamager())
                || event.getDamageSource().getDamageType() != DamageType.SONIC_BOOM) {
            return;
        }
        boolean shielded = isShielding(victim, event.getDamager().getVelocity());
        if (shielded) {
            breakItem(victim, victim.getActiveItemHand(), Sound.ITEM_SHIELD_BREAK);
        }
        for (EquipmentSlot slot : ARMOR) {
            wearArmor(victim, slot, shielded ? SHIELDED_ARMOR_WEAR : ARMOR_WEAR);
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        DamageSource source = event.getDamageSource();
        if (!railgun.isShot(source.getDirectEntity())) {
            return;
        }
        Component message = event.getPlayer().displayName().append(Component.text(" was railgunned"));
        if (source.getCausingEntity() instanceof Player killer) {
            message = message.append(Component.text(" by ")).append(killer.displayName());
        }
        event.deathMessage(message);
    }

    /** Like vanilla, a raised shield only covers the side the player is facing. */
    private static boolean isShielding(Player victim, Vector arrowDirection) {
        if (!victim.isBlocking() || victim.getActiveItem().getType() != Material.SHIELD) {
            return false;
        }
        double yaw = Math.toRadians(victim.getYaw());
        return -Math.sin(yaw) * arrowDirection.getX() + Math.cos(yaw) * arrowDirection.getZ() < 0;
    }

    private static void wearArmor(Player victim, EquipmentSlot slot, double share) {
        PlayerInventory inventory = victim.getInventory();
        ItemStack item = inventory.getItem(slot);
        if (item.isEmpty() || item.getType() == Material.ELYTRA
                || !(item.getItemMeta() instanceof Damageable meta) || meta.isUnbreakable()) {
            return;
        }
        int max = meta.hasMaxDamage() ? meta.getMaxDamage() : item.getType().getMaxDurability();
        if (max <= 0) {
            return;
        }
        int damage = meta.getDamage() + (int) Math.ceil(max * share);
        if (damage >= max) {
            breakItem(victim, slot, Sound.ENTITY_ITEM_BREAK);
            return;
        }
        meta.setDamage(damage);
        item.setItemMeta(meta);
        inventory.setItem(slot, item);
    }

    private static void breakItem(Player player, EquipmentSlot slot, Sound sound) {
        player.getInventory().setItem(slot, null);
        player.getWorld().playSound(player.getLocation(), sound, SoundCategory.PLAYERS, 1f, 1f);
    }
}
