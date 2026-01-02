package com.gmail.bobason01.petmanager.gui;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.manager.PetDefinitionManager.PetDefinition;
import com.gmail.bobason01.petmanager.model.PetData;
import io.lumine.mythic.lib.api.item.NBTItem;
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
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.Map;

public class PetEquipmentGui implements Listener {
    private final PetManager plugin;
    private static final String TITLE_KEY = "menu-equip-name";
    // 시스템 아이템임을 증명하는 고유 키 (NamespacedKey)
    private final NamespacedKey systemKey;

    public PetEquipmentGui(PetManager plugin) {
        this.plugin = plugin;
        this.systemKey = new NamespacedKey(plugin, "is_system_item");
    }

    public void open(Player player, PetData data) {
        String rawTitle = plugin.getLocaleManager().getMessage(player.getLocale(), TITLE_KEY);
        String title = ChatColor.stripColor(rawTitle) + ": " + data.getPetName();

        Inventory inv = Bukkit.createInventory(null, 27, "§f" + title);

        // 1. 전체 배경 깔기 (Dark Gray)
        ItemStack filler = createSystemItem(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 27; i++) {
            inv.setItem(i, filler);
        }

        PetDefinition def = plugin.getPetDefinitionManager().getDefinition(data.getPetId());
        Map<Integer, String> slotMap = plugin.getPetDefinitionManager().getSlotIdMap();
        String blockedName = plugin.getLocaleManager().getMessage(player.getLocale(), "gui-equip-blocked");

        // 2. 장착 가능 구역 처리
        for (Map.Entry<Integer, String> entry : slotMap.entrySet()) {
            int slot = entry.getKey();
            String id = entry.getValue();

            if (slot < 0 || slot >= 27) continue;

            if (def.allowedSlots.contains(id)) {
                ItemStack equipped = data.getEquipment(slot);
                if (equipped != null && equipped.getType() != Material.AIR) {
                    inv.setItem(slot, equipped);
                } else {
                    // 아이템이 없는 장착 가능 슬롯에 가이드(연회색 유리) 배치
                    inv.setItem(slot, createSystemItem(Material.LIGHT_GRAY_STAINED_GLASS_PANE, "§f" + id));
                }
            } else {
                // 장착 불가능 슬롯 (빨간색 유리)
                inv.setItem(slot, createSystemItem(Material.RED_STAINED_GLASS_PANE, blockedName));
            }
        }

        plugin.getPetController().setEditingPet(player, data);
        player.openInventory(inv);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        if (!isGui(event.getView().getTitle())) return;
        // GUI 상단 영역으로의 모든 드래그 차단
        for (int slot : event.getRawSlots()) {
            if (slot < 27) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        if (!isGui(event.getView().getTitle())) return;

        // 1. 기본적으로 상단 인벤토리의 모든 클릭은 DENY(거부) 처리 (1.21 필수)
        if (event.getRawSlot() < 27) {
            event.setCancelled(true);
            event.setResult(Event.Result.DENY);
        }

        // 2. Shift 클릭을 이용한 외부 아이템 유입/유출 원천 차단
        if (event.isShiftClick()) {
            event.setCancelled(true);
            return;
        }

        if (event.getClickedInventory() == null) return;

        // 3. 플레이어 인벤토리 클릭은 허용 (장비창 내부가 아님)
        if (event.getClickedInventory() != event.getView().getTopInventory()) {
            event.setCancelled(false);
            event.setResult(Event.Result.DEFAULT);
            return;
        }

        // 4. 장비창(상단) 인벤토리 로직
        Player player = (Player) event.getWhoClicked();
        int slot = event.getSlot();
        ItemStack current = event.getCurrentItem();
        ItemStack cursor = event.getCursor();

        // 시스템 유리판은 절대로 집어올 수 없음
        if (isSystemItem(current) && (cursor == null || cursor.getType() == Material.AIR)) {
            return;
        }

        String slotId = plugin.getPetDefinitionManager().getSlotIdMap().get(slot);
        if (slotId == null) return;

        PetData data = plugin.getPetController().getEditingPet(player);
        if (data == null) return;
        PetDefinition def = plugin.getPetDefinitionManager().getDefinition(data.getPetId());
        if (def == null || !def.allowedSlots.contains(slotId)) return;

        // 장착 시도
        if (cursor != null && cursor.getType() != Material.AIR) {
            if (isValidMMOItem(slotId, cursor)) {
                // [1.21 핵심] 가이드 유리판 위에 놓는 경우 직접 교체하여 유리판 탈취 방지
                if (isSystemItem(current)) {
                    event.getClickedInventory().setItem(slot, cursor.clone());
                    player.setItemOnCursor(new ItemStack(Material.AIR));
                    player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_GENERIC, 1f, 1f);
                } else {
                    event.setCancelled(false);
                    event.setResult(Event.Result.DEFAULT);
                }
            } else {
                plugin.getLocaleManager().sendMessage(player, "equip-invalid-type");
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 1f);
            }
        } else {
            // 빼기 시도 (유리판이 아닌 진짜 아이템일 때만)
            if (!isSystemItem(current)) {
                event.setCancelled(false);
                event.setResult(Event.Result.DEFAULT);

                // 아이템을 뺀 자리에 1틱 뒤 가이드 재생성
                Bukkit.getScheduler().runTask(plugin, () -> {
                    ItemStack after = event.getInventory().getItem(slot);
                    if (after == null || after.getType() == Material.AIR) {
                        event.getInventory().setItem(slot, createSystemItem(Material.LIGHT_GRAY_STAINED_GLASS_PANE, "§f" + slotId));
                    }
                });
            }
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!isGui(event.getView().getTitle())) return;

