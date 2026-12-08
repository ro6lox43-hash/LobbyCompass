package id.lobby;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

public class MenuGui implements Listener {

    private static final Material[] RAINBOW = {
            Material.RED_STAINED_GLASS_PANE, Material.ORANGE_STAINED_GLASS_PANE,
            Material.YELLOW_STAINED_GLASS_PANE, Material.LIME_STAINED_GLASS_PANE,
            Material.LIGHT_BLUE_STAINED_GLASS_PANE, Material.BLUE_STAINED_GLASS_PANE,
            Material.PURPLE_STAINED_GLASS_PANE, Material.MAGENTA_STAINED_GLASS_PANE,
            Material.PINK_STAINED_GLASS_PANE};

    private final LobbyCompass pl;

    public MenuGui(LobbyCompass pl) {
        this.pl = pl;
    }

    public int menuSize(String id) {
        int s = pl.getConfig().getInt("menus." + id + ".size", 27);
        return Math.max(9, Math.min(45, (s / 9) * 9));
    }

    /** Builds the icon for a button. With editing=true it also shows editor info. */
    public ItemStack icon(ConfigurationSection it, String key, boolean editing) {
        Material mat = Material.matchMaterial(it.getString("material", "STONE"));
        if (mat == null || mat.isAir()) mat = Material.STONE;
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(pl.col(it.getString("name", key)));
        List<String> lore = new ArrayList<>();
        for (String l : it.getStringList("lore")) lore.add(pl.col(l));
        if (editing) {
            lore.add("");
            lore.add("§8Slot " + it.getInt("slot", -1) + " | id: " + key);
            lore.add("§7Action: §f" + describe(it));
            lore.add("§eClick to edit");
        }
        meta.setLore(lore);
        meta.addItemFlags(ItemFlag.values());
        item.setItemMeta(meta);
        return item;
    }

    public String describe(ConfigurationSection it) {
        if (it.getString("menu") != null) return "Opens menu '" + it.getString("menu") + "'";
        if (it.getString("world") != null) return "Teleports to world '" + it.getString("world") + "'";
        List<String> cmds = it.getStringList("commands");
        if (!cmds.isEmpty()) return "Runs " + cmds.size() + " command(s): " + cmds.get(0) + (cmds.size() > 1 ? " ..." : "");
        return "None";
    }

    public void open(Player p, String id) {
        ConfigurationSection m = pl.getConfig().getConfigurationSection("menus." + id);
        if (m == null) {
            p.sendMessage(pl.col("&cMenu '" + id + "' does not exist."));
            return;
        }
        int size = menuSize(id);
        Gui g = new Gui(Gui.Type.PLAY, id, null);
        Inventory inv = Bukkit.createInventory(g, size, pl.col(m.getString("title", "Menu")));
        g.inv = inv;

        if (pl.getConfig().getBoolean("rainbow-filler", true)) {
            for (int i = 0; i < size; i++) {
                ItemStack pane = new ItemStack(RAINBOW[i % RAINBOW.length]);
                ItemMeta pm = pane.getItemMeta();
                pm.setDisplayName(" ");
                pane.setItemMeta(pm);
                inv.setItem(i, pane);
            }
        }

        ConfigurationSection items = m.getConfigurationSection("items");
        if (items != null) {
            for (String key : items.getKeys(false)) {
                ConfigurationSection it = items.getConfigurationSection(key);
                if (it == null) continue;
                int slot = it.getInt("slot", -1);
                if (slot >= 0 && slot < size) inv.setItem(slot, icon(it, key, false));
            }
        }
        p.openInventory(inv);
    }

    private void playClick(Player p, String menuId, int slot) {
        ConfigurationSection items = pl.getConfig().getConfigurationSection("menus." + menuId + ".items");
        if (items == null) return;
        for (String key : items.getKeys(false)) {
            ConfigurationSection it = items.getConfigurationSection(key);
            if (it == null || it.getInt("slot", -1) != slot) continue;
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
            Bukkit.getScheduler().runTask(pl, () -> run(p, it));
            return;
        }
    }

    private void run(Player p, ConfigurationSection it) {
        String sub = it.getString("menu");
        if (sub != null) {
            open(p, sub);
            return;
        }
        String world = it.getString("world");
        List<String> cmds = it.getStringList("commands");
        if (world == null && cmds.isEmpty()) {
            p.sendMessage(pl.col("&7This button has no action yet."));
            return;
        }
        p.closeInventory();
        if (world != null) {
            String tp = pl.getConfig().getString("teleport-command", "mv tp %player% %world%");
            exec(p, tp.replace("%world%", world));
            return;
        }
        for (String c : cmds) exec(p, c);
    }

    private void exec(Player p, String raw) {
        String cmd = raw.replace("%player%", p.getName()).trim();
        boolean asPlayer = false;
        if (cmd.startsWith("player:")) {
            asPlayer = true;
            cmd = cmd.substring(7).trim();
        } else if (cmd.startsWith("console:")) {
            cmd = cmd.substring(8).trim();
        }
        if (cmd.startsWith("/")) cmd = cmd.substring(1);
        boolean ok = Bukkit.dispatchCommand(asPlayer ? p : Bukkit.getConsoleSender(), cmd);
        if (!ok) p.sendMessage(pl.col("&cCommand failed: &f/" + cmd));
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        Inventory top = e.getView().getTopInventory();
        if (!(top.getHolder() instanceof Gui g)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() != top) return;

        int slot = e.getSlot();
        ClickType click = e.getClick();
        if (g.type == Gui.Type.PLAY) {
            playClick(p, g.menu, slot);
            return;
        }
        if (!pl.isAdmin(p)) {
            Bukkit.getScheduler().runTask(pl, () -> p.closeInventory());
            return;
        }
        Bukkit.getScheduler().runTask(pl, () -> pl.editor.click(p, g, slot, click));
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Gui) e.setCancelled(true);
    }
}
