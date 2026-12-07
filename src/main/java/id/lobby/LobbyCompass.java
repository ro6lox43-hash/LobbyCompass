package id.lobby;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;

public class LobbyCompass extends JavaPlugin implements Listener, CommandExecutor {

    private static final Material[] RAINBOW = {
            Material.RED_STAINED_GLASS_PANE, Material.ORANGE_STAINED_GLASS_PANE,
            Material.YELLOW_STAINED_GLASS_PANE, Material.LIME_STAINED_GLASS_PANE,
            Material.LIGHT_BLUE_STAINED_GLASS_PANE, Material.BLUE_STAINED_GLASS_PANE,
            Material.PURPLE_STAINED_GLASS_PANE, Material.MAGENTA_STAINED_GLASS_PANE,
            Material.PINK_STAINED_GLASS_PANE};

    private static class MenuHolder implements InventoryHolder {
        final String id;
        Inventory inv;
        MenuHolder(String id) { this.id = id; }
        @Override public Inventory getInventory() { return inv; }
    }

    private NamespacedKey compassKey;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        compassKey = new NamespacedKey(this, "menu_compass");
        Bukkit.getPluginManager().registerEvents(this, this);
        getCommand("lobbycompass").setExecutor(this);
    }

    private String col(String s) {
        return ChatColor.translateAlternateColorCodes('&', s);
    }

    private ItemStack createCompass() {
        ItemStack it = new ItemStack(Material.COMPASS);
        ItemMeta m = it.getItemMeta();
        m.setDisplayName(col(getConfig().getString("compass.name", "&6Menu Server")));
        List<String> lore = new ArrayList<>();
        for (String l : getConfig().getStringList("compass.lore")) lore.add(col(l));
        m.setLore(lore);
        m.setEnchantmentGlintOverride(true);
        m.getPersistentDataContainer().set(compassKey, PersistentDataType.BYTE, (byte) 1);
        it.setItemMeta(m);
        return it;
    }

    private boolean isCompass(ItemStack it) {
        return it != null && it.hasItemMeta()
                && it.getItemMeta().getPersistentDataContainer().has(compassKey, PersistentDataType.BYTE);
    }

    private boolean inLobby(Player p) {
        String lw = getConfig().getString("compass.lobby-world", "");
        return lw.isEmpty() || lw.equalsIgnoreCase(p.getWorld().getName());
    }

    private void removeCompasses(Player p) {
        ItemStack[] contents = p.getInventory().getContents();
        for (int i = 0; i < contents.length; i++)
            if (isCompass(contents[i])) p.getInventory().setItem(i, null);
    }

    private void giveCompass(Player p) {
        removeCompasses(p);
        int slot = Math.max(0, Math.min(8, getConfig().getInt("compass.slot", 4)));
        p.getInventory().setItem(slot, createCompass());
    }

    private void open(Player p, String id) {
        ConfigurationSection m = getConfig().getConfigurationSection("menus." + id);
        if (m == null) { p.sendMessage(col("&cMenu '" + id + "' tidak ditemukan.")); return; }

        int size = Math.max(9, Math.min(54, (m.getInt("size", 27) / 9) * 9));
        MenuHolder h = new MenuHolder(id);
        Inventory inv = Bukkit.createInventory(h, size, col(m.getString("title", "Menu")));
        h.inv = inv;

        if (getConfig().getBoolean("rainbow-filler", true)) {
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
                if (slot < 0 || slot >= size) continue;

                Material mat = Material.matchMaterial(it.getString("material", "STONE"));
                if (mat == null || mat.isAir()) mat = Material.STONE;
                ItemStack item = new ItemStack(mat);
                ItemMeta meta = item.getItemMeta();
                meta.setDisplayName(col(it.getString("name", key)));
                List<String> lore = new ArrayList<>();
                for (String l : it.getStringList("lore")) lore.add(col(l));
                meta.setLore(lore);
                meta.addItemFlags(ItemFlag.values());
                item.setItemMeta(meta);
                inv.setItem(slot, item);
            }
        }
        p.openInventory(inv);
    }

    private void handleClick(Player p, String menuId, int slot) {
        ConfigurationSection items = getConfig().getConfigurationSection("menus." + menuId + ".items");
        if (items == null) return;
        for (String key : items.getKeys(false)) {
            ConfigurationSection it = items.getConfigurationSection(key);
            if (it == null || it.getInt("slot", -1) != slot) continue;

            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
            String sub = it.getString("menu");
            List<String> cmds = it.getStringList("commands");
            Bukkit.getScheduler().runTask(this, () -> {
                if (sub != null) { open(p, sub); return; }
                p.closeInventory();
                for (String cmd : cmds) run(p, cmd);
            });
            return;
        }
    }

    private void run(Player p, String raw) {
        String cmd = raw.replace("%player%", p.getName()).trim();
        boolean asPlayer = false;
        if (cmd.startsWith("player:")) { asPlayer = true; cmd = cmd.substring(7).trim(); }
        else if (cmd.startsWith("console:")) cmd = cmd.substring(8).trim();
        if (cmd.startsWith("/")) cmd = cmd.substring(1);
        boolean ok = Bukkit.dispatchCommand(asPlayer ? p : Bukkit.getConsoleSender(), cmd);
        if (!ok) p.sendMessage(col("&cPerintah gagal dijalankan: &f/" + cmd));
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (a.length == 0) {
            if (s instanceof Player pl) open(pl, "main");
            return true;
        }
        if (!s.hasPermission("lobbycompass.admin")) {
            s.sendMessage(col("&cKamu tidak punya izin."));
            return true;
        }
        switch (a[0].toLowerCase()) {
            case "give" -> {
                Player t = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : (s instanceof Player pl ? pl : null);
                if (t == null) { s.sendMessage(col("&cPemain tidak ditemukan.")); return true; }
                giveCompass(t);
                s.sendMessage(col("&aCompass diberikan ke " + t.getName() + "."));
            }
            case "reload" -> {
                reloadConfig();
                s.sendMessage(col("&aConfig dimuat ulang."));
            }
            default -> s.sendMessage(col("&e/lobbycompass [give <pemain>|reload]"));
        }
        return true;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (!getConfig().getBoolean("compass.give-on-join", true)) return;
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (p.isOnline() && inLobby(p)) giveCompass(p);
        }, 20L);
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        if (inLobby(p)) giveCompass(p);
        else removeCompasses(p);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (p.isOnline() && inLobby(p)) giveCompass(p);
        }, 5L);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        e.getDrops().removeIf(this::isCompass);
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (!isCompass(e.getItem())) return;
        e.setCancelled(true);
        open(e.getPlayer(), "main");
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        Inventory top = e.getView().getTopInventory();
        if (top.getHolder() instanceof MenuHolder h) {
            e.setCancelled(true);
            if (e.getClickedInventory() == top) handleClick(p, h.id, e.getSlot());
            return;
        }
        if (isCompass(e.getCurrentItem()) || isCompass(e.getCursor())) e.setCancelled(true);
        if (e.getClick() == ClickType.NUMBER_KEY && e.getHotbarButton() >= 0
                && isCompass(p.getInventory().getItem(e.getHotbarButton()))) e.setCancelled(true);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof MenuHolder) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (isCompass(e.getItemDrop().getItemStack())) e.setCancelled(true);
    }
    }
