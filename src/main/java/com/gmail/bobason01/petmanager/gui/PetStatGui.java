package com.gmail.bobason01.petmanager.gui;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.model.PetData;
import com.gmail.bobason01.petmanager.manager.PetDefinitionManager.PetDefinition;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Arrays;

public class PetStatGui implements Listener {
    private final PetManager plugin;
    public static final String TITLE_PREFIX = "§8스탯 관리: ";

    public PetStatGui(PetManager plugin) {
        this.plugin = plugin;
    }

    public void open(Player player, PetData data) {
        Inventory inv = Bukkit.createInventory(null, 27, TITLE_PREFIX + data.getPetName());
        PetDefinition def = plugin.getPetDefinitionManager().getDefinition(data.getPetId());
        if (def == null) return;

        // 정보 아이콘 (슬롯 4)
        inv.setItem(4, createItem(Material.BOOK, "§e[ 스탯 포인트 ]",
                "§f남은 포인트: §a" + data.getAvailablePoints(),
                "§7레벨업을 통해 펫은 포인트를 획득합니다."));

        // 체력 버튼 (슬롯 11)
        inv.setItem(11, createItem(Material.APPLE, "§c[ 체력 강화 ]",
                "§7현재 투자: §e" + data.getStatHealth(),
                "§7포인트당 증가량: §c+" + def.perPointHealth,
                "", "§e좌클릭: 포인트 1 소모하여 투자"));

        // 공격력 버튼 (슬롯 13)
        inv.setItem(13, createItem(Material.IRON_SWORD, "§4[ 공격력 강화 ]",
                "§7현재 투자: §e" + data.getStatDamage(),
                "§7포인트당 증가량: §c+" + def.perPointDamage,
                "", "§e좌클릭: 포인트 1 소모하여 투자"));

        // 속도 버튼 (슬롯 15)
        inv.setItem(15, createItem(Material.FEATHER, "§b[ 이동속도 강화 ]",
                "§7현재 투자: §e" + data.getStatSpeed(),
                "§7포인트당 증가량: §c+" + def.perPointSpeed,
                "", "§e좌클릭: 포인트 1 소모하여 투자"));

        // 배경
        ItemStack filler = createItem(Material.GRAY_STAINED_GLASS_PANE, "§7");
        for (int i = 0; i < 27; i++) if (inv.getItem(i) == null) inv.setItem(i, filler);

        plugin.getPetController().setEditingPet(player, data);
        player.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!event.getView().getTitle().startsWith(TITLE_PREFIX)) return;
        event.setCancelled(true);
        if (event.getCurrentItem() == null || !event.isLeftClick()) return;

        Player player = (Player) event.getWhoClicked();
        PetData data = plugin.getPetController().getEditingPet(player);
        if (data == null) { player.closeInventory(); return; }

        if (data.getAvailablePoints() <= 0) {
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            player.sendMessage("§c남은 스탯 포인트가 없습니다.");
            return;
        }

        boolean updated = false;
        switch (event.getSlot()) {
            case 11: // HP
                data.setStatHealth(data.getStatHealth() + 1);
                updated = true;
                break;
            case 13: // Damage
                data.setStatDamage(data.getStatDamage() + 1);
                updated = true;
                break;
            case 15: // Speed
                data.setStatSpeed(data.getStatSpeed() + 1);
                updated = true;
                break;
        }

        if (updated) {
            data.setAvailablePoints(data.getAvailablePoints() - 1);
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
            plugin.getPetStorageManager().saveAllData();
            plugin.getPetController().updateStats(player, data);
            player.sendMessage("§a[스탯] §f" + event.getCurrentItem().getItemMeta().getDisplayName() + "에 투자했습니다.");
            open(player, data);
        }
    }

    private ItemStack createItem(Material m, String name, String... lore) {
        ItemStack i = new ItemStack(m);
        ItemMeta meta = i.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(Arrays.asList(lore));
        i.setItemMeta(meta);
        return i;
    }
}