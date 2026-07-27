package com.gmail.bobason01.petmanager.manager;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.model.PetData;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Random;

public class ExpeditionManager {
    private final PetManager plugin;
    private final Random random = new Random();

    public ExpeditionManager(PetManager plugin) {
        this.plugin = plugin;
    }

    public void sendExpedition(Player player, PetData data) {
        if (data.isSpawned()) {
            plugin.getLocaleManager().sendMessage(player, "expedition-fail-spawned");
            return;
        }
        if (data.isOnExpedition()) {
            plugin.getLocaleManager().sendMessage(player, "expedition-already");
            return;
        }

        long timeSeconds = plugin.getConfig().getLong("gameplay.expedition.default-time", 300);
        data.setExpeditionEndTime(System.currentTimeMillis() + (timeSeconds * 1000));
        plugin.getPetStorageManager().saveUserData(player.getUniqueId());

        plugin.getLocaleManager().sendMessage(player, "expedition-start", data.getPetName(), timeSeconds / 60);
        player.playSound(player.getLocation(), Sound.ENTITY_HORSE_GALLOP, 1f, 1f);
    }

    public void cancelExpedition(Player player, PetData data) {
        if (!data.isOnExpedition()) return;

        data.setExpeditionEndTime(0);
        plugin.getPetStorageManager().saveUserData(player.getUniqueId());

        plugin.getLocaleManager().sendMessage(player, "expedition-cancel", data.getPetName());
        player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_LAND, 1f, 1f);
    }

    public void claimReward(Player player, PetData data) {
        if (!data.isOnExpedition()) return;

        long timeLeft = data.getExpeditionEndTime() - System.currentTimeMillis();

        if (timeLeft > 0) {
            plugin.getLocaleManager().sendMessage(player, "expedition-not-finished");
            return;
        }

        double baseExp = plugin.getConfig().getDouble("gameplay.expedition.base-reward-exp", 50);
        plugin.getPetController().addExp(player, data, baseExp + (data.getLevel() * 5));

        ItemStack reward = generateRandomReward();
        addItemToPet(data, reward);

        data.setExpeditionEndTime(0);
        plugin.getPetStorageManager().saveUserData(player.getUniqueId());
        plugin.getLocaleManager().sendMessage(player, "expedition-finish", data.getPetName());
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
    }

    private void addItemToPet(PetData data, ItemStack item) {
        ItemStack[] page1 = data.getPageContent(1);
        for (int i = 0; i < page1.length; i++) {
            if (page1[i] == null || page1[i].getType() == Material.AIR) {
                page1[i] = item;
                data.setPageContent(1, page1);
                return;
            }
        }
    }

    private ItemStack generateRandomReward() {
        int r = random.nextInt(100);
        if (r < 10) return new ItemStack(Material.DIAMOND, 1);
        if (r < 30) return new ItemStack(Material.GOLD_INGOT, 3);
        return new ItemStack(Material.BONE, 5);
    }
}