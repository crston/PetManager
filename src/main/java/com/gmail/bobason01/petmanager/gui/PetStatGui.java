package com.gmail.bobason01.petmanager.gui;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.manager.PetDefinitionManager.PetDefinition;
import com.gmail.bobason01.petmanager.model.PetData;
import org.bukkit.Bukkit;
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

public class PetStatGui implements Listener {
    private static final int BACK_SLOT = 22;

    private final PetManager plugin;
    private final NamespacedKey systemItemKey;

    public PetStatGui(PetManager plugin) {
        this.plugin = plugin;
        this.systemItemKey = new NamespacedKey(plugin, "is_system_item");
    }

    public void open(Player player, PetData data) {
        String title = plugin.getLocaleManager().getMessage(player.getLocale(), "gui-title-stat")
                .replace("{0}", data.getPetName());
        GuiHolder holder = new GuiHolder(GuiHolder.Type.STAT, data);
        Inventory inv = Bukkit.createInventory(holder, 27, title);
        holder.setInventory(inv);

        PetDefinition def = plugin.getPetDefinitionManager().getDefinition(data.getPetId());
        if (def == null) return;

        double finalHealth = plugin.getPetController().getFinalStat(data, "HEALTH");
        double finalDamage = plugin.getPetController().getFinalStat(data, "DAMAGE");
        double finalSpeed = plugin.getPetController().getFinalStat(data, "SPEED");

        inv.setItem(4, createItem(player, Material.BOOK, "stat-points-name", "stat-points-lore",
                String.valueOf(data.getAvailablePoints())));
        inv.setItem(11, createItem(player, Material.APPLE, "stat-health-name", "stat-health-lore",
                String.valueOf(data.getStatHealth()), String.valueOf(def.perPointHealth),
                String.format("%.1f", finalHealth)));
        inv.setItem(13, createItem(player, Material.IRON_SWORD, "stat-damage-name", "stat-damage-lore",
                String.valueOf(data.getStatDamage()), String.valueOf(def.perPointDamage),
                String.format("%.1f", finalDamage)));
        inv.setItem(15, createItem(player, Material.FEATHER, "stat-speed-name", "stat-speed-lore",
                String.valueOf(data.getStatSpeed()), String.valueOf(def.perPointSpeed),
                String.format("%.2f", finalSpeed)));
        inv.setItem(BACK_SLOT, createBackItem(player));

        ItemStack filler = createFiller();
        for (int i = 0; i < 27; i++) if (inv.getItem(i) == null) inv.setItem(i, filler);

        plugin.getPetController().setEditingPet(player, data);
        player.openInventory(inv);
    }

    private ItemStack createBackItem(Player p) {
        ItemStack item = new ItemStack(Material.ARROW);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(systemItemKey, PersistentDataType.BYTE, (byte) 1);
            meta.setDisplayName(plugin.getLocaleManager().getMessage(p.getLocale(), "gui-back"));
            item.setItemMeta(meta);
        }
        return item;
    }

    private ItemStack createFiller() {
        ItemStack filler = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = filler.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(systemItemKey, PersistentDataType.BYTE, (byte) 1);
            meta.setDisplayName(" ");
            filler.setItemMeta(meta);
        }
        return filler;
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

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (GuiHolder.isType(event.getInventory().getHolder(), GuiHolder.Type.STAT)) {
            event.setCancelled(true);
            event.setResult(Event.Result.DENY);
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!GuiHolder.isType(event.getView().getTopInventory().getHolder(), GuiHolder.Type.STAT)) return;
        event.setCancelled(true);
        event.setResult(Event.Result.DENY);
        if (event.getCurrentItem() == null || !event.isLeftClick()) return;
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;

        Player player = (Player) event.getWhoClicked();
        GuiHolder holder = GuiHolder.from(event.getView().getTopInventory().getHolder());
        PetData data = holder != null ? holder.getPetData() : plugin.getPetController().getEditingPet(player);
        if (data == null) {
            player.closeInventory();
            return;
        }

        if (event.getSlot() == BACK_SLOT) {
            Bukkit.getScheduler().runTask(plugin, () -> new PetMenuGui(plugin).open(player, data));
            return;
        }

        PetDefinition def = plugin.getPetDefinitionManager().getDefinition(data.getPetId());
        if (def == null) return;

        if (data.getAvailablePoints() <= 0) {
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            plugin.getLocaleManager().sendMessage(player, "stat-no-points");
            return;
        }

        boolean updated = false;
        switch (event.getSlot()) {
            case 11 -> {
                if (def.maxPointsHealth < 0 || data.getStatHealth() < def.maxPointsHealth) {
                    data.setStatHealth(data.getStatHealth() + 1);
                    updated = true;
                }
            }
            case 13 -> {
                if (def.maxPointsDamage < 0 || data.getStatDamage() < def.maxPointsDamage) {
                    data.setStatDamage(data.getStatDamage() + 1);
                    updated = true;
                }
            }
            case 15 -> {
                if (def.maxPointsSpeed < 0 || data.getStatSpeed() < def.maxPointsSpeed) {
                    data.setStatSpeed(data.getStatSpeed() + 1);
                    updated = true;
                }
            }
        }

        if (updated) {
            data.setAvailablePoints(data.getAvailablePoints() - 1);
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
            plugin.getPetStorageManager().saveUserData(player.getUniqueId());
            plugin.getPetController().updateStats(player, data);
            plugin.getLocaleManager().sendMessage(player, "stat-upgraded",
                    event.getCurrentItem().getItemMeta().getDisplayName());
            open(player, data);
        } else {
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
        }
    }
}
