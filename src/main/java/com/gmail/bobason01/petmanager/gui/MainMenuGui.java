package com.gmail.bobason01.petmanager.gui;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.manager.PetDefinitionManager.PetDefinition;
import com.gmail.bobason01.petmanager.model.PetData;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class MainMenuGui implements Listener {

    private final PetManager plugin;
    public static final String TITLE = "§8마이 펫 목록"; // §8 (Dark Gray) 사용

    public MainMenuGui(PetManager plugin) {
        this.plugin = plugin;
    }

    // [추가] PetCommand에서 호출될 때 사용
    public static void openMenu(Player player) {
        new MainMenuGui(PetManager.getInstance()).open(player);
    }

    public void open(Player player) {
        List<PetData> pets = plugin.getPetStorageManager().getPets(player.getUniqueId());
        int size = plugin.getConfig().getInt("gui.main.size", 27);
        Inventory inv = Bukkit.createInventory(null, size, TITLE);

        for (int i = 0; i < pets.size(); i++) {
            if (i >= size) break;
            PetData pet = pets.get(i);
            PetDefinition def = plugin.getPetDefinitionManager().getDefinition(pet.getPetId());
            if (def == null) continue;

            // 아이콘 설정 (CustomModelData 포함)
            ItemStack item = new ItemStack(def.iconMaterial != null ? def.iconMaterial : Material.PAPER);
            ItemMeta meta = item.getItemMeta();

            // 이름과 CustomModelData 설정
            meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', "&a" + pet.getPetName()));
            if (def.iconCustomModelData > 0) {
                meta.setCustomModelData(def.iconCustomModelData);
            }

            List<String> lore = new ArrayList<>();

            // [추가] 설정된 아이콘 로어 추가
            if (def.iconLore != null && !def.iconLore.isEmpty()) {
                // 로어에 & 색상 코드 적용
                lore.addAll(def.iconLore.stream().map(s -> ChatColor.translateAlternateColorCodes('&', s)).collect(Collectors.toList()));
                lore.add("");
            }

            lore.add(ChatColor.translateAlternateColorCodes('&', "&7Lv.&e" + pet.getLevel() + " &7(Exp: " + (int)pet.getCurrentExp() + ")"));

            // 스탯 포인트 잔여량 표시
            if (pet.getAvailablePoints() > 0) {
                lore.add(ChatColor.translateAlternateColorCodes('&', "&6[!] 남은 스탯 포인트: &a" + pet.getAvailablePoints()));
            }

            lore.add("");
            lore.add(ChatColor.translateAlternateColorCodes('&', "&6[상태]: " + getStatusString(pet)));
            lore.add(ChatColor.translateAlternateColorCodes('&', "&b[AI 모드]: &f" + pet.getAiMode().getDisplayName()));
            lore.add("");

            // 상태별 클릭 안내
            if (pet.isOnExpedition()) {
                long left = pet.getExpeditionEndTime() - System.currentTimeMillis();
                if (left <= 0) {
                    lore.add(ChatColor.translateAlternateColorCodes('&', "&6[!] 탐험 완료 (&e우클릭 수령)"));
                } else {
                    lore.add(ChatColor.translateAlternateColorCodes('&', "&7탐험 중 (" + (left/60000) + "분 남음)"));
                    lore.add(ChatColor.translateAlternateColorCodes('&', "&c[우클릭] &f탐험 취소 (보상 없음)"));
                }
            } else if (pet.isDead()) {
                long left = pet.getDeathTime() - System.currentTimeMillis() / 1000;
                lore.add(ChatColor.translateAlternateColorCodes('&', "&c☠ 사망함 (부활 대기: " + Math.max(0, left) + "초)"));
            } else if (pet.isSpawned()) {
                lore.add(ChatColor.translateAlternateColorCodes('&', "&e[좌클릭] &f소환 해제"));
            } else {
                lore.add(ChatColor.translateAlternateColorCodes('&', "&e[좌클릭] &f소환"));
            }

            if (!pet.isOnExpedition()) {
                lore.add(ChatColor.translateAlternateColorCodes('&', "&e[우클릭] &f탐험 보내기"));
            }

            // 메뉴 및 스탯 버튼 안내
            lore.add("");
            lore.add(ChatColor.translateAlternateColorCodes('&', "&6[Shift+좌클릭] &f스탯 관리"));
            lore.add(ChatColor.translateAlternateColorCodes('&', "&d[Shift+우클릭] &f관리 메뉴"));


            meta.setLore(lore);
            item.setItemMeta(meta);
            inv.setItem(i, item);
        }
        player.openInventory(inv);
    }

    private String getStatusString(PetData pet) {
        if (pet.isOnExpedition()) return "§e탐험중";
        if (pet.isDead()) return "§c사망";
        if (pet.isSpawned()) return "§a소환됨";
        return "§7대기중";
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!event.getView().getTitle().equals(TITLE)) return;
        event.setCancelled(true);
        if (event.getCurrentItem() == null) return;

        Player player = (Player) event.getWhoClicked();
        int slot = event.getSlot();
        List<PetData> pets = plugin.getPetStorageManager().getPets(player.getUniqueId());

        if (slot >= 0 && slot < pets.size()) {
            PetData pet = pets.get(slot);

            // Shift 키 조합
            if (event.isShiftClick()) {
                if (pet.isDead() || pet.isOnExpedition()) return;

                // 1. Shift + Left Click: 스탯 관리 GUI 열기
                if (event.isLeftClick()) {
                    new PetStatGui(plugin).open(player, pet);
                }
                // 2. Shift + Right Click: 관리 메뉴 열기 (AI, Equip, Despawn)
                else if (event.isRightClick()) {
                    new PetMenuGui(plugin).open(player, pet);
                }
            }
            // 일반 클릭
            else {
                // 좌클릭: 소환/해제
                if (event.isLeftClick()) {
                    if (pet.isOnExpedition() || pet.isDead()) return;
                    if (pet.isSpawned()) plugin.getPetController().despawnPet(player);
                    else plugin.getPetController().spawnPet(player, pet);
                    player.closeInventory();
                }
                // 우클릭: 탐험/보상
                else if (event.isRightClick()) {
                    if (pet.isOnExpedition()) {
                        long left = pet.getExpeditionEndTime() - System.currentTimeMillis();
                        if (left > 0) {
                            plugin.getExpeditionManager().cancelExpedition(player, pet);
                        } else {
                            plugin.getExpeditionManager().claimReward(player, pet);
                        }
                        open(player);
                    } else if (!pet.isDead()) {
                        plugin.getExpeditionManager().sendExpedition(player, pet);
                        player.closeInventory();
                    }
                }
            }
        }
    }
}