package com.gmail.bobason01.petmanager.gui;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.model.PetAiMode;
import com.gmail.bobason01.petmanager.model.PetData;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

public class PetMenuGui implements Listener {

    private final PetManager plugin;
    private final NamespacedKey systemItemKey;

    public PetMenuGui(PetManager plugin) {
        this.plugin = plugin;
        this.systemItemKey = new NamespacedKey(plugin, "is_system_item");
    }

    public void open(Player player, PetData data) {
        String rawTitle = plugin.getLocaleManager().getMessage(player.getLocale(), "gui-title-menu");
        String title = ChatColor.stripColor(rawTitle).replace("{0}", data.getPetName());

        GuiHolder holder = new GuiHolder(GuiHolder.Type.MENU, data);
        Inventory inv = Bukkit.createInventory(holder, 9, "§f" + title);
        holder.setInventory(inv);

        PetAiMode currentMode = data.getAiMode();
        String modeName = plugin.getLocaleManager().getMessage(player.getLocale(), currentMode.getNameKey());
        String modeDesc = plugin.getLocaleManager().getMessage(player.getLocale(), currentMode.getDescKey());

        inv.setItem(1, createItem(player, getAiIcon(currentMode), "menu-ai-name", "menu-ai-lore", modeName, modeDesc));
        inv.setItem(3, createItem(player, Material.DIAMOND_CHESTPLATE, "menu-equip-name", "menu-equip-lore"));
        inv.setItem(5, createItem(player, Material.CHEST, "menu-storage-name", "menu-storage-lore"));
        inv.setItem(7, createItem(player, Material.RED_DYE, "menu-despawn-name", "menu-despawn-lore"));

        ItemStack filler = createSystemFiller();
        for (int i = 0; i < 9; i++) {
            if (inv.getItem(i) == null) inv.setItem(i, filler);
        }

        plugin.getPetController().setEditingPet(player, data);
        player.openInventory(inv);
    }

    private Material getAiIcon(PetAiMode mode) {
        return mode == PetAiMode.AGGRESSIVE ? Material.IRON_SWORD : Material.SHIELD;
    }

    private ItemStack createItem(Player p, Material mat, String nameKey, String loreKey, String... args) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(systemItemKey, PersistentDataType.BYTE, (byte) 1);
            meta.setDisplayName(plugin.getLocaleManager().getMessage(p.getLocale(), nameKey));
            List<String> rawLore = plugin.getLocaleManager().getMessageList(p.getLocale(), loreKey);
            List<String> finalLore = new ArrayList<>();
            for (String line : rawLore) {
                String processed = line;
                for (int i = 0; i < args.length; i++) processed = processed.replace("{" + i + "}", args[i]);
                finalLore.add(processed);
            }
            meta.setLore(finalLore);
            item.setItemMeta(meta);
        }
        return item;
    }

    private ItemStack createSystemFiller() {
        ItemStack filler = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = filler.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(systemItemKey, PersistentDataType.BYTE, (byte) 1);
            meta.setDisplayName(" ");
            filler.setItemMeta(meta);
        }
        return filler;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        if (GuiHolder.isType(event.getInventory().getHolder(), GuiHolder.Type.MENU)) {
            event.setCancelled(true);
            event.setResult(Event.Result.DENY);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        if (!GuiHolder.isType(event.getView().getTopInventory().getHolder(), GuiHolder.Type.MENU)) return;
        event.setCancelled(true);
        event.setResult(Event.Result.DENY);
        if (event.getClickedInventory() == null || event.getClickedInventory() != event.getView().getTopInventory()) return;

        ItemStack current = event.getCurrentItem();
        if (current == null || current.getType() == Material.AIR) return;
        if (!current.hasItemMeta() || !current.getItemMeta().getPersistentDataContainer().has(systemItemKey, PersistentDataType.BYTE)) {
            return;
        }

        Player player = (Player) event.getWhoClicked();
        PetData data = plugin.getPetController().getEditingPet(player);
        if (data == null) {
            player.closeInventory();
            return;
        }

        Runnable nextTask = null;
        switch (event.getSlot()) {
            case 1 -> {
                PetAiMode nextMode = data.getAiMode().next();
                data.setAiMode(nextMode);
                plugin.getPetStorageManager().markDirty(player.getUniqueId());
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
                String modeName = plugin.getLocaleManager().getMessage(player.getLocale(), nextMode.getNameKey());
                plugin.getLocaleManager().sendMessage(player, "ai-mode-changed", modeName);
                nextTask = () -> open(player, data);
            }
            case 3 -> {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
                nextTask = () -> new PetEquipmentGui(plugin).open(player, data);
            }
            case 5 -> {
                player.playSound(player.getLocation(), Sound.BLOCK_CHEST_OPEN, 1f, 1f);
                nextTask = () -> new PetInventoryGui(plugin).open(player, data);
            }
            case 7 -> {
                plugin.getPetController().despawnPet(player);
                player.closeInventory();
                player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1f);
            }
        }
        if (nextTask != null) Bukkit.getScheduler().runTask(plugin, nextTask);
    }
}
