package com.gmail.bobason01.petmanager.utils;

import com.gmail.bobason01.petmanager.manager.PetDefinitionManager.PetDefinition;
import com.gmail.bobason01.petmanager.model.PetData;

public class StatCalculator {
    public static double getRequiredExp(PetDefinition def, int currentLevel) {
        if (def == null) return 999999;
        return def.baseExp + (currentLevel * def.expMultiplier);
    }

    public static double getMaxHealth(PetDefinition def, PetData data) {
        if (def == null || data == null) return 20.0;
        return def.baseHealth + (data.getStatHealth() * def.perPointHealth);
    }

    public static double getDamage(PetDefinition def, PetData data) {
        if (def == null || data == null) return 1.0;
        return def.baseDamage + (data.getStatDamage() * def.perPointDamage);
    }

    public static double getSpeed(PetDefinition def, PetData data) {
        if (def == null || data == null) return 0.2;
        return def.baseSpeed + (data.getStatSpeed() * def.perPointSpeed);
    }
}