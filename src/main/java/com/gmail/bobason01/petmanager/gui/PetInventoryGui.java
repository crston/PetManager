package com.gmail.bobason01.petmanager.gui;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.model.PetData;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

public class PetInventoryGui implements Listener {
    private final PetManager plugin;

    public PetInventoryGui(PetManager plugin) {
        this.plugin = plugin;
    }

    public void open(Player player, PetData data) {
        String rawTitle = plugin.getLocaleManager().getMessage(player.getLocale(), "menu-storage-name");
        String title = ChatColor.stripColor(rawTitle) + ": " + data.getPetName();

        GuiHolder holder = new GuiHolder(GuiHolder.Type.STORAGE, data);
        Inventory inv = Bukkit.createInventory(holder, PetData.BAG_SIZE, title);
        holder.setInventory(inv);

        ItemStack[] contents = data.getPageContent(1);
        for (int i = 0; i < Math.min(contents.length, PetData.BAG_SIZE); i++) {
            if (contents[i] != null) inv.setItem(i, contents[i]);
        }

        plugin.getPetController().setEditingPet(player, data);
        player.openInventory(inv);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!GuiHolder.isType(event.getInventory().getHolder(), GuiHolder.Type.STORAGE)) return;

        Player player = (Player) event.getPlayer();
        PetData data = plugin.getPetController().getEditingPet(player);
        if (data == null) return;

        ItemStack[] content = new ItemStack[PetData.BAG_SIZE];
        for (int i = 0; i < PetData.BAG_SIZE; i++) content[i] = event.getInventory().getItem(i);
        data.setPageContent(1, content);
        plugin.getPetStorageManager().saveUserData(player.getUniqueId());
        plugin.getPetController().clearEditingPet(player);
        player.playSound(player.getLocation(), Sound.BLOCK_CHEST_CLOSE, 1f, 1f);
    }
}
