package id.lobby;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/** In-game editor for the compass menus. Only players with lobbycompass.admin (OP) can use it. */
public class Editor implements Listener {

    /** handler returns null on success, or an error message. */
    private record Prompt(Function<String, String> handler, Runnable back) {}

    private final LobbyCompass pl;
    private final ItemEditor itemEd;
    private final Map<UUID, Prompt> prompts = new ConcurrentHashMap<>();

    public Editor(LobbyCompass pl) {
        this.pl = pl;
        this.itemEd = new ItemEditor(pl, this);
    }

    FileConfiguration cfg() {
        return pl.getConfig();
    }

    void save() {
        pl.saveConfig();
    }

    String ip(String menu, String key) {
        return "menus." + menu + ".items." + key;
    }

    ItemStack btn(Material m, String name, String... lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(Arrays.asList(lore));
        it.setItemMeta(meta);
        return it;
    }

    String itemAt(String menu, int slot) {
        ConfigurationSection items = cfg().getConfigurationSection("menus." + menu + ".items");
        if (items == null) return null;
        for (String k : items.getKeys(false))
            if (items.getInt(k + ".slot", -1) == slot) return k;
        return null;
    }

    private List<String> menuIds() {
        ConfigurationSection m = cfg().getConfigurationSection("menus");
        return m == null ? new ArrayList<>() : new ArrayList<>(m.getKeys(false));
    }

    void ask(Player p, String question, Function<String, String> handler, Runnable back) {
        p.closeInventory();
        prompts.put(p.getUniqueId(), new Prompt(handler, back));
        p.sendMessage("§6[Editor] §e" + question);
        p.sendMessage("§7Type your answer in chat, or type §ccancel §7to abort.");
    }

