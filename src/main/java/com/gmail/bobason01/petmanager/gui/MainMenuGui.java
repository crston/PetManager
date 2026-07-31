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
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

public class MainMenuGui implements Listener {

    private final PetManager plugin;

    public MainMenuGui(PetManager plugin) {
        this.plugin = plugin;
    }

    public static void openMenu(Player player) {
        new MainMenuGui(PetManager.getInstance()).open(player);
    }

    public void open(Player player) {
        List<PetData> pets = plugin.getPetStorageManager().getPets(player.getUniqueId());
        int size = plugin.getConfig().getInt("gui.main.size", 27);
        String title = plugin.getLocaleManager().getMessage(player.getLocale(), "gui-title-main");

        GuiHolder holder = new GuiHolder(GuiHolder.Type.MAIN);
        Inventory inv = Bukkit.createInventory(holder, size, title);
        holder.setInventory(inv);

        for (int i = 0; i < pets.size(); i++) {
            if (i >= size) break;
            ItemStack item = buildPetIcon(player, pets.get(i));
            if (item != null) inv.setItem(i, item);
        }
        player.openInventory(inv);
    }

    /** In-place slot refresh for live timers — no inventory reopen. */
    void refreshSlot(Player player, Inventory inv, int slot, PetData pet) {
        ItemStack current = inv.getItem(slot);
        ItemStack rebuilt = buildPetIcon(player, pet);
        if (rebuilt == null) return;
        if (current != null && current.getType() == rebuilt.getType()) {
            current.setItemMeta(rebuilt.getItemMeta());
            inv.setItem(slot, current);
        } else {
            inv.setItem(slot, rebuilt);
        }
    }

    ItemStack buildPetIcon(Player player, PetData pet) {
        PetDefinition def = plugin.getPetDefinitionManager().getDefinition(pet.getPetId());
        if (def == null) return null;

        ItemStack item = new ItemStack(def.iconMaterial != null ? def.iconMaterial : Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return null;

        meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', "&a" + pet.getPetName()));
        if (def.iconCustomModelData > 0) meta.setCustomModelData(def.iconCustomModelData);

        List<String> lore = new ArrayList<>(16);
        if (def.iconLore != null) {
            for (String s : def.iconLore) lore.add(ChatColor.translateAlternateColorCodes('&', s));
            if (!def.iconLore.isEmpty()) lore.add("");
        }
        lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-lore-level")
                .replace("{0}", String.valueOf(pet.getLevel()))
                .replace("{1}", String.valueOf((int) pet.getCurrentExp())));
        if (pet.getAvailablePoints() > 0) {
            lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-lore-points")
                    .replace("{0}", String.valueOf(pet.getAvailablePoints())));
        }
        lore.add("");
        lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-lore-status")
                .replace("{0}", getStatusString(player, pet)));
        lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-lore-ai")
                .replace("{0}", plugin.getLocaleManager().getMessage(player.getLocale(), pet.getAiMode().getNameKey())));
        lore.add("");

        long now = System.currentTimeMillis();
        if (pet.isOnExpedition()) {
            long leftMs = pet.getExpeditionEndTime() - now;
            var dest = plugin.getExpeditionManager().getDestination(pet.getExpeditionId());
            String destName = dest != null
                    ? plugin.getExpeditionManager().color(dest.getDisplayName())
                    : pet.getExpeditionId();
            if (destName != null) {
                lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-lore-expedition-dest")
                        .replace("{0}", destName));
            }
            if (leftMs <= 0) {
                lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-lore-expedition-done"));
            } else {
                long leftSec = Math.max(1L, (leftMs + 999L) / 1000L);
                lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-lore-expedition-ing")
                        .replace("{0}", String.valueOf(leftSec)));
                lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-lore-expedition-cancel"));
            }
        } else if (pet.isDead()) {
            long leftSec = Math.max(0L, (pet.getDeathTime() - now + 999L) / 1000L);
            lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-lore-dead-timer")
                    .replace("{0}", String.valueOf(leftSec)));
        } else if (pet.isSpawned()) {
            lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-lore-click-despawn"));
        } else {
            lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-lore-click-spawn"));
        }

        if (!pet.isOnExpedition() && !pet.isDead()) {
            if (plugin.getExpeditionManager().isOnCancelCooldown(pet)) {
                lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-lore-expedition-cooldown")
                        .replace("{0}", String.valueOf(
                                plugin.getExpeditionManager().getCancelCooldownRemainingSeconds(pet))));
            } else {
                lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-lore-click-expedition"));
            }
        }
            lore.add("");
            lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-lore-guide-menu"));

            meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private String getStatusString(Player p, PetData pet) {
        String locale = p.getLocale();
        if (pet.isOnExpedition()) return plugin.getLocaleManager().getMessage(locale, "gui-status-expedition");
        if (pet.isDead()) return plugin.getLocaleManager().getMessage(locale, "gui-status-dead");
        if (pet.isSpawned()) return plugin.getLocaleManager().getMessage(locale, "gui-status-spawned");
        return plugin.getLocaleManager().getMessage(locale, "gui-status-standby");
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (GuiHolder.isType(event.getInventory().getHolder(), GuiHolder.Type.MAIN)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!GuiHolder.isType(event.getView().getTopInventory().getHolder(), GuiHolder.Type.MAIN)) return;
        event.setCancelled(true);
        if (event.getCurrentItem() == null) return;
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;

        Player player = (Player) event.getWhoClicked();
        int slot = event.getSlot();
        List<PetData> pets = plugin.getPetStorageManager().getPets(player.getUniqueId());
        if (slot < 0 || slot >= pets.size()) return;
        PetData pet = pets.get(slot);

        if (event.isShiftClick()) {
            if (pet.isDead() || pet.isOnExpedition()) return;
            new PetMenuGui(plugin).open(player, pet);
            return;
        }

        if (event.isLeftClick()) {
            if (pet.isOnExpedition() || pet.isDead()) return;
            if (pet.isSpawned()) plugin.getPetController().despawnPet(player);
            else plugin.getPetController().spawnPet(player, pet);
            player.closeInventory();
        } else if (event.isRightClick()) {
            if (pet.isOnExpedition()) {
                long left = pet.getExpeditionEndTime() - System.currentTimeMillis();
                if (left > 0) plugin.getExpeditionManager().cancelExpedition(player, pet);
                else plugin.getExpeditionManager().claimReward(player, pet);
                open(player);
            } else if (!pet.isDead()) {
                new ExpeditionGui(plugin).open(player, pet);
            }
        }
    }
}
