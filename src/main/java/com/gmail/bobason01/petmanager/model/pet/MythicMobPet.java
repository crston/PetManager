package com.gmail.bobason01.petmanager.model.pet;

import com.gmail.bobason01.petmanager.PetManager;
import com.ticxo.modelengine.api.ModelEngineAPI;
import com.ticxo.modelengine.api.model.ActiveModel;
import com.ticxo.modelengine.api.model.ModeledEntity;
import io.lumine.mythic.api.mobs.MythicMob;
import io.lumine.mythic.bukkit.BukkitAdapter;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.mobs.ActiveMob;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.*;

import java.util.UUID;
import java.util.function.Consumer;

public class MythicMobPet implements PetEntity {

    private final Player owner;
    private final String mobId;
    private final String megModelId;

    private ActiveMob activeMob;
    private UUID entityUuid;
    private Entity bukkitEntity;
    private boolean modelEnginePresent;

    public MythicMobPet(Player owner, String mobId, String megModelId) {
        this.owner = owner;
        this.mobId = mobId;
        this.megModelId = megModelId;
        this.modelEnginePresent = Bukkit.getPluginManager().isPluginEnabled("ModelEngine");
    }

    /**
     * Spawns synchronously on the calling thread (must be main).
     * Invokes onSpawned with the living entity after UUID is known.
     */
    public void spawnSync(Location location, Consumer<Entity> onSpawned) {
        if (!location.getChunk().isLoaded()) {
            location.getChunk().load(true);
        }

        MythicMob mob = MythicBukkit.inst().getMobManager().getMythicMob(mobId).orElse(null);
        if (mob == null) return;

        activeMob = mob.spawn(BukkitAdapter.adapt(location), 1);
        if (activeMob == null) return;

        Entity entity = activeMob.getEntity().getBukkitEntity();
        this.bukkitEntity = entity;
        this.entityUuid = entity.getUniqueId();

        entity.setSilent(true);
        if (entity instanceof Mob mobEntity) {
            mobEntity.setAware(true);
        }
        // Do NOT tame/setOwner — many servers protect tameables and block killing.
        // Mythic ownertarget / PetManager maps handle ownership instead.
        if (entity instanceof Sittable sittable) {
            sittable.setSitting(false);
        }

        if (megModelId != null && !megModelId.isEmpty() && modelEnginePresent) {
            forceApplyModel(entity, megModelId);
            Bukkit.getScheduler().runTaskLater(PetManager.getInstance(), () -> {
                if (entity.isValid() && !entity.isDead()) forceApplyModel(entity, megModelId);
            }, 20L);
        }

        if (onSpawned != null) onSpawned.accept(entity);
    }

    @Override
    public void spawn(Location location) {
        Runnable task = () -> spawnSync(location, null);
        if (Bukkit.isPrimaryThread()) task.run();
        else Bukkit.getScheduler().runTask(PetManager.getInstance(), task);
    }

    private void forceApplyModel(Entity entity, String modelId) {
        try {
            ModeledEntity modeledEntity = ModelEngineAPI.getOrCreateModeledEntity(entity);
            if (modeledEntity == null) return;
            if (!modeledEntity.getModels().containsKey(modelId)) {
                ActiveModel activeModel = ModelEngineAPI.createActiveModel(modelId);
                if (activeModel != null) modeledEntity.addModel(activeModel, true);
            }
            modeledEntity.setBaseEntityVisible(false);
        } catch (Exception ignored) {
        }
    }

    @Override
    public void remove() {
        Runnable removeTask = () -> {
            if (activeMob != null) {
                activeMob.remove();
                activeMob = null;
            }
            if (bukkitEntity != null && bukkitEntity.isValid()) {
                bukkitEntity.remove();
            } else if (entityUuid != null) {
                Entity e = Bukkit.getEntity(entityUuid);
                if (e != null && e.isValid()) e.remove();
            }
            bukkitEntity = null;
            entityUuid = null;
        };
        if (Bukkit.isPrimaryThread()) removeTask.run();
        else Bukkit.getScheduler().runTask(PetManager.getInstance(), removeTask);
    }

    @Override
    public void signal(String signal) {
        if (activeMob != null) activeMob.signalMob(null, signal);
    }

    @Override
    public boolean isSpawned() {
        return activeMob != null && !activeMob.isDead();
    }

    @Override
    public UUID getUniqueId() {
        return entityUuid;
    }

    @Override
    public Entity getBukkitEntity() {
        if (bukkitEntity != null && bukkitEntity.isValid()) return bukkitEntity;
        if (entityUuid != null) {
            Entity e = Bukkit.getEntity(entityUuid);
            if (e != null) bukkitEntity = e;
            return e;
        }
        return null;
    }

    @Override
    public Location getLocation() {
        Entity e = getBukkitEntity();
        return e != null ? e.getLocation() : null;
    }

    @Override
    public void teleport(Location l) {
        Entity e = getBukkitEntity();
        if (e != null) {
            Runnable r = () -> e.teleport(l);
            if (Bukkit.isPrimaryThread()) r.run();
            else Bukkit.getScheduler().runTask(PetManager.getInstance(), r);
        }
    }

    @Override
    public void setTarget(LivingEntity t) {
        if (activeMob == null) return;
        Runnable r = () -> {
            Entity e = getBukkitEntity();
            if (t != null && t.isValid() && !t.isDead()) {
                activeMob.setTarget(BukkitAdapter.adapt(t));
                if (e instanceof Mob mob) mob.setTarget(t);
                if (e != null) {
                    PetManager.getInstance().getPetController().rememberCombatTarget(e.getUniqueId(), t);
                }
            } else {
                activeMob.resetTarget();
                if (e instanceof Mob mob) mob.setTarget(null);
                if (e != null) {
                    PetManager.getInstance().getPetController().rememberCombatTarget(e.getUniqueId(), null);
                }
            }
        };
        if (Bukkit.isPrimaryThread()) r.run();
        else Bukkit.getScheduler().runTask(PetManager.getInstance(), r);
    }

    @Override
    public void applyStats(double h, double d, double s) {
        applyStats(h, d, s, false);
    }

    @Override
    public void applyStats(double h, double d, double s, boolean fillHealth) {
        Entity e = getBukkitEntity();
        if (!(e instanceof LivingEntity le)) return;
        double max = Math.max(1.0, h);
        double damage = Math.max(0.0, d);
        double speed = Math.max(0.01, s);
        Runnable r = () -> {
            AttributeInstance maxHealth = le.getAttribute(Attribute.GENERIC_MAX_HEALTH);
            if (maxHealth != null) {
                double before = le.getHealth();
                maxHealth.setBaseValue(max);
                double cap = maxHealth.getValue();
                if (fillHealth) {
                    // Spawn / revive only — never top-up during combat or equip updates
                    le.setHealth(cap);
                } else if (before > cap) {
                    le.setHealth(cap);
                }
                // else: keep current HP (damage must stick)
            }
            AttributeInstance atk = le.getAttribute(Attribute.GENERIC_ATTACK_DAMAGE);
            if (atk != null) atk.setBaseValue(damage);
            AttributeInstance spd = le.getAttribute(Attribute.GENERIC_MOVEMENT_SPEED);
            if (spd != null) spd.setBaseValue(speed);
        };
        if (Bukkit.isPrimaryThread()) r.run();
        else Bukkit.getScheduler().runTask(PetManager.getInstance(), r);
    }
}
