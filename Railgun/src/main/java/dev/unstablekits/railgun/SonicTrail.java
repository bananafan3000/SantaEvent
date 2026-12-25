package dev.unstablekits.railgun;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

/** The warden sonic boom that follows a railgun arrow. */
final class SonicTrail {

    /** Told about every stretch the arrow has flown. */
    interface Flight {
        void moved(Location from, Location to);
    }

    private static final double SPACING = 1.5;

    private final Plugin plugin;

    SonicTrail(Plugin plugin) {
        this.plugin = plugin;
    }

    void start(Entity arrow, Flight flight) {
        World world = arrow.getWorld();
        Location muzzle = arrow.getLocation();
        world.playSound(muzzle, Sound.ENTITY_WARDEN_SONIC_BOOM, SoundCategory.PLAYERS, 2f, 1.2f);
        world.playSound(muzzle, Sound.ITEM_TRIDENT_THUNDER, SoundCategory.PLAYERS, 0.6f, 1.8f);
        new BukkitRunnable() {
            private Location last = muzzle;

            @Override
            public void run() {
                Location now = arrow.getLocation();
                boolean sameWorld = now.getWorld() == last.getWorld();
                if (sameWorld) {
                    flight.moved(last, now);
                }
                if (!arrow.isValid() || arrow instanceof AbstractArrow shot && shot.isInBlock()) {
                    cancel();
                    return;
                }
                if (sameWorld) {
                    draw(last, now);
                }
                last = now;
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    void finish(Entity arrow, LivingEntity victim) {
        Location chest = victim.getLocation().add(0, victim.getHeight() / 2, 0);
        draw(arrow.getLocation(), chest);
        victim.getWorld().spawnParticle(Particle.SONIC_BOOM, chest, 1);
        victim.getWorld().playSound(chest, Sound.ENTITY_WARDEN_SONIC_BOOM, SoundCategory.PLAYERS, 1.5f, 0.8f);
    }

    private static void draw(Location from, Location to) {
        Vector path = to.toVector().subtract(from.toVector());
        int steps = (int) Math.ceil(path.length() / SPACING);
        for (int i = 0; i < steps; i++) {
            Location point = from.clone().add(path.clone().multiply((double) i / steps));
            from.getWorld().spawnParticle(Particle.SONIC_BOOM, point, 1);
        }
    }
}
