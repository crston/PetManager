package com.gmail.bobason01.petmanager.listener;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.model.PetAiMode;
import com.gmail.bobason01.petmanager.model.PetData;
import com.gmail.bobason01.petmanager.model.pet.PetEntity;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.projectiles.ProjectileSource;

public class PetCombatListener implements Listener {

    private final PetManager plugin;

    public PetCombatListener(PetManager plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCombat(EntityDamageByEntityEvent event) {
        LivingEntity damager = resolveLivingDamager(event.getDamager());

        // 공격 모드: 주인이 때린 적을 같이 공격
        if (damager instanceof Player player) {
            handleOwnerAttack(player, event.getEntity());
        }

        // 공격/방어: 주인이 맞으면 반격
        if (event.getEntity() instanceof Player owner && damager != null) {
            handleOwnerDefend(owner, damager);
        }

        // 공격/방어: 펫이 맞으면 반격
        PetData petData = plugin.getPetController().getPetDataByEntity(event.getEntity().getUniqueId());
        if (petData != null && damager != null) {
            handlePetDefend(petData, damager);
        }
    }

    private LivingEntity resolveLivingDamager(Entity damager) {
        if (damager instanceof LivingEntity living) return living;
        if (damager instanceof Projectile projectile) {
            ProjectileSource src = projectile.getShooter();
            if (src instanceof LivingEntity living) return living;
        }
        return null;
    }

    private void handleOwnerAttack(Player owner, Entity target) {
        if (!(target instanceof LivingEntity livingTarget)) return;
        if (!isValidEnemy(owner, livingTarget)) return;
        PetData data = plugin.getPetController().getActivePetData(owner);
        PetEntity pet = plugin.getPetController().getPetEntity(owner);
        if (data != null && pet != null && data.isSpawned() && data.getAiMode() == PetAiMode.AGGRESSIVE) {
            pet.setTarget(livingTarget);
        }
    }

    private void handleOwnerDefend(Player owner, LivingEntity attacker) {
        if (!isValidEnemy(owner, attacker)) return;
        PetData data = plugin.getPetController().getActivePetData(owner);
        PetEntity pet = plugin.getPetController().getPetEntity(owner);
        if (data != null && pet != null && data.isSpawned()) {
            pet.setTarget(attacker);
        }
    }

    private void handlePetDefend(PetData data, LivingEntity attacker) {
        Player owner = Bukkit.getPlayer(data.getOwnerUuid());
        if (owner == null || !isValidEnemy(owner, attacker)) return;
        PetEntity pet = plugin.getPetController().getPetEntity(owner);
        if (pet != null) pet.setTarget(attacker);
    }

    private boolean isValidEnemy(Player owner, LivingEntity target) {
        if (target == null || !target.isValid() || target.isDead()) return false;
        if (target.getUniqueId().equals(owner.getUniqueId())) return false;
        PetData otherPet = plugin.getPetController().getPetDataByEntity(target.getUniqueId());
        return otherPet == null || !otherPet.getOwnerUuid().equals(owner.getUniqueId());
    }
}
