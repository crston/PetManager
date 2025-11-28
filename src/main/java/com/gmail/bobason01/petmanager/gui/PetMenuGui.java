package com.gmail.bobason01.petmanager.gui;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.model.PetAiMode;
import com.gmail.bobason01.petmanager.model.PetData;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor; // ChatColor import 추가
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

public class PetMenuGui implements Listener {

    private final PetManager plugin;
    public static final String TITLE_PREFIX = ChatColor.DARK_GRAY + "펫 관리: "; // &7로 변경

    public PetMenuGui(PetManager plugin) {
        this.plugin = plugin;
    }

    public void open(Player player, PetData data) {
        Inventory inv = Bukkit.createInventory(null, 9, TITLE_PREFIX + data.getPetName());
        PetAiMode currentMode = data.getAiMode();

        // 1. AI 모드 버튼
        Material aiMat = switch (currentMode) {
            case AGGRESSIVE -> Material.IRON_SWORD;
            case DEFENSIVE -> Material.SHIELD;
            default -> Material.FEATHER;
        };
        inv.setItem(1, createItem(aiMat,
                "&d[ AI 설정 ]",
                "&7현재 모드: " + currentMode.getDisplayName(),
                "&e클릭하여 모드를 변경합니다."));

        // 2. 장비 장착 버튼
        inv.setItem(3, createItem(Material.DIAMOND_CHESTPLATE,
                "&b[ 장비 장착 ]",
                "&7펫의 스탯에 영향을 주는",
                "&7장비를 관리합니다.",
                "",
                "&e클릭하여 장비창 열기"));

        // 3. 펫 인벤토리 버튼 (저장 공간)
        inv.setItem(5, createItem(Material.CHEST,
                "&6[ 펫 가방 ]",
                "&7펫의 인벤토리 (저장 공간)를 엽니다."));

        // 4. 소환 해제 버튼
        inv.setItem(7, createItem(Material.RED_DYE,
                "&c[ 소환 해제 ]",
                "&7펫을 즉시 집으로 돌려보냅니다."));

        // 배경 채우기
        ItemStack filler = createItem(Material.GRAY_STAINED_GLASS_PANE, "&7");
        for (int i = 0; i < 9; i++) {
            if (inv.getItem(i) == null) inv.setItem(i, filler);
        }

        plugin.getPetController().setEditingPet(player, data);
        player.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        // [수정] ChatColor.stripColor를 사용해 §8을 제거하고 비교
        if (!ChatColor.stripColor(event.getView().getTitle()).startsWith(ChatColor.stripColor(TITLE_PREFIX))) return;
        event.setCancelled(true);

        if (event.getCurrentItem() == null) return;

        Player player = (Player) event.getWhoClicked();
        PetData data = plugin.getPetController().getEditingPet(player);

        if (data == null) {
            player.closeInventory();
            return;
        }

        // 사망 또는 탐험 중에는 메뉴를 열 수 없으므로, 클릭을 막고 닫아줘야 함.
        if (data.isDead() || data.isOnExpedition()) {
            player.sendMessage(ChatColor.translateAlternateColorCodes('&', "&c펫이 사망/탐험 중입니다. 잠시 기다려주세요."));
            player.closeInventory();
            return;
        }

        switch (event.getSlot()) {
            case 1: // AI 모드 변경
                PetAiMode nextMode = data.getAiMode().next();
                data.setAiMode(nextMode);

                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
                plugin.getLocaleManager().sendMessage(player, "ai-mode-changed", nextMode.getDisplayName());

                open(player, data);
                break;

            case 3: // 장비 창 (Stat/Equipment)
            case 5: // 펫 인벤토리 (Storage)
                new PetEquipmentGui(plugin).open(player, data);
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
                break;

            case 7: // 소환 해제
                plugin.getPetController().despawnPet(player);
                player.closeInventory();
                player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1f);
                break;
        }
    }

    private ItemStack createItem(Material m, String name, String... lore) {
        ItemStack i = new ItemStack(m);
        ItemMeta meta = i.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', name));
            // 로어에도 색상 코드 적용
            meta.setLore(Arrays.stream(lore).map(s -> ChatColor.translateAlternateColorCodes('&', s)).toList());
            i.setItemMeta(meta);
        }
        return i;
    }
}