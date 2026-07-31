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

import java.util.HashMap;
import java.util.Map;

public class PetEquipmentGui implements Listener {
    private final PetManager plugin;
    private final NamespacedKey systemKey;
    private static final int INFO_SLOT = 13;

    public PetEquipmentGui(PetManager plugin) {
        this.plugin = plugin;
        this.systemKey = new NamespacedKey(plugin, "is_system_item");
    }

    public void open(Player player, PetData data) {
        String rawTitle = plugin.getLocaleManager().getMessage(player.getLocale(), "menu-equip-name");
        String glyph = plugin.getConfig().getString("system.equipment-gui-glyph", "");
        String title = (glyph == null ? "" : glyph) + ChatColor.stripColor(rawTitle) + ": " + data.getPetName();

        GuiHolder holder = new GuiHolder(GuiHolder.Type.EQUIPMENT, data);
        Inventory inv = Bukkit.createInventory(holder, 27, "§f" + title);
        holder.setInventory(inv);

        PetDefinition def = plugin.getPetDefinitionManager().getDefinition(data.getPetId());
        Map<Integer, String> slotMap = plugin.getPetDefinitionManager().getSlotIdMap();

        // Info center (pet name)
        inv.setItem(INFO_SLOT, createSystemItem(Material.NAME_TAG, "§a" + data.getPetName(),
                plugin.getLocaleManager().getMessage(player.getLocale(), "gui-lore-level")
                        .replace("{0}", String.valueOf(data.getLevel()))
                        .replace("{1}", String.valueOf((int) data.getCurrentExp()))));

        for (Map.Entry<Integer, String> entry : slotMap.entrySet()) {
            int slot = entry.getKey();
            String id = entry.getValue();
            if (slot < 0 || slot >= 27 || slot == INFO_SLOT) continue;

            boolean allowed = def != null && plugin.getPetDefinitionManager().isSlotAllowed(def, id);
            if (!allowed) {
                inv.setItem(slot, createSystemItem(Material.BARRIER,
                        plugin.getLocaleManager().getMessage(player.getLocale(), "gui-equip-blocked")));
                continue;
            }

            ItemStack equipped = data.getEquipment(id);
            if (equipped != null && equipped.getType() != Material.AIR) {
                inv.setItem(slot, equipped.clone());
            } else if (glyph == null || glyph.isEmpty()) {
                // No Nexo glyph: show labeled panes. With glyph, leave empty so RP background shows.
                inv.setItem(slot, createGuidePane(id));
            }
        }

        plugin.getPetController().setEditingPet(player, data);
        player.openInventory(inv);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        if (!GuiHolder.isType(event.getInventory().getHolder(), GuiHolder.Type.EQUIPMENT)) return;
        for (int slot : event.getRawSlots()) {
            if (slot < 27) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        if (!GuiHolder.isType(event.getView().getTopInventory().getHolder(), GuiHolder.Type.EQUIPMENT)) return;

        if (event.getRawSlot() < 27) {
            event.setCancelled(true);
            event.setResult(Event.Result.DENY);
        }
        if (event.isShiftClick()) {
            event.setCancelled(true);
            return;
        }
        if (event.getClickedInventory() == null) return;
        if (event.getClickedInventory() != event.getView().getTopInventory()) {
            event.setCancelled(false);
            event.setResult(Event.Result.DEFAULT);
            return;
        }

        Player player = (Player) event.getWhoClicked();
        int slot = event.getSlot();
        if (slot == INFO_SLOT) return;

        ItemStack current = event.getCurrentItem();
        ItemStack cursor = event.getCursor();

        if (isSystemItem(current) && (cursor == null || cursor.getType() == Material.AIR)) return;

        String slotId = plugin.getPetDefinitionManager().getSlotIdMap().get(slot);
        if (slotId == null) return;

        PetData data = plugin.getPetController().getEditingPet(player);
        if (data == null) return;
        PetDefinition def = plugin.getPetDefinitionManager().getDefinition(data.getPetId());
        if (!plugin.getPetDefinitionManager().isSlotAllowed(def, slotId)) return;

        if (cursor != null && cursor.getType() != Material.AIR) {
            if (!isValidMMOItem(slotId, cursor)) {
                plugin.getLocaleManager().sendMessage(player, "equip-invalid-type");
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 1f);
            } else if (!meetsPetLevelRequirement(data, cursor)) {
                int req = getRequiredItemLevel(cursor);
                plugin.getLocaleManager().sendMessage(player, "equip-level-required",
                        String.valueOf(req), String.valueOf(data.getLevel()));
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 1f);
            } else if (isSystemItem(current)) {
                event.getClickedInventory().setItem(slot, cursor.clone());
                player.setItemOnCursor(new ItemStack(Material.AIR));
                player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_GENERIC, 1f, 1f);
            } else {
                event.setCancelled(false);
                event.setResult(Event.Result.DEFAULT);
            }
        } else if (!isSystemItem(current)) {
            event.setCancelled(false);
            event.setResult(Event.Result.DEFAULT);
            String glyphCfg = plugin.getConfig().getString("system.equipment-gui-glyph", "");
            if (glyphCfg == null || glyphCfg.isEmpty()) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    ItemStack after = event.getInventory().getItem(slot);
                    if (after == null || after.getType() == Material.AIR) {
                        event.getInventory().setItem(slot, createGuidePane(slotId));
                    }
                });
            }
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!GuiHolder.isType(event.getInventory().getHolder(), GuiHolder.Type.EQUIPMENT)) return;

        Player player = (Player) event.getPlayer();
        PetData data = plugin.getPetController().getEditingPet(player);
        if (data == null) return;

        Inventory inv = event.getInventory();
        Map<Integer, String> slotMap = plugin.getPetDefinitionManager().getSlotIdMap();
        for (Map.Entry<Integer, String> entry : slotMap.entrySet()) {
            int slot = entry.getKey();
            String id = entry.getValue();
            if (slot < 0 || slot >= 27) continue;
            ItemStack item = inv.getItem(slot);
            if (item != null && item.getType() != Material.AIR && !isSystemItem(item)) {
                if (!isValidMMOItem(id, item) || !meetsPetLevelRequirement(data, item)) {
                    // Don't keep illegal gear; return to player
                    HashMap<Integer, ItemStack> leftover = player.getInventory().addItem(item.clone());
                    leftover.values().forEach(drop ->
                            player.getWorld().dropItemNaturally(player.getLocation(), drop));
                    data.setEquipment(id, null);
                } else {
                    data.setEquipment(id, item.clone());
                }
            } else {
                data.setEquipment(id, null);
            }
        }

        plugin.getPetStorageManager().saveUserData(player.getUniqueId());
        plugin.getPetController().updateStats(player, data);
        plugin.getPetController().clearEditingPet(player);
    }

    private boolean isSystemItem(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(systemKey, PersistentDataType.BYTE);
    }

    private ItemStack createGuidePane(String slotId) {
        return createSystemItem(Material.LIGHT_GRAY_STAINED_GLASS_PANE, "§7" + slotId,
                "§8장비 슬롯");
    }

    private ItemStack createSystemItem(Material m, String name, String... lore) {
        ItemStack i = new ItemStack(m);
        ItemMeta meta = i.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            if (lore != null && lore.length > 0) meta.setLore(java.util.Arrays.asList(lore));
            meta.getPersistentDataContainer().set(systemKey, PersistentDataType.BYTE, (byte) 1);
            i.setItemMeta(meta);
        }
        return i;
    }

    private boolean isValidMMOItem(String slotId, ItemStack item) {
        NBTItem nbt = NBTItem.get(item);
        return nbt.hasType() && plugin.getPetDefinitionManager().isTypeAllowed(slotId, nbt.getType().toUpperCase());
    }

    /**
     * MMOItems required-level stat id is "LEVEL" (NBT {@code MMOITEMS_LEVEL}),
     * not "REQUIRED_LEVEL". Compared against the editing pet's level.
     */
    private boolean meetsPetLevelRequirement(PetData pet, ItemStack item) {
        int required = getRequiredItemLevel(item);
        return required <= 0 || pet.getLevel() >= required;
    }

    private int getRequiredItemLevel(ItemStack item) {
        try {
            NBTItem nbt = NBTItem.get(item);
            // Official MMOItems path used by RequiredLevel#canUse
            if (nbt.hasTag("MMOITEMS_LEVEL")) {
                int v = nbt.getInteger("MMOITEMS_LEVEL");
                if (v > 0) return v;
            }
            double fromStat = nbt.getStat("LEVEL");
            if (fromStat > 0) return (int) Math.ceil(fromStat);
            // Legacy / mistaken key fallback
            double legacy = nbt.getStat("REQUIRED_LEVEL");
            if (legacy > 0) return (int) Math.ceil(legacy);
        } catch (Exception ignored) {
        }
        return 0;
    }
}
