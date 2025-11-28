package com.gmail.bobason01.petmanager.listener;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.manager.PetDefinitionManager.PetDefinition;
import com.gmail.bobason01.petmanager.model.PetData;
import io.lumine.mythic.bukkit.events.MythicMobDeathEvent;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;

public class PetOwnerCreditListener implements Listener {

    private final PetManager plugin;

    public PetOwnerCreditListener(PetManager plugin) {
        this.plugin = plugin;
    }

    // 1. 팀킬 방지
    @EventHandler
    public void onPetAttackOwner(EntityDamageByEntityEvent event) {
        if (event.getEntity() instanceof Player) {
            Player victim = (Player) event.getEntity();
            Entity damager = event.getDamager();

            if (damager instanceof Projectile) {
                if (((Projectile) damager).getShooter() instanceof Entity) {
                    damager = (Entity) ((Projectile) damager).getShooter();
                }
            }

            PetData petData = plugin.getPetController().getPetDataByEntity(damager.getUniqueId());
            if (petData != null && petData.getOwnerUuid().equals(victim.getUniqueId())) {
                event.setCancelled(true);
            }
        }
    }

    // 2. 사망 처리 (시체 방지)
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPetFatalDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof LivingEntity)) return;

        PetData data = plugin.getPetController().getPetDataByEntity(event.getEntity().getUniqueId());

        if (data != null) {
            LivingEntity petEntity = (LivingEntity) event.getEntity();
            if (petEntity.getHealth() - event.getFinalDamage() <= 0) {
                event.setCancelled(true);
                handlePetDeathLogic(data);
            }
        }
    }

    @EventHandler
    public void onPetDeath(MythicMobDeathEvent e) {
        if (e.getMob() == null || e.getMob().getEntity() == null) return;
        PetData data = plugin.getPetController().getPetDataByEntity(e.getMob().getEntity().getBukkitEntity().getUniqueId());
        if (data != null) handlePetDeathLogic(data);
    }

    private void handlePetDeathLogic(PetData data) {
        if (data.isDead()) return;

        Player owner = Bukkit.getPlayer(data.getOwnerUuid());
        PetDefinition def = plugin.getPetDefinitionManager().getDefinition(data.getPetId());

        data.setDeathTime(System.currentTimeMillis() + (def.reviveCooldown * 1000));
        data.setSpawned(false);

        if (def.deathPenaltyExp > 0) {
            double lost = data.getCurrentExp() * (def.deathPenaltyExp / 100.0);
            data.setCurrentExp(Math.max(0, data.getCurrentExp() - lost));
        }

        if (owner != null) {
            plugin.getPetController().despawnPet(owner);
            plugin.getLocaleManager().sendMessage(owner, "pet-died", data.getPetName(), def.reviveCooldown);
            try {
                owner.playSound(owner.getLocation(), Sound.ENTITY_ITEM_BREAK, 1f, 1f);
            } catch (Exception ignored) {}
        }
        plugin.getPetStorageManager().saveAllData();
    }

    // 3. 보상 획득
    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        if (e.getEntity().getKiller() == null && e.getEntity().getLastDamageCause() instanceof EntityDamageByEntityEvent) {
            EntityDamageByEntityEvent damageEvent = (EntityDamageByEntityEvent) e.getEntity().getLastDamageCause();
            Entity damager = damageEvent.getDamager();

            if (damager instanceof Projectile) {
                if (((Projectile) damager).getShooter() instanceof Entity) {
                    damager = (Entity) ((Projectile) damager).getShooter();
                }
            }

            PetData data = plugin.getPetController().getPetDataByEntity(damager.getUniqueId());
            if (data != null) {
                Player owner = Bukkit.getPlayer(data.getOwnerUuid());
                if (owner != null && owner.isOnline()) {
                    int exp = e.getDroppedExp();
                    if (exp > 0) {
                        owner.giveExp(exp);
                        e.setDroppedExp(0);
                    }
                    plugin.getPetController().addExp(owner, data, Math.max(1, exp * 0.5));
                }
            }
        }
    }
}