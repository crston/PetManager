package com.gmail.bobason01.petmanager.gui;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.model.ExpeditionDefinition;
import com.gmail.bobason01.petmanager.model.ExpeditionDefinition.RewardEntry;
import com.gmail.bobason01.petmanager.model.PetData;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

public class ExpeditionGui implements Listener {

    private static final int[] OFFER_SLOTS = {11, 13, 15};

    private final PetManager plugin;
    private final NamespacedKey destinationKey;
    private final NamespacedKey systemItemKey;

    public ExpeditionGui(PetManager plugin) {
        this.plugin = plugin;
        this.destinationKey = new NamespacedKey(plugin, "expedition_dest");
        this.systemItemKey = new NamespacedKey(plugin, "is_system_item");
    }

    public void open(Player player, PetData data) {
        if (!plugin.getExpeditionManager().ensureOffers(player, data)) return;

        String title = plugin.getLocaleManager().getMessage(player.getLocale(), "gui-title-expedition")
                .replace("{0}", data.getPetName());
        GuiHolder holder = new GuiHolder(GuiHolder.Type.EXPEDITION, data);
        Inventory inv = Bukkit.createInventory(holder, 27, title);
        holder.setInventory(inv);

        ItemStack filler = createFiller();
        for (int i = 0; i < 27; i++) inv.setItem(i, filler);

        List<String> offers = data.getExpeditionOffers();
        int slots = Math.min(OFFER_SLOTS.length, plugin.getExpeditionManager().getOfferCount());
        for (int i = 0; i < slots; i++) {
            if (i >= offers.size()) {
                inv.setItem(OFFER_SLOTS[i], createEmptySlot(player));
                continue;
            }
            ExpeditionDefinition def = plugin.getExpeditionManager().getDestination(offers.get(i));
            if (def == null) {
                inv.setItem(OFFER_SLOTS[i], createEmptySlot(player));
                continue;
            }
            inv.setItem(OFFER_SLOTS[i], createDestinationItem(player, data, def));
        }

        inv.setItem(22, createBackItem(player));
        plugin.getPetController().setEditingPet(player, data);
        player.openInventory(inv);
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1.2f);
    }

    private ItemStack createDestinationItem(Player player, PetData pet, ExpeditionDefinition def) {
        boolean locked = pet.getLevel() < def.getMinLevel();
        ItemStack item = new ItemStack(def.getIcon());
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;

        meta.getPersistentDataContainer().set(systemItemKey, PersistentDataType.BYTE, (byte) 1);
        if (!locked) {
            meta.getPersistentDataContainer().set(destinationKey, PersistentDataType.STRING, def.getId());
        }
        meta.setDisplayName(plugin.getExpeditionManager().color(def.getDisplayName()));
        if (def.getCustomModelData() > 0) meta.setCustomModelData(def.getCustomModelData());

        List<String> lore = new ArrayList<>();
        for (String line : def.getLore()) {
            lore.add(plugin.getExpeditionManager().color(line));
        }
        if (!def.getLore().isEmpty()) lore.add("");

        lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-expedition-duration")
                .replace("{0}", String.valueOf(def.getDurationSeconds())));
        lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-expedition-exp")
                .replace("{0}", String.valueOf((int) def.getRewardExp()))
                .replace("{1}", String.valueOf((int) def.getRewardExpPerLevel())));
        if (def.getMinLevel() > 1) {
            lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-expedition-min-level")
                    .replace("{0}", String.valueOf(def.getMinLevel())));
        }
        lore.add("");
        lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-expedition-rewards-header"));
        for (RewardEntry reward : def.getRewards()) {
            String amount = reward.getAmountMin() == reward.getAmountMax()
                    ? String.valueOf(reward.getAmountMin())
                    : reward.getAmountMin() + "-" + reward.getAmountMax();
            String chance = reward.isGuaranteed() ? "100" : String.valueOf((int) reward.getChance());
            String matName = reward.getDisplayName() != null && !reward.getDisplayName().isEmpty()
                    ? plugin.getExpeditionManager().color(reward.getDisplayName())
                    : reward.getMaterial().name();
            lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-expedition-reward-line")
                    .replace("{0}", matName)
                    .replace("{1}", amount)
                    .replace("{2}", chance));
        }
        lore.add("");
        if (locked) {
            lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-expedition-locked")
                    .replace("{0}", String.valueOf(def.getMinLevel())));
        } else {
            lore.add(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-expedition-click-send"));
        }

        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack createEmptySlot(Player player) {
        ItemStack item = new ItemStack(Material.BARRIER);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(systemItemKey, PersistentDataType.BYTE, (byte) 1);
            meta.setDisplayName(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-expedition-empty"));
            item.setItemMeta(meta);
        }
        return item;
    }

    private ItemStack createBackItem(Player player) {
        ItemStack item = new ItemStack(Material.ARROW);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(systemItemKey, PersistentDataType.BYTE, (byte) 1);
            meta.setDisplayName(plugin.getLocaleManager().getMessage(player.getLocale(), "gui-expedition-back"));
            item.setItemMeta(meta);
        }
        return item;
    }

    private ItemStack createFiller() {
        ItemStack filler = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = filler.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(systemItemKey, PersistentDataType.BYTE, (byte) 1);
            meta.setDisplayName(" ");
            filler.setItemMeta(meta);
        }
        return filler;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        if (GuiHolder.isType(event.getInventory().getHolder(), GuiHolder.Type.EXPEDITION)) {
            event.setCancelled(true);
            event.setResult(Event.Result.DENY);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        if (!GuiHolder.isType(event.getView().getTopInventory().getHolder(), GuiHolder.Type.EXPEDITION)) return;
        event.setCancelled(true);
        event.setResult(Event.Result.DENY);
        if (event.getClickedInventory() == null || event.getClickedInventory() != event.getView().getTopInventory()) return;

        ItemStack current = event.getCurrentItem();
        if (current == null || current.getType() == Material.AIR || !current.hasItemMeta()) return;

        Player player = (Player) event.getWhoClicked();
        GuiHolder holder = GuiHolder.from(event.getView().getTopInventory().getHolder());
        PetData data = holder != null ? holder.getPetData() : null;
        if (data == null) data = plugin.getPetController().getEditingPet(player);
        if (data == null) {
            player.closeInventory();
            return;
        }

        int slot = event.getSlot();
        if (slot == 22) {
            Bukkit.getScheduler().runTask(plugin, () -> new MainMenuGui(plugin).open(player));
            return;
        }

        String destId = current.getItemMeta().getPersistentDataContainer().get(destinationKey, PersistentDataType.STRING);
        if (destId == null || destId.isEmpty()) return;

        plugin.getExpeditionManager().sendExpedition(player, data, destId);
        Bukkit.getScheduler().runTask(plugin, () -> new MainMenuGui(plugin).open(player));
    }
}
