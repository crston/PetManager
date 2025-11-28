package com.gmail.bobason01.petmanager.utils;

import io.lumine.mythic.lib.api.item.NBTItem;
import org.bukkit.inventory.ItemStack;

public class PetStatHelper {
    public static double getAttackDamage(ItemStack item) {
        if (item == null) return 0.0;
        try {
            return NBTItem.get(item).getStat("ATTACK_DAMAGE");
        } catch (Exception e) { return 0.0; }
    }

    public static double getMaxHealth(ItemStack item) {
        if (item == null) return 0.0;
        try {
            return NBTItem.get(item).getStat("MAX_HEALTH");
        } catch (Exception e) { return 0.0; }
    }

    public static double getMovementSpeed(ItemStack item) {
        if (item == null) return 0.0;
        try {
            return NBTItem.get(item).getStat("MOVEMENT_SPEED");
        } catch (Exception e) { return 0.0; }
    }
}