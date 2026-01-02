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
import org.bukkit.entity.*;

import java.util.UUID;

public class MythicMobPet implements PetEntity {

    private final Player owner;
    private final String mobId;
    private final String megModelId;

    private ActiveMob activeMob;
    private UUID entityUuid;

    public MythicMobPet(Player owner, String mobId, String megModelId) {
        this.owner = owner;
        this.mobId = mobId;
        this.megModelId = megModelId;
    }

    @Override
    public void spawn(Location location) {
        Bukkit.getScheduler().runTask(PetManager.getInstance(), () -> {
            if (!location.getChunk().isLoaded()) {
                location.getChunk().load(true);
            }

            MythicMob mob = MythicBukkit.inst().getMobManager().getMythicMob(mobId).orElse(null);

            if (mob != null) {
                activeMob = mob.spawn(BukkitAdapter.adapt(location), 1);

                if (activeMob != null) {
                    Entity entity = activeMob.getEntity().getBukkitEntity();
                    this.entityUuid = entity.getUniqueId();

                    entity.setSilent(true);
                    if (entity instanceof Mob) {
                        ((Mob) entity).setAware(true);
                    }
                    if (entity instanceof Tameable) {
                        ((Tameable) entity).setOwner(owner);
                        ((Tameable) entity).setTamed(true);
                    }
                    if (entity instanceof Sittable) {
                        ((Sittable) entity).setSitting(false);
                    }

                    // ModelEngine 모델 적용 (즉시 + 1초 지연)
                    if (megModelId != null && !megModelId.isEmpty()) {
                        forceApplyModel(entity, megModelId);

                        // 월드 이동/청크 로드 시 모델 증발 방지 (1초 후 재적용)
                        Bukkit.getScheduler().runTaskLater(PetManager.getInstance(), () -> {
                            if (entity.isValid() && !entity.isDead()) {
                                forceApplyModel(entity, megModelId);
                            }
                        }, 20L);
                    }
                }
            }
        });
    }

    private void forceApplyModel(Entity entity, String modelId) {
        try {
            if (!Bukkit.getPluginManager().isPluginEnabled("ModelEngine")) return;
            ModeledEntity modeledEntity = ModelEngineAPI.getOrCreateModeledEntity(entity);
            if (modeledEntity != null) {
                if (!modeledEntity.getModels().containsKey(modelId)) {
                    ActiveModel activeModel = ModelEngineAPI.createActiveModel(modelId);
                    if (activeModel != null) modeledEntity.addModel(activeModel, true);
                }
                modeledEntity.setBaseEntityVisible(false);
            }
        } catch (Exception ignored) {}
    }

    @Override
    public void remove() {
        Runnable removeTask = () -> {
            if (activeMob != null) {
                activeMob.remove();
                activeMob = null;
            }
            if (entityUuid != null) {
                Entity e = Bukkit.getEntity(entityUuid);
                if (e != null && e.isValid()) e.remove();
                entityUuid = null;
            }
        };
        if (Bukkit.isPrimaryThread()) removeTask.run();
        else Bukkit.getScheduler().runTask(PetManager.getInstance(), removeTask);
    }

    @Override
    public void signal(String signal) {
        if (activeMob != null) {
            activeMob.signalMob(null, signal);
        }
    }

    @Override public boolean isSpawned() { return activeMob != null && !activeMob.isDead(); }
    @Override public UUID getUniqueId() { return entityUuid; }
    @Override public Location getLocation() {
        if (entityUuid != null) { Entity e = Bukkit.getEntity(entityUuid); if (e != null) return e.getLocation(); }
        return null;
    }
    @Override public void teleport(Location l) { if(activeMob!=null) Bukkit.getScheduler().runTask(PetManager.getInstance(), ()-> activeMob.getEntity().getBukkitEntity().teleport(l)); }

    @Override
    public void setTarget(LivingEntity t) {
        if(activeMob!=null) Bukkit.getScheduler().runTask(PetManager.getInstance(), ()-> {
            if(t!=null) {
                activeMob.setTarget(BukkitAdapter.adapt(t));
                // MythicMobs AI 우선순위를 강제하기 위해 ATTACK 시그널 전송
                activeMob.signalMob(null, "ATTACK");
            } else {
                activeMob.resetTarget();
            }
        });
    }

    @Override public void applyStats(double h, double d, double s) {
        if(activeMob!=null) Bukkit.getScheduler().runTask(PetManager.getInstance(), ()-> {
            Entity e = activeMob.getEntity().getBukkitEntity();
            if(e instanceof LivingEntity le) {
                if(le.getAttribute(Attribute.GENERIC_MAX_HEALTH)!=null) { le.getAttribute(Attribute.GENERIC_MAX_HEALTH).setBaseValue(h); if(le.getHealth()>h) le.setHealth(h); }
                if(le.getAttribute(Attribute.GENERIC_ATTACK_DAMAGE)!=null) le.getAttribute(Attribute.GENERIC_ATTACK_DAMAGE).setBaseValue(d);
                if(le.getAttribute(Attribute.GENERIC_MOVEMENT_SPEED)!=null) le.getAttribute(Attribute.GENERIC_MOVEMENT_SPEED).setBaseValue(s);
            }
        });
    }
}