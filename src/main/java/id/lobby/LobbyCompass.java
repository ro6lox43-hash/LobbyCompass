package id.lobby;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;

public class LobbyCompass extends JavaPlugin implements Listener, TabExecutor {

    private NamespacedKey compassKey;
    public MenuGui menus;
    public Editor editor;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        compassKey = new NamespacedKey(this, "menu_compass");
        menus = new MenuGui(this);
        editor = new Editor(this);
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getPluginManager().registerEvents(menus, this);
        Bukkit.getPluginManager().registerEvents(editor, this);
        getCommand("lobbycompass").setExecutor(this);
        getCommand("lobbycompass").setTabCompleter(this);
    }

    public String col(String s) {
        return ChatColor.translateAlternateColorCodes('&', s);
    }

    public boolean isAdmin(CommandSender s) {
        return s.hasPermission("lobbycompass.admin");
    }

    private ItemStack createCompass() {
        ItemStack it = new ItemStack(Material.COMPASS);
        ItemMeta m = it.getItemMeta();
        m.setDisplayName(col(getConfig().getString("compass.name", "&6Server Menu")));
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

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        String sub = a.length == 0 ? "help" : a[0].toLowerCase();

        if (sub.equals("help")) {
            s.sendMessage(col("&6&lLobbyCompass"));
            s.sendMessage(col("&7Use the compass in your hotbar to open the server menu."));
            if (isAdmin(s)) {
                s.sendMessage(col("&e/lc test [menu] &7- open the menu as players see it"));
                s.sendMessage(col("&e/lc edit &7- open the editor"));
                s.sendMessage(col("&e/lc give [player] &7- give the compass"));
                s.sendMessage(col("&e/lc reload &7- reload config.yml"));
            }
            return true;
        }

        if (!isAdmin(s)) {
            s.sendMessage(col("&cYou don't have permission."));
            return true;
        }

        switch (sub) {
            case "test" -> {
                if (s instanceof Player p) menus.open(p, a.length > 1 ? a[1] : "main");
                else s.sendMessage("Players only.");
            }
            case "edit" -> {
                if (s instanceof Player p) editor.openMenus(p);
                else s.sendMessage("Players only.");
            }
            case "give" -> {
                Player t = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : (s instanceof Player pl ? pl : null);
                if (t == null) { s.sendMessage(col("&cPlayer not found.")); return true; }
                giveCompass(t);
                s.sendMessage(col("&aCompass given to " + t.getName() + "."));
            }
            case "reload" -> {
                reloadConfig();
                s.sendMessage(col("&aConfig reloaded."));
            }
            default -> s.sendMessage(col("&cUnknown command. Use /lc help"));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        List<String> out = new ArrayList<>();
        if (!isAdmin(s)) return out;
        if (a.length == 1) {
            out.addAll(List.of("help", "test", "edit", "give", "reload"));
        } else if (a.length == 2 && a[0].equalsIgnoreCase("test")) {
            ConfigurationSection m = getConfig().getConfigurationSection("menus");
            if (m != null) out.addAll(m.getKeys(false));
        }
        String prefix = a[a.length - 1].toLowerCase();
        out.removeIf(o -> !o.toLowerCase().startsWith(prefix));
        return out;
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
        menus.open(e.getPlayer(), "main");
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getView().getTopInventory().getHolder() instanceof Gui) return;
        if (isCompass(e.getCurrentItem()) || isCompass(e.getCursor())) e.setCancelled(true);
        if (e.getClick() == ClickType.NUMBER_KEY && e.getHotbarButton() >= 0
                && isCompass(p.getInventory().getItem(e.getHotbarButton()))) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (isCompass(e.getItemDrop().getItemStack())) e.setCancelled(true);
    }
}
