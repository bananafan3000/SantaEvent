package com.santaevent;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class SantaPlugin extends JavaPlugin implements Listener {

    NamespacedKey lootKey, partsKey, santaKey;
    SantaRun run;
    private File lootFile;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        lootKey = new NamespacedKey(this, "loot");
        partsKey = new NamespacedKey(this, "parts");
        santaKey = new NamespacedKey(this, "santa");
        lootFile = new File(getDataFolder(), "presentloot.yml");
        getServer().getPluginManager().registerEvents(this, this);
    }

    @Override
    public void onDisable() {
        if (run != null) run.stop();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Only players can use this.");
            return true;
        }
        String sub = args.length > 0 ? args[0].toLowerCase() : "";
        switch (sub) {
            case "" -> {
                if (run != null) { p.sendMessage("§cThe Santa event is already running. Use /santa stop first."); return true; }
                List<ItemStack> loot = loadLoot();
                if (loot.isEmpty()) p.sendMessage("§eNote: the present loot chest is empty, so presents will be empty. Fill it with /santa presentloot.");
                reloadConfig();
                run = new SantaRun(this, p.getLocation(), loot);
                run.start();
                p.sendMessage("§aSanta is on his way!");
            }
            case "stop" -> {
                if (run == null) { p.sendMessage("§cThe Santa event is not running."); return true; }
                run.stop();
                p.sendMessage("§aSanta event stopped. Presents already on the ground stay there.");
            }
            case "presentloot" -> {
                LootHolder holder = new LootHolder();
                holder.inv = Bukkit.createInventory(holder, 54, net.kyori.adventure.text.Component.text("Santa present loot"));
                holder.inv.setContents(loadLoot().toArray(new ItemStack[0]));
                p.openInventory(holder.inv);
            }
            default -> p.sendMessage("§eUsage: /santa, /santa stop, /santa presentloot");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length != 1) return List.of();
        return java.util.stream.Stream.of("stop", "presentloot").filter(s -> s.startsWith(args[0].toLowerCase())).toList();
    }

    @EventHandler
    public void onSantaHit(org.bukkit.event.entity.EntityDamageEvent e) {
        if (e.getEntity().getPersistentDataContainer().has(santaKey)) e.setCancelled(true);
    }

    // ---- present loot chest ----

    static final class LootHolder implements InventoryHolder {
        Inventory inv;
        @Override public Inventory getInventory() { return inv; }
    }

    @SuppressWarnings("unchecked")
    List<ItemStack> loadLoot() {
        List<?> raw = YamlConfiguration.loadConfiguration(lootFile).getList("items", List.of());
        List<ItemStack> out = new ArrayList<>();
        for (Object o : raw) if (o instanceof ItemStack it && !it.getType().isAir()) out.add(it);
        return out;
    }

    @EventHandler
    public void onLootClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof LootHolder)) return;
        List<ItemStack> items = new ArrayList<>();
        for (ItemStack it : e.getInventory().getContents()) if (it != null && !it.getType().isAir()) items.add(it);
        YamlConfiguration y = new YamlConfiguration();
        y.set("items", items);
        try {
            y.save(lootFile);
            e.getPlayer().sendMessage("§aPresent loot saved (" + items.size() + " stacks).");
        } catch (IOException ex) {
            getLogger().severe("Could not save presentloot.yml: " + ex.getMessage());
            e.getPlayer().sendMessage("§cCould not save the present loot! Check the console.");
        }
    }

    // ---- claiming presents ----

    @EventHandler
    public void onPresentClick(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || !(e.getRightClicked() instanceof Interaction box)) return;
        var pdc = box.getPersistentDataContainer();
        byte[] data = pdc.get(lootKey, PersistentDataType.BYTE_ARRAY);
        if (data == null) return;
        e.setCancelled(true);
        pdc.remove(lootKey); // first click wins
        Player p = e.getPlayer();
        for (ItemStack it : ItemStack.deserializeItemsFromBytes(data)) {
            if (it == null) continue;
            p.getInventory().addItem(it).values().forEach(left -> p.getWorld().dropItemNaturally(p.getLocation(), left));
        }
        String parts = pdc.get(partsKey, PersistentDataType.STRING);
        if (parts != null) for (String id : parts.split(",")) {
            Entity en = Bukkit.getEntity(UUID.fromString(id));
            if (en != null) en.remove();
        }
        box.getWorld().spawnParticle(org.bukkit.Particle.HAPPY_VILLAGER, box.getLocation().add(0, 0.4, 0), 20, 0.3, 0.3, 0.3);
        box.remove();
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.5f);
        p.sendMessage("§aYou opened a present! Merry Christmas!");
    }
}
