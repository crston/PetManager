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
import java.util.stream.Collectors;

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

        Inventory inv = Bukkit.createInventory(null, size, title);

        for (int i = 0; i < pets.size(); i++) {
            if (i >= size) break;
            PetData pet = pets.get(i);
            PetDefinition def = plugin.getPetDefinitionManager().getDefinition(pet.getPetId());
            if (def == null) continue;

            ItemStack item = new ItemStack(def.iconMaterial != null ? def.iconMaterial : Material.PAPER);
            ItemMeta meta = item.getItemMeta();

            meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', "&a" + pet.getPetName()));
            if (def.iconCustomModelData > 0) {
                meta.setCustomModelData(def.iconCustomModelData);
            }

            List<String> lore = new ArrayList<>();
            if (def.iconLore != null && !def.iconLore.isEmpty()) {
                lore.addAll(def.iconLore.stream().map(s -> ChatColor.translateAlternateColorCodes('&', s)).collect(Collectors.toList()));
                lore.add("");
            }
            lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-lore-level")
                    .replace("{0}", String.valueOf(pet.getLevel()))
                    .replace("{1}", String.valueOf((int)pet.getCurrentExp())));
            if (pet.getAvailablePoints() > 0) {
                lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-lore-points")
                        .replace("{0}", String.valueOf(pet.getAvailablePoints())));
            }
            lore.add("");
            lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-lore-status")
                    .replace("{0}", getStatusString(player, pet)));

            String aiModeName = plugin.getLocaleManager().getMessage(player.getLocale(), pet.getAiMode().getNameKey());
            lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-lore-ai")
                    .replace("{0}", aiModeName));
            lore.add("");

            if (pet.isOnExpedition()) {
                long left = pet.getExpeditionEndTime() - System.currentTimeMillis();
                if (left <= 0) {
                    lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-lore-expedition-done"));
                } else {
                    lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-lore-expedition-ing")
                            .replace("{0}", String.valueOf(left/60000)));
                    lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-lore-expedition-cancel"));
                }
            } else if (pet.isDead()) {
                long left = pet.getDeathTime() - System.currentTimeMillis() / 1000;
                lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-lore-dead-timer")
                        .replace("{0}", String.valueOf(Math.max(0, left))));
            } else if (pet.isSpawned()) {
                lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-lore-click-despawn"));
            } else {
                lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-lore-click-spawn"));
            }

            if (!pet.isOnExpedition()) {
                lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-lore-click-expedition"));
            }

            lore.add("");
            lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-lore-guide-stat"));
            lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-lore-guide-menu"));

            meta.setLore(lore);
            item.setItemMeta(meta);
            inv.setItem(i, item);
        }
        player.openInventory(inv);
    }

    private String getStatusString(Player p, PetData pet) {
        String locale = p.getLocale();
        if (pet.isOnExpedition()) return plugin.getLocaleManager().getMessage(locale, "gui-status-expedition");
        if (pet.isDead()) return plugin.getLocaleManager().getMessage(locale, "gui-status-dead");
        if (pet.isSpawned()) return plugin.getLocaleManager().getMessage(locale, "gui-status-spawned");
        return plugin.getLocaleManager().getMessage(locale, "gui-status-standby");
    }

    // [추가] 드래그 금지
    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (ChatColor.stripColor(event.getView().getTitle()).equals(ChatColor.stripColor(plugin.getLocaleManager().getMessage("ko_kr", "gui-title-main")))) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!ChatColor.stripColor(event.getView().getTitle()).equals(ChatColor.stripColor(plugin.getLocaleManager().getMessage("ko_kr", "gui-title-main")))) return;

        // [핵심] 이벤트 취소
        event.setCancelled(true);
        if (event.getCurrentItem() == null) return;
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;

        Player player = (Player) event.getWhoClicked();
        int slot = event.getSlot();
        List<PetData> pets = plugin.getPetStorageManager().getPets(player.getUniqueId());

        if (slot >= 0 && slot < pets.size()) {
            PetData pet = pets.get(slot);

            if (event.isShiftClick()) {
                if (pet.isDead() || pet.isOnExpedition()) return;
                if (event.isLeftClick()) {
                    new PetStatGui(plugin).open(player, pet);
                } else if (event.isRightClick()) {
                    new PetMenuGui(plugin).open(player, pet);
                }
            } else {
                if (event.isLeftClick()) {
                    if (pet.isOnExpedition() || pet.isDead()) return;
                    if (pet.isSpawned()) plugin.getPetController().despawnPet(player);
                    else plugin.getPetController().spawnPet(player, pet);
                    player.closeInventory();
                } else if (event.isRightClick()) {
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