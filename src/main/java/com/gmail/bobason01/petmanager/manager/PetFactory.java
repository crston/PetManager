package com.gmail.bobason01.petmanager.manager;

import com.gmail.bobason01.petmanager.manager.PetDefinitionManager.PetDefinition;
import com.gmail.bobason01.petmanager.model.pet.MythicMobPet;
import com.gmail.bobason01.petmanager.model.pet.PetEntity;
import org.bukkit.entity.Player;

public class PetFactory {
    public static PetEntity createPet(Player owner, PetDefinition def) {
        if (def == null || def.mythicMobId == null) return null;
        return new MythicMobPet(owner, def.mythicMobId, def.megModelId);
    }
}