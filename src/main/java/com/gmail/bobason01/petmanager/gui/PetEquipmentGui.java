package com.gmail.bobason01.petmanager.gui;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.manager.PetDefinitionManager.PetDefinition;
import com.gmail.bobason01.petmanager.model.PetData;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Map;

public class PetEquipmentGui implements Listener {
    private final PetManager plugin;
    public static final String TITLE_PREFIX = "§8장비: ";

    public PetEquipmentGui(PetManager plugin) {
        this.plugin = plugin;
    }

    public void open(Player player, PetData data) {
        Inventory inv = Bukkit.createInventory(null, 54, TITLE_PREFIX + data.getPetName());

        // 인벤토리 (0~44)
        ItemStack[] contents = data.getPageContent(1);
        for (int i = 0; i < contents.length; i++) {
            if (contents[i] != null) inv.setItem(i, contents[i]);
        }

        // 장비 및 배경 (45~53)
        for (int i = 45; i < 54; i++) {
            inv.setItem(i, createItem(Material.GRAY_STAINED_GLASS_PANE, "§7"));
        }

        PetDefinition def = plugin.getPetDefinitionManager().getDefinition(data.getPetId());
        Map<Integer, String> slotMap = plugin.getPetDefinitionManager().getSlotIdMap();

        for (Map.Entry<Integer, String> entry : slotMap.entrySet()) {
            int slot = entry.getKey();
            String id = entry.getValue();

            if (def.allowedSlots.contains(id)) {
                ItemStack equipped = data.getEquipment(slot);
                if (equipped != null) inv.setItem(slot, equipped);
                else inv.setItem(slot, createItem(Material.BARRIER, "§e" + id));
            } else {
                inv.setItem(slot, createItem(Material.RED_STAINED_GLASS_PANE, "§c장착 불가"));
            }
        }

        plugin.getPetController().setEditingPet(player, data);
        player.openInventory(inv);
    }

    // 클릭 이벤트 처리 추가 (아이템 빠짐 방지)
    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!event.getView().getTitle().startsWith(TITLE_PREFIX)) return;

        // 배경이나 장착 불가 슬롯 클릭 방지
        ItemStack current = event.getCurrentItem();
        if (current != null) {
            Material type = current.getType();
            if (type == Material.GRAY_STAINED_GLASS_PANE || type == Material.RED_STAINED_GLASS_PANE || type == Material.BARRIER) {
                event.setCancelled(true);
            }
        }

        // 예외 처리: 장비 슬롯에 올바르지 않은 아이템을 넣으려 할 때 등 추가 검증 가능
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getView().getTitle().startsWith(TITLE_PREFIX)) {
            Player player = (Player) event.getPlayer();
            PetData data = plugin.getPetController().getEditingPet(player);

            if (data != null) {
                Inventory inv = event.getInventory();

                // 인벤토리 저장 (0~44)
                ItemStack[] content = new ItemStack[45];
                for(int i=0; i<45; i++) content[i] = inv.getItem(i);
                data.setPageContent(1, content);

                // 장비 저장 (Config 슬롯)
                Map<Integer, String> slotMap = plugin.getPetDefinitionManager().getSlotIdMap();
                for (int slot : slotMap.keySet()) {
                    ItemStack item = inv.getItem(slot);
                    if (isValidEquipment(item)) {
                        data.setEquipment(slot, item);
                    } else {
                        data.setEquipment(slot, null);
                    }
                }
                plugin.getPetStorageManager().saveAllData();
                plugin.getPetController().updateStats(player, data);
            }
        }
    }

    private boolean isValidEquipment(ItemStack item) {
        if (item == null) return false;
        Material type = item.getType();
        return type != Material.GRAY_STAINED_GLASS_PANE && type != Material.BARRIER && type != Material.RED_STAINED_GLASS_PANE;
    }

    private ItemStack createItem(Material m, String name) {
        ItemStack i = new ItemStack(m);
        ItemMeta meta = i.getItemMeta();
        meta.setDisplayName(name);
        i.setItemMeta(meta);
        return i;
    }
}