package id.lobby;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public class Gui implements InventoryHolder {

    public enum Type { PLAY, EDIT_MENUS, EDIT_MENU, EDIT_ITEM }

    public final Type type;
    public final String menu;
    public final String item;
    public Inventory inv;

    public Gui(Type type, String menu, String item) {
        this.type = type;
        this.menu = menu;
        this.item = item;
    }

    @Override
    public Inventory getInventory() {
        return inv;
    }
}
