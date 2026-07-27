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
import org.bukkit.event.entity.EntityDeathEvent;

/**
 * Pet combat side-effects: owner friendly-fire block, death bookkeeping, kill credit.
 * Pets take normal damage and die normally — we do NOT cancel killing blows.
 */
public class PetOwnerCreditListener implements Listener {

    private final PetManager plugin;

    public PetOwnerCreditListener(PetManager plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onPetAttackOwner(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;

        Entity damager = event.getDamager();
        if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter) {
            damager = shooter;
        }

        PetData petData = plugin.getPetController().getPetDataByEntity(damager.getUniqueId());
        if (petData != null && petData.getOwnerUuid().equals(victim.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPetEntityDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        PetData data = plugin.getPetController().getPetDataByEntity(entity.getUniqueId());
        if (data == null) {
            creditOwnerIfPetKill(event);
            return;
        }

        event.getDrops().clear();
        event.setDroppedExp(0);
        handlePetDeath(data);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onMythicPetDeath(MythicMobDeathEvent event) {
        if (event.getMob() == null || event.getMob().getEntity() == null) return;
        try {
            Entity entity = event.getMob().getEntity().getBukkitEntity();
            PetData data = plugin.getPetController().getPetDataByEntity(entity.getUniqueId());
            if (data != null) handlePetDeath(data);
        } catch (Exception ignored) {
        }
    }

    private void handlePetDeath(PetData data) {
        if (data.isDead()) {
            // Cleanup leftover registration only
            Player owner = Bukkit.getPlayer(data.getOwnerUuid());
            if (owner != null) plugin.getPetController().despawnPetSilent(owner);
            return;
        }

        PetDefinition def = plugin.getPetDefinitionManager().getDefinition(data.getPetId());
        long reviveCooldown = def != null ? def.reviveCooldown : 180L;
        double deathPenalty = def != null ? def.deathPenaltyExp : 0.0;

        data.setDeathTime(System.currentTimeMillis() + (reviveCooldown * 1000L));
        data.setSpawned(false);

        if (deathPenalty > 0) {
            double lost = data.getCurrentExp() * (deathPenalty / 100.0);
            data.setCurrentExp(Math.max(0, data.getCurrentExp() - lost));
        }

        Player owner = Bukkit.getPlayer(data.getOwnerUuid());
        if (owner != null) {
            plugin.getPetController().despawnPetSilent(owner);
            plugin.getLocaleManager().sendMessage(owner, "pet-died", data.getPetName(), reviveCooldown);
            try {
                owner.playSound(owner.getLocation(), Sound.ENTITY_ITEM_BREAK, 1f, 1f);
            } catch (Exception ignored) {
            }
            plugin.getPetStorageManager().saveUserData(owner.getUniqueId());
        } else {
            plugin.getPetStorageManager().markDirty(data.getOwnerUuid());
        }
    }

    private void creditOwnerIfPetKill(EntityDeathEvent e) {
        if (e.getEntity().getKiller() != null) return;
        if (!(e.getEntity().getLastDamageCause() instanceof EntityDamageByEntityEvent damageEvent)) return;

        Entity damager = damageEvent.getDamager();
        if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter) {
            damager = shooter;
        }

        PetData data = plugin.getPetController().getPetDataByEntity(damager.getUniqueId());
        if (data == null) return;

        Player owner = Bukkit.getPlayer(data.getOwnerUuid());
        if (owner == null || !owner.isOnline()) return;

        int exp = e.getDroppedExp();
        if (exp > 0) {
            owner.giveExp(exp);
            e.setDroppedExp(0);
        }
        plugin.getPetController().addExp(owner, data, Math.max(1, exp * 0.5));
    }
}
