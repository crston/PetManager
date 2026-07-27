package com.gmail.bobason01.petmanager.utils;

import com.gmail.bobason01.petmanager.PetManager;
import io.lumine.mythic.lib.api.item.NBTItem;
import org.bukkit.inventory.ItemStack;

public final class PetStatHelper {

    private static String damageKey = "ATTACK_DAMAGE";
    private static String healthKey = "MAX_HEALTH";
    private static String speedKey = "MOVEMENT_SPEED";

    private PetStatHelper() {}

    public static void reload(PetManager plugin) {
        damageKey = plugin.getConfig().getString("stats-mapping.damage", "ATTACK_DAMAGE");
        healthKey = plugin.getConfig().getString("stats-mapping.health", "MAX_HEALTH");
        speedKey = plugin.getConfig().getString("stats-mapping.speed", "MOVEMENT_SPEED");
    }

    public static double getAttackDamage(ItemStack item) {
        return readStat(item, damageKey);
    }

    public static double getMaxHealth(ItemStack item) {
        return readStat(item, healthKey);
    }

    public static double getMovementSpeed(ItemStack item) {
        return readStat(item, speedKey);
    }

    private static double readStat(ItemStack item, String key) {
        if (item == null || key == null) return 0.0;
        try {
            return NBTItem.get(item).getStat(key);
        } catch (Exception e) {
            return 0.0;
        }
    }
}
