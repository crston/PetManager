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
    // 가방 타이틀 접두사 (식별용)
    private static final String TITLE_KEY = "menu-storage-name";

    public PetInventoryGui(PetManager plugin) {
        this.plugin = plugin;
    }

    public void open(Player player, PetData data) {
        // 타이틀: "펫 가방: 펫이름"
        String rawTitle = plugin.getLocaleManager().getMessage(player.getLocale(), TITLE_KEY);
        String title = ChatColor.stripColor(rawTitle) + ": " + data.getPetName();

        // 54칸 인벤토리 생성
        Inventory inv = Bukkit.createInventory(null, 54, title);

        // 1페이지 내용 불러오기
        ItemStack[] contents = data.getPageContent(1);
        for (int i = 0; i < contents.length; i++) {
            if (i >= 54) break;
            if (contents[i] != null) inv.setItem(i, contents[i]);
        }

        plugin.getPetController().setEditingPet(player, data);
        player.openInventory(inv);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        String guiTitleKey = plugin.getLocaleManager().getMessage("ko_kr", TITLE_KEY);

        // 타이틀이 "펫 가방"으로 시작하는지 확인
        if (ChatColor.stripColor(event.getView().getTitle()).startsWith(ChatColor.stripColor(guiTitleKey))) {
            Player player = (Player) event.getPlayer();
            PetData data = plugin.getPetController().getEditingPet(player);

            if (data != null) {
                Inventory inv = event.getInventory();

                // 54칸 전체 저장
                ItemStack[] content = new ItemStack[54];
                for(int i=0; i<54; i++) {
                    content[i] = inv.getItem(i);
                }

                // 데이터 업데이트 및 파일 저장
                data.setPageContent(1, content);
                plugin.getPetStorageManager().saveAllData();
                player.playSound(player.getLocation(), Sound.BLOCK_CHEST_CLOSE, 1f, 1f);
            }
        }
    }
}