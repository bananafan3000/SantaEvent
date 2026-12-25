package dev.unstablekits.railgun;

import org.bukkit.plugin.java.JavaPlugin;

public final class RailgunPlugin extends JavaPlugin {

    @Override
    public void onEnable() {
        RailgunItem item = new RailgunItem(this);
        getServer().getPluginManager().registerEvents(new RailgunListener(this, item, new SonicTrail(this)), this);
        RailgunCommand command = new RailgunCommand(item);
        getCommand("railgun").setExecutor(command);
        getCommand("railgun").setTabCompleter(command);
    }
}
