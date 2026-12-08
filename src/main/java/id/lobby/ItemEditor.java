package id.lobby;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.Bukkit;

import java.util.ArrayList;
import java.util.List;

/** The "edit one button" screen of the editor. */
public class ItemEditor {

    private final LobbyCompass pl;
    private final Editor ed;

    public ItemEditor(LobbyCompass pl, Editor ed) {
        this.pl = pl;
        this.ed = ed;
    }

    public void open(Player p, String menu, String key) {
        ConfigurationSection it = ed.cfg().getConfigurationSection(ed.ip(menu, key));
        if (it == null) {
            ed.openMenu(p, menu);
            return;
        }
        Gui g = new Gui(Gui.Type.EDIT_ITEM, menu, key);
        Inventory inv = Bukkit.createInventory(g, 27, "§8Item: " + key);
        g.inv = inv;
        String now = "§7Now: §f" + pl.menus.describe(it);

        inv.setItem(4, pl.menus.icon(it, key, true));
        inv.setItem(10, ed.btn(Material.NAME_TAG, "§eName", "§7Current: §r" + pl.col(it.getString("name", key)), "", "§eClick to change"));
        inv.setItem(11, ed.btn(Material.ITEM_FRAME, "§eIcon", "§7Current: §f" + it.getString("material", "STONE"), "", "§eClick to change"));
        inv.setItem(12, ed.btn(Material.WRITABLE_BOOK, "§eLore", "§7Lines: §f" + it.getStringList("lore").size(), "",
                "§eLeft click: add a line", "§eRight click: clear all"));
        inv.setItem(13, ed.btn(Material.COMPASS, "§eSlot", "§7Current: §f" + it.getInt("slot", -1), "", "§eClick to change"));
        inv.setItem(14, ed.btn(Material.ENDER_PEARL, "§aTeleport to world", "§7Teleports players to a world.", "", now, "§eClick to set"));
        inv.setItem(15, ed.btn(Material.COMMAND_BLOCK, "§aRun command", "§7Left click: add a command",
                "§7Right click: clear commands", "§8Prefix with player: to run as the player", "", now));
        inv.setItem(16, ed.btn(Material.CHEST, "§aOpen submenu", "§7Opens another menu.", "", now, "§eClick to set"));
        inv.setItem(22, ed.btn(Material.ARROW, "§fBack"));
        inv.setItem(26, ed.btn(Material.TNT, "§cDelete item", "§7Shift + click to delete"));
        p.openInventory(inv);
    }

    public void click(Player p, Gui g, int slot, ClickType click) {
        String menu = g.menu;
        String key = g.item;
        String base = ed.ip(menu, key);
        Runnable back = () -> open(p, menu, key);

        switch (slot) {
            case 10 -> ed.ask(p, "Type the new item name (use & for colors).", s -> {
                ed.cfg().set(base + ".name", s);
                return null;
            }, back);

            case 11 -> ed.ask(p, "Type the item material, e.g. DIAMOND_SWORD.", s -> {
                Material m = Material.matchMaterial(s.trim().toUpperCase().replace(' ', '_'));
                if (m == null || m.isAir() || !m.isItem()) return "Unknown item: " + s;
                ed.cfg().set(base + ".material", m.name());
                return null;
            }, back);

            case 12 -> {
                if (click.isRightClick()) {
                    ed.cfg().set(base + ".lore", null);
                    ed.save();
                    open(p, menu, key);
                } else {
                    ed.ask(p, "Type a lore line to add (use & for colors).", s -> {
                        List<String> l = new ArrayList<>(ed.cfg().getStringList(base + ".lore"));
                        l.add(s);
                        ed.cfg().set(base + ".lore", l);
                        return null;
                    }, back);
                }
            }

            case 13 -> ed.ask(p, "Type the new slot number (0-" + (pl.menus.menuSize(menu) - 1) + ").", s -> {
                int n;
                try {
                    n = Integer.parseInt(s.trim());
                } catch (NumberFormatException ex) {
                    return "That's not a number.";
                }
                int max = pl.menus.menuSize(menu);
                if (n < 0 || n >= max) return "Slot must be between 0 and " + (max - 1) + ".";
                String other = ed.itemAt(menu, n);
                if (other != null && !other.equals(key)) return "That slot is already used by '" + other + "'.";
                ed.cfg().set(base + ".slot", n);
                return null;
            }, back);

            case 14 -> ed.ask(p, "Type the world name to teleport to (e.g. smp).", s -> {
                if (s.contains(" ")) return "World names can't contain spaces.";
                ed.cfg().set(base + ".world", s);
                ed.cfg().set(base + ".menu", null);
                ed.cfg().set(base + ".commands", null);
                return null;
            }, back);

            case 15 -> {
                if (click.isRightClick()) {
                    ed.cfg().set(base + ".commands", null);
                    ed.save();
                    open(p, menu, key);
                } else {
                    ed.ask(p, "Type the command to run (no slash). Prefix with player: to run it as the player.", s -> {
                        List<String> l = new ArrayList<>(ed.cfg().getStringList(base + ".commands"));
                        l.add(s.startsWith("/") ? s.substring(1) : s);
                        ed.cfg().set(base + ".commands", l);
                        ed.cfg().set(base + ".menu", null);
                        ed.cfg().set(base + ".world", null);
                        return null;
                    }, back);
                }
            }

            case 16 -> ed.ask(p, "Type the id of the menu to open.", s -> {
                String id = s.toLowerCase();
                if (ed.cfg().getConfigurationSection("menus." + id) == null) return "No menu with that id.";
                ed.cfg().set(base + ".menu", id);
                ed.cfg().set(base + ".world", null);
                ed.cfg().set(base + ".commands", null);
                return null;
            }, back);

            case 22 -> ed.openMenu(p, menu);

            case 26 -> {
                if (click.isShiftClick()) {
                    ed.cfg().set(base, null);
                    ed.save();
                    ed.openMenu(p, menu);
                } else {
                    p.sendMessage("§7Shift + click to delete this item.");
                }
            }

            default -> { }
        }
    }
}