    @EventHandler
    public void onChat(AsyncPlayerChatEvent e) {
        Prompt pr = prompts.remove(e.getPlayer().getUniqueId());
        if (pr == null) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        String msg = e.getMessage().trim();
        Bukkit.getScheduler().runTask(pl, () -> {
            if (!p.isOnline() || !pl.isAdmin(p)) return;
            if (msg.equalsIgnoreCase("cancel")) {
                p.sendMessage("§7Cancelled.");
            } else {
                String err = pr.handler().apply(msg);
                if (err != null) {
                    p.sendMessage("§c" + err);
                } else {
                    save();
                    p.sendMessage("§aSaved.");
                }
            }
            pr.back().run();
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        prompts.remove(e.getPlayer().getUniqueId());
    }

    public void openMenus(Player p) {
        Gui g = new Gui(Gui.Type.EDIT_MENUS, null, null);
        Inventory inv = Bukkit.createInventory(g, 54, "§8Editor: Menus");
        g.inv = inv;
        int i = 0;
        for (String id : menuIds()) {
            if (i >= 45) break;
            ConfigurationSection m = cfg().getConfigurationSection("menus." + id);
            ConfigurationSection items = m.getConfigurationSection("items");
            int count = items == null ? 0 : items.getKeys(false).size();
            inv.setItem(i++, btn(id.equals("main") ? Material.NETHER_STAR : Material.BOOK, "§e" + id,
                    "§7Title: §r" + pl.col(m.getString("title", id)),
                    "§7Items: §f" + count, "", "§eClick to edit"));
        }
        inv.setItem(45, btn(Material.ENDER_EYE, "§bPreview main menu", "§7Opens it as players see it"));
        inv.setItem(49, btn(Material.EMERALD, "§aCreate new menu"));
        inv.setItem(53, btn(Material.BARRIER, "§cClose"));
        p.openInventory(inv);
    }

    private void clickMenus(Player p, int slot) {
        List<String> ids = menuIds();
        if (slot < 45 && slot < ids.size()) openMenu(p, ids.get(slot));
        else if (slot == 45) pl.menus.open(p, "main");
        else if (slot == 49) createMenu(p);
        else if (slot == 53) p.closeInventory();
    }

    private void createMenu(Player p) {
        ask(p, "Type an id for the new menu (letters, numbers, - or _).", s -> {
            String id = s.toLowerCase();
            if (!id.matches("[a-z0-9_-]{1,24}")) return "Invalid id. Use letters, numbers, - or _ (max 24).";
            if (cfg().contains("menus." + id)) return "A menu with that id already exists.";
            cfg().set("menus." + id + ".title", "&6&l" + id);
            cfg().set("menus." + id + ".size", 27);
            return null;
        }, () -> openMenus(p));
    }

    public void openMenu(Player p, String id) {
        ConfigurationSection m = cfg().getConfigurationSection("menus." + id);
        if (m == null) {
            openMenus(p);
            return;
        }
        int size = pl.menus.menuSize(id);
        Gui g = new Gui(Gui.Type.EDIT_MENU, id, null);
        Inventory inv = Bukkit.createInventory(g, size + 9, "§8Editing: " + id);
        g.inv = inv;

        for (int i = 0; i < size; i++)
            inv.setItem(i, btn(Material.GRAY_STAINED_GLASS_PANE, "§7Empty slot " + i, "§eClick to add an item here"));

        ConfigurationSection items = m.getConfigurationSection("items");
        if (items != null) {
            for (String key : items.getKeys(false)) {
                ConfigurationSection it = items.getConfigurationSection(key);
                if (it == null) continue;
                int slot = it.getInt("slot", -1);
                if (slot >= 0 && slot < size) inv.setItem(slot, pl.menus.icon(it, key, true));
            }
        }

        inv.setItem(size, btn(Material.ARROW, "§fBack"));
        inv.setItem(size + 2, btn(Material.NAME_TAG, "§eSet title", "§7Current: §r" + pl.col(m.getString("title", id))));
        inv.setItem(size + 4, btn(Material.HOPPER, "§eMenu size: §f" + size, "§7Left click: +1 row", "§7Right click: -1 row"));
        inv.setItem(size + 6, btn(Material.ENDER_EYE, "§bPreview"));
        inv.setItem(size + 8, btn(Material.TNT, "§cDelete menu",
                id.equals("main") ? "§7The main menu can't be deleted" : "§7Shift + click to delete"));
        p.openInventory(inv);
    }

    private void clickMenu(Player p, Gui g, int slot, ClickType click) {
        String id = g.menu;
        int size = pl.menus.menuSize(id);

        if (slot < size) {
            String key = itemAt(id, slot);
            if (key == null) key = createItem(id, slot);
            itemEd.open(p, id, key);
            return;
        }

        switch (slot - size) {
            case 0 -> openMenus(p);
            case 2 -> ask(p, "Type the new menu title (use & for colors).", s -> {
                cfg().set("menus." + id + ".title", s);
                return null;
            }, () -> openMenu(p, id));
            case 4 -> resize(p, id, size, click.isRightClick() ? -9 : 9);
            case 6 -> pl.menus.open(p, id);
            case 8 -> {
                if (id.equals("main")) {
                    p.sendMessage("§cThe main menu can't be deleted.");
                } else if (click.isShiftClick()) {
                    cfg().set("menus." + id, null);
                    save();
                    openMenus(p);
                } else {
                    p.sendMessage("§7Shift + click to delete this menu.");
                }
            }
            default -> { }
        }
    }

    private String createItem(String menu, int slot) {
        ConfigurationSection items = cfg().getConfigurationSection("menus." + menu + ".items");
        int n = 1;
        while (items != null && items.contains("item" + n)) n++;
        String key = "item" + n;
        String base = ip(menu, key);
        cfg().set(base + ".slot", slot);
        cfg().set(base + ".material", "STONE");
        cfg().set(base + ".name", "&fNew item");
        save();
        return key;
    }

    private void resize(Player p, String id, int size, int delta) {
        int ns = size + delta;
        if (ns < 9 || ns > 45) {
            p.sendMessage("§cMenu size must be between 9 and 45 slots.");
            openMenu(p, id);
            return;
        }
        ConfigurationSection items = cfg().getConfigurationSection("menus." + id + ".items");
        if (items != null) {
            for (String k : items.getKeys(false)) {
                if (items.getInt(k + ".slot", -1) >= ns) {
                    p.sendMessage("§cMove or delete the items in the removed row first.");
                    openMenu(p, id);
                    return;
                }
            }
        }
        cfg().set("menus." + id + ".size", ns);
        save();
        openMenu(p, id);
    }

    public void click(Player p, Gui g, int slot, ClickType click) {
        if (!pl.isAdmin(p)) {
            p.closeInventory();
            return;
        }
        switch (g.type) {
            case EDIT_MENUS -> clickMenus(p, slot);
            case EDIT_MENU -> clickMenu(p, g, slot, click);
            case EDIT_ITEM -> itemEd.click(p, g, slot, click);
            default -> { }
        }
    }
}
