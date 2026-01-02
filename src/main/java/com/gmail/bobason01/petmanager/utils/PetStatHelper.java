package com.gmail.bobason01.petmanager.utils;

import com.gmail.bobason01.petmanager.PetManager;
import io.lumine.mythic.lib.api.item.NBTItem;
import org.bukkit.inventory.ItemStack;

public class PetStatHelper {

    // Config에서 키값을 가져오기 위한 헬퍼
    private static String getKey(String configPath, String defaultKey) {
        return PetManager.getInstance().getConfig().getString("stats-mapping." + configPath, defaultKey);
    }

    public static double getAttackDamage(ItemStack item) {
        if (item == null) return 0.0;
        try {
            // Config에 설정된 키값으로 스탯 조회 (예: ATTACK_DAMAGE, CUSTOM_DAMAGE)
            String key = getKey("damage", "ATTACK_DAMAGE");
            return NBTItem.get(item).getStat(key);
        } catch (Exception e) { return 0.0; }
    }

    public static double getMaxHealth(ItemStack item) {
        if (item == null) return 0.0;
        try {
            String key = getKey("health", "MAX_HEALTH");
            return NBTItem.get(item).getStat(key);
        } catch (Exception e) { return 0.0; }
    }

    public static double getMovementSpeed(ItemStack item) {
        if (item == null) return 0.0;
        try {
            String key = getKey("speed", "MOVEMENT_SPEED");
            return NBTItem.get(item).getStat(key);
        } catch (Exception e) { return 0.0; }
    }
}