        Player player = (Player) event.getPlayer();
        PetData data = plugin.getPetController().getEditingPet(player);

        if (data != null) {
            Inventory inv = event.getInventory();
            Map<Integer, String> slotMap = plugin.getPetDefinitionManager().getSlotIdMap();

            for (Map.Entry<Integer, String> entry : slotMap.entrySet()) {
                int slot = entry.getKey();
                if (slot < 0 || slot >= 27) continue;

                ItemStack item = inv.getItem(slot);
                // 시스템 아이템(유리판)은 절대로 데이터에 저장하지 않음
                if (item != null && item.getType() != Material.AIR && !isSystemItem(item)) {
                    data.setEquipment(slot, item);
                } else {
                    data.setEquipment(slot, null);
                }
            }
            plugin.getPetStorageManager().saveAllData();
            plugin.getPetController().updateStats(player, data);
        }
    }

    // 시스템 아이템 태그 확인
    private boolean isSystemItem(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(systemKey, PersistentDataType.BYTE);
    }

    // 시스템 아이템 생성 (PDC 태그 포함)
    private ItemStack createSystemItem(Material m, String name) {
        ItemStack i = new ItemStack(m);
        ItemMeta meta = i.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            meta.getPersistentDataContainer().set(systemKey, PersistentDataType.BYTE, (byte) 1);
            i.setItemMeta(meta);
        }
        return i;
    }

    private boolean isGui(String title) {
        String guiTitleKeyEn = plugin.getLocaleManager().getMessage("en_us", TITLE_KEY);
        String guiTitleKeyKo = plugin.getLocaleManager().getMessage("ko_kr", TITLE_KEY);
        String stripped = ChatColor.stripColor(title);
        return stripped.contains(ChatColor.stripColor(guiTitleKeyEn)) || stripped.contains(ChatColor.stripColor(guiTitleKeyKo));
    }

    private boolean isValidMMOItem(String slotId, ItemStack item) {
        NBTItem nbt = NBTItem.get(item);
        return nbt.hasType() && plugin.getPetDefinitionManager().isTypeAllowed(slotId, nbt.getType().toUpperCase());
    }
}