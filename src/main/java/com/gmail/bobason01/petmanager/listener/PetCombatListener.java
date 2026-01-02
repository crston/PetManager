package com.gmail.bobason01.petmanager.listener;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.model.PetAiMode;
import com.gmail.bobason01.petmanager.model.PetData;
import com.gmail.bobason01.petmanager.model.pet.PetEntity;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

public class PetCombatListener implements Listener {

    private final PetManager plugin;

    public PetCombatListener(PetManager plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onCombat(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player) {
            handleOwnerAttack((Player) event.getDamager(), event.getEntity());
        }

        if (event.getEntity() instanceof Player) {
            handleOwnerDefend((Player) event.getEntity(), event.getDamager());
        }

        PetData petData = plugin.getPetController().getPetDataByEntity(event.getEntity().getUniqueId());
        if (petData != null) {
            handlePetDefend(petData, (LivingEntity) event.getDamager());
        }
    }

    private void handleOwnerAttack(Player owner, Entity target) {
        if (!(target instanceof LivingEntity)) return;

        PetData data = plugin.getPetController().getActivePetData(owner);
        PetEntity pet = plugin.getPetController().getPetEntity(owner);

        if (data != null && pet != null && data.isSpawned()) {
            if (data.getAiMode() == PetAiMode.AGGRESSIVE) {
                pet.setTarget((LivingEntity) target);
            }
        }
    }

    private void handleOwnerDefend(Player owner, Entity attacker) {
        if (!(attacker instanceof LivingEntity)) return;

        PetData data = plugin.getPetController().getActivePetData(owner);
        PetEntity pet = plugin.getPetController().getPetEntity(owner);

        if (data != null && pet != null && data.isSpawned()) {
            if (data.getAiMode() == PetAiMode.AGGRESSIVE || data.getAiMode() == PetAiMode.DEFENSIVE) {
                pet.setTarget((LivingEntity) attacker);
            }
        }
    }

    private void handlePetDefend(PetData data, LivingEntity attacker) {
        Player owner = Bukkit.getPlayer(data.getOwnerUuid());
        PetEntity pet = plugin.getPetController().getPetEntity(owner);

        if (pet != null) {
            if (data.getAiMode() == PetAiMode.DEFENSIVE) {
                pet.setTarget(attacker);
            }
        }
    }
}