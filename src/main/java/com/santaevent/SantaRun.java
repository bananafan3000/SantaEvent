package com.santaevent;

import io.papermc.paper.datacomponent.item.ResolvableProfile;
import io.papermc.paper.entity.TeleportFlag;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.profile.PlayerTextures;
import net.kyori.adventure.key.Key;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.StringJoiner;
import java.util.concurrent.ThreadLocalRandom;

/** One run of the Santa event: the flying model, present drops, snow and sounds. */
final class SantaRun {

    private static final int STEP = 2; // ticks between updates
    private static final Material[] WOOL = {
            Material.WHITE_WOOL, Material.ORANGE_WOOL, Material.MAGENTA_WOOL, Material.LIGHT_BLUE_WOOL,
            Material.YELLOW_WOOL, Material.LIME_WOOL, Material.PINK_WOOL, Material.GRAY_WOOL,
            Material.LIGHT_GRAY_WOOL, Material.CYAN_WOOL, Material.PURPLE_WOOL, Material.BLUE_WOOL,
            Material.BROWN_WOOL, Material.GREEN_WOOL, Material.RED_WOOL, Material.BLACK_WOOL};

    private final SantaPlugin plugin;
    private final World world;
    private final Location center;
    private final double cx, cz, ax, bz, y, speed, hoRadius;
    private final int dropTicks, presentCount, lingerTicks;
    private final List<List<ItemStack>> shares = new ArrayList<>();

    private final List<List<BlockDisplay>> groups = new ArrayList<>();
    private final List<Double> groupBack = new ArrayList<>();
    private List<BlockDisplay> parts;
    private final List<Falling> falling = new ArrayList<>();
    private final List<long[]> tickets = new ArrayList<>();
    private ItemDisplay seat;
    private Mannequin santa;
    private BukkitTask task;
    private int t, dropped, lastDropTick, snowEndTick = Integer.MAX_VALUE;
    private boolean modelGone;
    private double yaw, u;
    private boolean onOval;
    private double lx, ly, lz, tx, tz; // leading reindeer position, and where it joins the oval
    private final List<double[]> trail = new ArrayList<>(); // path the leader flew, newest last
    private Location pos;

    SantaRun(SantaPlugin plugin, Location at, List<ItemStack> loot) {
        this.plugin = plugin;
        var c = plugin.getConfig();
        world = at.getWorld();
        center = at.toBlockLocation().add(0.5, 0, 0.5);
        y = center.getY() + c.getDouble("height", 40);
        hoRadius = c.getDouble("hohoho-radius", 80);
        speed = Math.max(1, c.getDouble("speed", 8));
        double[] a = corner(c.getString("area-corner-1")), b = corner(c.getString("area-corner-2"));
        if (a != null && b != null) { // fly an oval inside the spawn area
            cx = (a[0] + b[0]) / 2; cz = (a[1] + b[1]) / 2;
            ax = Math.max(5, Math.abs(a[0] - b[0]) / 2 * 0.8); bz = Math.max(5, Math.abs(a[1] - b[1]) / 2 * 0.8);
        } else { // fly a circle around the spot where /santa was typed
            cx = center.getX(); cz = center.getZ();
            ax = bz = c.getDouble("circle-radius", 25);
        }
        dropTicks = Math.max(STEP, (int) (c.getDouble("seconds-between-presents", 4) * 20)) / STEP * STEP;
        presentCount = Math.max(1, c.getInt("presents", 30));
        lingerTicks = (int) (c.getDouble("snow-linger-seconds", 20) * 20);

        // Split the loot as evenly as possible: hand out items one by one, round robin.
        for (int i = 0; i < presentCount; i++) shares.add(new ArrayList<>());
        int cursor = 0;
        for (ItemStack stack : loot) {
            for (int k = 0; k < stack.getAmount(); k++) {
                List<ItemStack> share = shares.get(cursor++ % presentCount);
                ItemStack last = share.isEmpty() ? null : share.get(share.size() - 1);
                if (last != null && last.isSimilar(stack) && last.getAmount() < last.getMaxStackSize()) last.add(1);
                else share.add(stack.asOne());
            }
        }
    }

