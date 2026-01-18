package com.gmail.bobason01.petmanager.gui;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.manager.PetDefinitionManager.PetDefinition;
import com.gmail.bobason01.petmanager.model.PetData;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

public class PetStatGui implements Listener {
    private final PetManager plugin;

    public PetStatGui(PetManager plugin) {
        this.plugin = plugin;
    }

    public void open(Player player, PetData data) {
        String title = plugin.getLocaleManager().getMessage(player.getLocale(), "gui-title-stat").replace("{0}", data.getPetName());
        Inventory inv = Bukkit.createInventory(null, 27, title);

        PetDefinition def = plugin.getPetDefinitionManager().getDefinition(data.getPetId());
        if (def == null) return;

        // [수정] 최종 스탯 계산 (소수점 포맷팅)
        double finalHealth = plugin.getPetController().getFinalStat(data, "HEALTH");
        double finalDamage = plugin.getPetController().getFinalStat(data, "DAMAGE");
        double finalSpeed = plugin.getPetController().getFinalStat(data, "SPEED");

        String strHealth = String.format("%.1f", finalHealth);
        String strDamage = String.format("%.1f", finalDamage);
        String strSpeed = String.format("%.2f", finalSpeed);

        // 중앙: 남은 포인트
        inv.setItem(4, createItem(player, Material.BOOK, "stat-points-name", "stat-points-lore",
                String.valueOf(data.getAvailablePoints())));

        // [수정] 인자 순서: {0}=투자포인트, {1}=포인트당증가량, {2}=최종합계
        inv.setItem(11, createItem(player, Material.APPLE, "stat-health-name", "stat-health-lore",
                String.valueOf(data.getStatHealth()),
                String.valueOf(def.perPointHealth),
                strHealth));

        inv.setItem(13, createItem(player, Material.IRON_SWORD, "stat-damage-name", "stat-damage-lore",
                String.valueOf(data.getStatDamage()),
                String.valueOf(def.perPointDamage),
                strDamage));

        inv.setItem(15, createItem(player, Material.FEATHER, "stat-speed-name", "stat-speed-lore",
                String.valueOf(data.getStatSpeed()),
                String.valueOf(def.perPointSpeed),
                strSpeed));

        // 배경 채우기
        ItemStack filler = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = filler.getItemMeta();
        meta.setDisplayName("§7");
        filler.setItemMeta(meta);
        for (int i = 0; i < 27; i++) if (inv.getItem(i) == null) inv.setItem(i, filler);

        plugin.getPetController().setEditingPet(player, data);
        player.openInventory(inv);
    }

    private ItemStack createItem(Player p, Material mat, String nameKey, String loreKey, String... args) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(plugin.getLocaleManager().getMessage(p.getLocale(), nameKey));
            List<String> rawLore = plugin.getLocaleManager().getMessageList(p.getLocale(), loreKey);
            List<String> finalLore = new ArrayList<>();
            for (String line : rawLore) {
                String processed = line;
                for (int i = 0; i < args.length; i++) {
                    processed = processed.replace("{" + i + "}", args[i]);
                }
                finalLore.add(processed);
            }
            meta.setLore(finalLore);
            item.setItemMeta(meta);
        }
        return item;
    }

    // 드래그 금지
    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (ChatColor.stripColor(event.getView().getTitle()).startsWith(ChatColor.stripColor(plugin.getLocaleManager().getMessage("ko_kr", "gui-title-stat").split(":")[0]))) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!ChatColor.stripColor(event.getView().getTitle()).startsWith(ChatColor.stripColor(plugin.getLocaleManager().getMessage("ko_kr", "gui-title-stat").split(":")[0]))) return;

        event.setCancelled(true);
        if (event.getCurrentItem() == null || !event.isLeftClick()) return;
        if (event.getClickedInventory() != event.getView().getTopInventory()) return; // 상단 인벤토리만 처리

        Player player = (Player) event.getWhoClicked();
        PetData data = plugin.getPetController().getEditingPet(player);
        if (data == null) { player.closeInventory(); return; }

        if (data.getAvailablePoints() <= 0) {
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            plugin.getLocaleManager().sendMessage(player, "stat-no-points");
            return;
        }

        boolean updated = false;
        switch (event.getSlot()) {
            case 11:
                data.setStatHealth(data.getStatHealth() + 1);
                updated = true;
                break;
            case 13:
                data.setStatDamage(data.getStatDamage() + 1);
                updated = true;
                break;
            case 15:
                data.setStatSpeed(data.getStatSpeed() + 1);
                updated = true;
                break;
        }

        if (updated) {
            data.setAvailablePoints(data.getAvailablePoints() - 1);
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
            plugin.getPetStorageManager().saveAllData();
            plugin.getPetController().updateStats(player, data);
            plugin.getLocaleManager().sendMessage(player, "stat-upgraded", event.getCurrentItem().getItemMeta().getDisplayName());
            open(player, data);
        }
    }
}