    private static double[] corner(String text) {
        if (text == null) return null;
        String[] p = text.trim().split("[\\s,]+");
        try {
            return p.length == 2 ? new double[]{Double.parseDouble(p[0]), Double.parseDouble(p[1])} : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    void start() {
        double minX = Math.min(cx - ax, center.getX()) - 24, maxX = Math.max(cx + ax, center.getX()) + 24;
        double minZ = Math.min(cz - bz, center.getZ()) - 24, maxZ = Math.max(cz + bz, center.getZ()) + 24;
        for (int x = (int) Math.floor(minX) >> 4; x <= (int) Math.floor(maxX) >> 4; x++)
            for (int z = (int) Math.floor(minZ) >> 4; z <= (int) Math.floor(maxZ) >> 4; z++) {
                world.addPluginChunkTicket(x, z, plugin);
                tickets.add(new long[]{x, z});
            }
        // Santa appears 10 blocks up and 14 blocks toward +X from the player, then climbs while
        // flying to the nearest point of the oval. The train starts lined up toward that point.
        double sx = center.getX() + 14, sy = center.getY() + 10, sz = center.getZ();
        u = Math.atan2((sz - cz) / bz, (sx - cx) / ax);
        tx = cx + ax * Math.cos(u); tz = cz + bz * Math.sin(u);
        double hx = tx - sx, hz = tz - sz, len = Math.hypot(hx, hz);
        if (len < 1) { hx = 1; hz = 0; len = 1; onOval = true; }
        hx /= len; hz /= len;
        for (double d = -4; d <= 16; d += 0.5) trail.add(new double[]{sx + hx * d, sy, sz + hz * d});
        double[] lead = trail.get(trail.size() - 1);
        lx = lead[0]; ly = lead[1]; lz = lead[2];
        // Each reindeer row and the sled follow the same path, so the reindeer turn first.
        group(0);
        buildReindeer(0, -1.32);
        for (int row = 3; row >= 0; row--) {
            group(12 - row * 3.0);
            buildReindeer(-0.6, -1.32);
            buildReindeer(0.6, -1.32);
        }
        group(15.92); // sled last, so pos/yaw end up at the sled
        buildSled();
        world.spawnParticle(Particle.CLOUD, pos, 80, 3, 1.5, 3, 0.05);
        hoHoHo();
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, STEP, STEP);
    }

    private void tick() {
        t += STEP;
        if (!modelGone) {
            moveLeader();
            for (int i = 0; i < groups.size(); i++) {
                place(groupBack.get(i));
                for (BlockDisplay d : groups.get(i)) d.teleport(pos);
            }
            seat.teleport(local(0, 1.2, 0.2), TeleportFlag.EntityState.RETAIN_PASSENGERS);
            santa.setRotation((float) yaw, 0);
            if (dropped < presentCount && t % dropTicks == 0) dropPresent();
            if (dropped >= presentCount && t - lastDropTick >= 100) {
                world.spawnParticle(Particle.CLOUD, pos, 80, 3, 1.5, 3, 0.05);
                removeModel();
                snowEndTick = t + lingerTicks;
            }
        }
        for (Iterator<Falling> it = falling.iterator(); it.hasNext(); ) if (it.next().step()) it.remove();
        if (t % 4 == 0 && t < snowEndTick) snow();
        if (modelGone && falling.isEmpty() && t >= snowEndTick) stop();
    }

    /** Ends the event. Presents still in the air land at once; presents on the ground stay. */
    void stop() {
        if (task != null) task.cancel();
        removeModel();
        for (Falling f : falling) f.land();
        falling.clear();
        for (long[] c : tickets) world.removePluginChunkTicket((int) c[0], (int) c[1], plugin);
        tickets.clear();
        plugin.run = null;
    }

    // ---------------------------------------------------------------- movement

    private void group(double back) {
        parts = new ArrayList<>();
        groups.add(parts);
        groupBack.add(back);
        place(back);
    }

    private void moveLeader() {
        double step = speed * STEP / 20.0;
        ly = Math.min(y, ly + step * 0.6); // climb to the normal height
        if (!onOval) {
            double dx = tx - lx, dz = tz - lz, d = Math.hypot(dx, dz);
            if (d <= step) { lx = tx; lz = tz; onOval = true; }
            else { lx += dx / d * step; lz += dz / d * step; }
        } else {
            u += step / pathSpeed(u);
            lx = cx + ax * Math.cos(u); lz = cz + bz * Math.sin(u);
        }
        trail.add(new double[]{lx, ly, lz});
        if (trail.size() > 400) trail.remove(0);
    }

    private double pathSpeed(double a) {
        return Math.hypot(ax * Math.sin(a), bz * Math.cos(a));
    }

    /** Sets pos/yaw to the point on the leader's path that is {@code back} blocks behind it. */
    private void place(double back) {
        int i = trail.size() - 1;
        double[] p = trail.get(i), q = p;
        double left = back, f = 0;
        while (i > 0) {
            q = trail.get(i - 1);
            double seg = Math.sqrt(sq(p[0] - q[0]) + sq(p[1] - q[1]) + sq(p[2] - q[2]));
            if (seg >= left && seg > 0) { f = left / seg; break; }
            left -= seg;
            p = q;
            i--;
        }
        double x = p[0] + (q[0] - p[0]) * f, yy = p[1] + (q[1] - p[1]) * f, z = p[2] + (q[2] - p[2]) * f;
        // heading = direction of travel on this stretch (look further ahead if it was straight up)
        for (int j = i; j < trail.size(); j++) {
            double[] a = trail.get(Math.max(0, j - 1)), b = trail.get(j);
            if (Math.hypot(b[0] - a[0], b[2] - a[2]) > 0.01) {
                yaw = Math.toDegrees(Math.atan2(-(b[0] - a[0]), b[2] - a[2]));
                break;
            }
        }
        pos = new Location(world, x, yy, z, (float) yaw, 0);
    }

    private static double sq(double v) { return v * v; }

    /** World location of a point given in model space (x = left, y = up, z = forward). */
    private Location local(double lx, double ly, double lz) {
        double r = Math.toRadians(yaw), cos = Math.cos(r), sin = Math.sin(r);
        Location l = pos.clone().add(lx * cos - lz * sin, ly, lx * sin + lz * cos);
        return l;
    }

    // ---------------------------------------------------------------- model

    private double s, ox, oy, oz; // current voxel size and offset

    /** Box in voxel coords (x = forward, y = up, z = left), max values exclusive. */
    private void box(Material m, double x0, double x1, double y0, double y1, double z0, double z1, boolean bright) {
        float sx = (float) ((z1 - z0) * s), sy = (float) ((y1 - y0) * s), sz = (float) ((x1 - x0) * s);
        Vector3f tr = new Vector3f((float) (ox + z0 * s), (float) (oy + y0 * s), (float) (oz + x0 * s));
        parts.add(world.spawn(pos, BlockDisplay.class, d -> {
            d.setBlock(m.createBlockData());
            d.setTransformation(new Transformation(tr, new AxisAngle4f(), new Vector3f(sx, sy, sz), new AxisAngle4f()));
            d.setTeleportDuration(STEP);
            d.setViewRange(4f);
            d.setPersistent(false);
            if (bright) d.setBrightness(new Display.Brightness(15, 15));
        }));
    }

    /** Box with inclusive integer voxel ranges, like the design scripts. */
    private void b(Material m, int x0, int x1, int y0, int y1, int z0, int z1) {
        box(m, x0, x1 + 1, y0, y1 + 1, z0, z1 + 1, false);
    }

    private void buildSled() {
        s = 0.2; ox = -5 * s; oy = 0; oz = -8 * s;
        Material gold = Material.GOLD_BLOCK, red = Material.RED_CONCRETE, seatM = Material.RED_WOOL;
        for (int z : new int[]{0, 9}) {
            b(gold, 0, 15, 0, 0, z, z);
            int[][] curl = {{16, 1}, {17, 2}, {17, 3}, {16, 4}, {15, 4}, {-1, 1}};
            for (int[] p : curl) b(gold, p[0], p[0], p[1], p[1], z, z);
            for (int sx : new int[]{3, 11}) b(Material.DARK_OAK_PLANKS, sx, sx, 1, 2, z, z);
        }
        b(red, 1, 14, 3, 3, 1, 8);
        b(red, 1, 13, 4, 6, 1, 1); b(red, 1, 13, 4, 6, 8, 8);
        b(gold, 1, 13, 7, 7, 1, 1); b(gold, 1, 13, 7, 7, 8, 8);
        b(red, 14, 14, 4, 8, 1, 8);
        b(gold, 15, 15, 8, 9, 1, 8); b(gold, 16, 16, 9, 9, 1, 8);
        b(red, 1, 1, 4, 10, 1, 8); b(gold, 1, 1, 11, 11, 1, 8);
        b(red, 1, 1, 8, 10, 0, 0); b(red, 1, 1, 8, 10, 9, 9);
        b(seatM, 7, 10, 4, 5, 2, 7);
        b(seatM, 6, 6, 4, 8, 2, 7);
        // gift sack (x 2..5); its back half-layer leaves room for the hidden 8x8 picture
        Material sack = Material.BROWN_WOOL;
        box(sack, 2.5, 6, 4, 11, 2, 7, false);
        box(sack, 2, 2.5, 4, 5.5, 2, 7, false);
        box(sack, 2, 2.5, 9.5, 11, 2, 7, false);
        box(sack, 2, 2.5, 5.5, 9.5, 2, 2.5, false);
        box(sack, 2, 2.5, 5.5, 9.5, 6.5, 7, false);
        b(sack, 3, 4, 11, 11, 3, 5); b(gold, 3, 4, 12, 12, 4, 4);
        b(Material.LIME_WOOL, 2, 3, 4, 8, 7, 7); b(Material.LIGHT_BLUE_WOOL, 4, 5, 4, 9, 7, 7);
        b(Material.LIME_WOOL, 3, 4, 11, 12, 6, 6);
        // hidden picture on the back of the sack, facing the backrest
        String[] rows = {"12333321", "23333332", "3333w333", "23333332", "1w333w21", "12333321", "pkppppkp", "wgwwwwgw"};
        for (int r = 0; r < 8; r++)
            for (int c = 0; c < 8; c++) {
                Material m = switch (rows[r].charAt(c)) {
                    case '1' -> Material.NETHER_WART_BLOCK;
                    case '2' -> Material.RED_CONCRETE;
                    case '3' -> Material.REDSTONE_BLOCK;
                    case 'w' -> Material.WHITE_CONCRETE;
                    case 'p' -> Material.WHITE_TERRACOTTA;
                    case 'k' -> Material.BLACK_CONCRETE;
                    default -> Material.LIGHT_GRAY_CONCRETE;
                };
                double y = (18 - r) / 2.0, z = (5 + c) / 2.0;
                box(m, 2, 2.5, y, y + 0.5, z, z + 0.5, false);
            }
        // Santa sits on the seat
        seat = world.spawn(local(0, 1.2, 0.2), ItemDisplay.class, d -> {
            d.setTeleportDuration(STEP);
            d.setPersistent(false);
        });
        santa = world.spawn(seat.getLocation(), Mannequin.class, m -> {
            m.setGravity(false);
            m.setInvulnerable(true);
            m.setImmovable(true);
            m.setSilent(true);
            m.setPersistent(false);
            m.getPersistentDataContainer().set(plugin.santaKey, PersistentDataType.BYTE, (byte) 1);
            m.customName(Component.text("Santa Claus", NamedTextColor.RED));
            m.setCustomNameVisible(true);
            m.setDescription(Component.text("Ho Ho Ho!", NamedTextColor.WHITE));
            String skin = plugin.getConfig().getString("santa-skin-player", "");
            if (skin != null && !skin.isBlank()) {
                m.setProfile(ResolvableProfile.resolvableProfile().name(skin.trim()).build());
            } else { // Santa skin from the SantaEvent resource pack
                m.setProfile(ResolvableProfile.resolvableProfile()
                        .skinPatch(sp -> sp.body(Key.key("santaevent", "entity/santa")).model(PlayerTextures.SkinModel.CLASSIC))
                        .build());
            }
        });
        seat.addPassenger(santa);
    }

    /** Approved reindeer v7. centerX = sideways position of its middle, backZ = where its tail starts. */
    private void buildReindeer(double centerX, double backZ) {
        s = 0.12; ox = centerX - 3 * s; oy = 0.2; oz = backZ + s;
        Material body = Material.SPRUCE_PLANKS, white = Material.WHITE_WOOL, black = Material.BLACK_CONCRETE;
        Material ant = Material.STRIPPED_BIRCH_LOG, tip = Material.SMOOTH_SANDSTONE;
        for (int lx : new int[]{1, 9})
            for (int lz : new int[]{0, 4}) {
                b(body, lx, lx + 1, 1, 6, lz, lz + 1);
                b(black, lx, lx + 1, 0, 0, lz, lz + 1);
            }
        b(body, 0, 11, 7, 11, 0, 5);
        b(white, -1, -1, 10, 11, 2, 3);
        b(body, 11, 13, 10, 13, 1, 4);
        b(body, 12, 16, 12, 16, 0, 5);
        b(Material.WHITE_TERRACOTTA, 17, 19, 12, 14, 1, 4);
        box(Material.REDSTONE_BLOCK, 20, 21, 13, 15, 2, 4, true);
        // eyes sit on the head's sides; pushed out a hair so they don't flicker
        box(black, 16, 17.01, 14, 15, -0.01, 1, false);
        box(black, 16, 17.01, 14, 15, 5, 6.01, false);
        for (int z : new int[]{-1, 6}) {
            b(body, 12, 13, 15, 15, z, z);
            b(body, 13, 13, 16, 16, z, z);
            b(white, 12, 12, 16, 16, z, z);
        }
        for (int[] zs : new int[][]{{1, -1}, {4, 1}}) {
            int z0 = zs[0], sd = zs[1], z1 = z0 + sd, z2 = z0 + 2 * sd;
            b(ant, 13, 13, 17, 18, z0, z0);
            b(ant, 13, 13, 19, 20, z1, z1);
            b(ant, 13, 13, 21, 22, z2, z2);
            b(ant, 14, 14, 19, 19, z1, z1);
            b(ant, 15, 15, 20, 20, z1, z1);
            b(ant, 14, 14, 21, 21, z2, z2);
            b(ant, 15, 15, 22, 22, z2, z2);
            b(ant, 12, 12, 22, 22, z2, z2);
            b(tip, 16, 16, 21, 21, z1, z1);
            b(tip, 16, 16, 23, 23, z2, z2);
            b(tip, 12, 13, 23, 23, z2, z2);
            b(tip, 13, 13, 24, 24, z2, z2);
        }
    }

    private void removeModel() {
        if (modelGone) return;
        modelGone = true;
        groups.forEach(g -> g.forEach(Entity::remove));
        groups.clear();
        if (santa != null) santa.remove();
        if (seat != null) seat.remove();
    }

    // ---------------------------------------------------------------- effects

    private List<Player> nearby() {
        List<Player> out = new ArrayList<>();
        Location ref = modelGone ? center : pos;
        for (Player p : world.getPlayers()) if (p.getLocation().distanceSquared(ref) <= hoRadius * hoRadius) out.add(p);
        return out;
    }

    private void hoHoHo() {
        String custom = plugin.getConfig().getString("summon-sound");
        for (Player p : nearby()) {
            p.sendActionBar(Component.text("Ho Ho Ho! Merry Christmas!", NamedTextColor.RED));
            if (custom != null && !custom.isBlank()) { // sound from the server resource pack
                p.playSound(p.getLocation(), custom.trim(), 1f, 1f);
                continue;
            }
            for (int i = 0; i < 3; i++) {
                int delay = i * 7;
                plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                    if (!p.isOnline()) return;
                    p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_CELEBRATE, 1f, 0.5f);
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.6f, 1.2f + delay / 30f);
                }, delay);
            }
        }
    }

    private void snow() {
        for (Player p : nearby())
            p.spawnParticle(Particle.SNOWFLAKE, p.getLocation().add(0, 6, 0), 40, 10, 3, 10, 0.01);
    }

    // ---------------------------------------------------------------- presents

    private void dropPresent() {
        lastDropTick = t;
        List<ItemStack> loot = shares.get(dropped++);
        Material a = WOOL[ThreadLocalRandom.current().nextInt(WOOL.length)], c;
        do c = WOOL[ThreadLocalRandom.current().nextInt(WOOL.length)];
        while (c == a || (a == Material.BLACK_WOOL && c == Material.WHITE_WOOL) || (a == Material.WHITE_WOOL && c == Material.BLACK_WOOL));
        falling.add(new Falling(local(0, 1.2, -0.9), a, c, loot));
    }

    private final class Falling {
        final List<BlockDisplay> look = new ArrayList<>();
        final Location at;
        final List<ItemStack> loot;
        final double dx = ThreadLocalRandom.current().nextDouble(-0.35, 0.35), dz = ThreadLocalRandom.current().nextDouble(-0.35, 0.35);
        double v, ground;

        Falling(Location from, Material boxM, Material ribbon, List<ItemStack> loot) {
            this.at = from;
            this.loot = loot;
            piece(boxM, -0.3f, 0, -0.3f, 0.6f, 0.6f, 0.6f);
            piece(ribbon, -0.31f, -0.005f, -0.07f, 0.62f, 0.61f, 0.14f);
            piece(ribbon, -0.07f, -0.005f, -0.31f, 0.14f, 0.61f, 0.62f);
            piece(ribbon, -0.12f, 0.6f, -0.12f, 0.24f, 0.12f, 0.24f);
        }

        private void piece(Material m, float x, float y, float z, float sx, float sy, float sz) {
            look.add(world.spawn(at, BlockDisplay.class, d -> {
                d.setBlock(m.createBlockData());
                d.setTransformation(new Transformation(new Vector3f(x, y, z), new AxisAngle4f(), new Vector3f(sx, sy, sz), new AxisAngle4f()));
                d.setTeleportDuration(STEP);
                d.setViewRange(4f);
            }));
        }

        /** Moves the present down. Returns true once it has landed. */
        boolean step() {
            v = Math.min(v + 0.08, 1.6);
            at.add(dx, 0, dz);
            ground = groundAt();
            at.setY(Math.max(ground, at.getY() - v));
            at.setYaw(at.getYaw() + 12);
            for (BlockDisplay d : look) d.teleport(at);
            if (at.getY() > ground) return false;
            land();
            return true;
        }

        private double groundAt() {
            return world.getHighestBlockYAt(at.getBlockX(), at.getBlockZ(), HeightMap.MOTION_BLOCKING) + 1;
        }

        void land() {
            at.setY(groundAt());
            at.setYaw(ThreadLocalRandom.current().nextFloat() * 360);
            for (BlockDisplay d : look) {
                d.setTeleportDuration(0);
                d.teleport(at);
            }
            look.get(0).setGlowing(true);
            world.spawnParticle(Particle.SNOWFLAKE, at.clone().add(0, 0.3, 0), 15, 0.3, 0.1, 0.3, 0.02);
            TextDisplay label = world.spawn(at.clone().add(0, 1.15, 0), TextDisplay.class, d -> {
                d.text(Component.text("Right-click to open!", NamedTextColor.GOLD));
                d.setBillboard(Display.Billboard.CENTER);
                d.setShadowed(true);
            });
            StringJoiner ids = new StringJoiner(",");
            look.forEach(d -> ids.add(d.getUniqueId().toString()));
            ids.add(label.getUniqueId().toString());
            world.spawn(at, Interaction.class, box -> {
                box.setInteractionWidth(0.75f);
                box.setInteractionHeight(0.8f);
                box.setResponsive(true);
                var pdc = box.getPersistentDataContainer();
                pdc.set(plugin.lootKey, PersistentDataType.BYTE_ARRAY, ItemStack.serializeItemsAsBytes(loot));
                pdc.set(plugin.partsKey, PersistentDataType.STRING, ids.toString());
            });
        }
    }
}
