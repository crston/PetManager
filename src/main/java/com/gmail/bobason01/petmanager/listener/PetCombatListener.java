package com.gmail.bobason01.petmanager.listener;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.manager.PetDefinitionManager.PetDefinition;
import com.gmail.bobason01.petmanager.model.PetAiMode;
import com.gmail.bobason01.petmanager.model.PetData;
import com.gmail.bobason01.petmanager.model.pet.PetEntity;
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

public class PetCombatListener implements Listener {

    private final PetManager plugin;

    public PetCombatListener(PetManager plugin) {
        this.plugin = plugin;
    }

    // =================================================================
    // 1. AI TRIGGER (Owner Attacked / Pet Attacked)
    // =================================================================

    @EventHandler(priority = EventPriority.HIGH)
    public void onCombat(EntityDamageByEntityEvent event) {
        // 공격자(Damager)가 플레이어인 경우 (주인이 공격함)
        if (event.getDamager() instanceof Player) {
            handleOwnerAttack((Player) event.getDamager(), event.getEntity());
        }

        // 피해자(Victim)가 플레이어인 경우 (주인이 공격받음)
        if (event.getEntity() instanceof Player) {
            handleOwnerDefend((Player) event.getEntity(), event.getDamager());
        }

        // 피해자가 펫인 경우 (펫이 공격받음)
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
            // 공격 모드일 때만 같이 공격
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
            // 공격 모드 또는 방어 모드일 때 반격
            if (data.getAiMode() == PetAiMode.AGGRESSIVE || data.getAiMode() == PetAiMode.DEFENSIVE) {
                pet.setTarget((LivingEntity) attacker);
            }
        }
    }

    private void handlePetDefend(PetData data, LivingEntity attacker) {
        Player owner = Bukkit.getPlayer(data.getOwnerUuid());
        PetEntity pet = plugin.getPetController().getPetEntity(owner);

        if (pet != null) {
            // 펫이 맞으면, DEFENSIVE 모드일 때 반격
            if (data.getAiMode() == PetAiMode.DEFENSIVE) {
                pet.setTarget(attacker);
            }
        }
    }


    // =================================================================
    // 2. DEATH HANDLING (Corpse & Revival)
    // =================================================================

    /**
     * 펫이 주인을 공격하는 것을 무효화합니다 (팀킬 방지).
     */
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

            // 펫이 자신의 주인을 때리려고 하면 이벤트 취소
            if (petData != null && petData.getOwnerUuid().equals(victim.getUniqueId())) {
                event.setCancelled(true);
            }
        }
    }

    /**
     * [핵심] 펫이 치명적인 피해를 입었을 때 바닐라 사망 모션 방지 및 즉시 해제 처리 (늑대 시체 방지)
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPetFatalDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof LivingEntity)) return;

        PetData data = plugin.getPetController().getPetDataByEntity(event.getEntity().getUniqueId());
        if (data == null) return;

        LivingEntity petEntity = (LivingEntity) event.getEntity();

        // 이번 데미지로 체력이 0 이하가 된다면? (사망 확정 시)
        if (petEntity.getHealth() - event.getFinalDamage() <= 0) {
            // 1. 이벤트 취소 (바닐라 사망 처리 및 시체 생성 방지)
            event.setCancelled(true);

            // 2. 플러그인 내부 사망 로직 실행
            handlePetDeathLogic(data);
        }
    }

    /**
     * [백업] MythicMobs 이벤트로 사망 처리
     */
    @EventHandler
    public void onPetDeath(MythicMobDeathEvent e) {
        if (e.getMob() == null || e.getMob().getEntity() == null) return;

        PetData data = plugin.getPetController().getPetDataByEntity(e.getMob().getEntity().getBukkitEntity().getUniqueId());
        if (data != null) {
            // onPetFatalDamage에서 처리되었을 수 있으므로 중복 방지 로직은 handlePetDeathLogic 내부에 있음
            if (!data.isDead()) {
                handlePetDeathLogic(data);
            }
        }
    }

    /**
     * 공통 사망 처리 로직
     */
    private void handlePetDeathLogic(PetData data) {
        if (data.isDead()) return; // 이중 처리 방지

        Player owner = Bukkit.getPlayer(data.getOwnerUuid());
        // [수정 완료] getPetController()가 아닌 getPetDefinitionManager()를 직접 호출
        PetDefinition def = plugin.getPetDefinitionManager().getDefinition(data.getPetId());

        // 1. 쿨타임 및 상태 설정
        data.setDeathTime(System.currentTimeMillis() + (def.reviveCooldown * 1000));
        data.setSpawned(false);

        // 2. 경험치 페널티 적용
        if (def.deathPenaltyExp > 0) {
            double lost = data.getCurrentExp() * (def.deathPenaltyExp / 100.0);
            data.setCurrentExp(Math.max(0, data.getCurrentExp() - lost));
        }

        // 3. 즉시 소환 해제 (깔끔하게 증발)
        if (owner != null) {
            plugin.getPetController().despawnPet(owner);

            plugin.getLocaleManager().sendMessage(owner, "pet-died", data.getPetName(), def.reviveCooldown);

            // 사망 효과음
            try {
                owner.playSound(owner.getLocation(), Sound.ENTITY_ITEM_BREAK, 1f, 1f);
            } catch (Exception ignored) {}
        }

        plugin.getPetStorageManager().saveAllData();
    }


    // =================================================================
    // 3. Kill Credit: Owner receives rewards
    // =================================================================

    /**
     * 몬스터 사망 시: 주인에게 경험치/드랍 양도 (Kill Credit)
     */
    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        // 킬러가 없고, 마지막 데미지 원인이 펫 공격인 경우
        if (e.getEntity().getKiller() == null && e.getEntity().getLastDamageCause() instanceof EntityDamageByEntityEvent) {

            EntityDamageByEntityEvent damageEvent = (EntityDamageByEntityEvent) e.getEntity().getLastDamageCause();
            Entity damager = damageEvent.getDamager();

            // 투사체 처리
            if (damager instanceof Projectile) {
                if (((Projectile) damager).getShooter() instanceof Entity) {
                    damager = (Entity) ((Projectile) damager).getShooter();
                }
            }

            // 공격자가 펫인지 확인
            PetData data = plugin.getPetController().getPetDataByEntity(damager.getUniqueId());

            if (data != null) {
                Player owner = Bukkit.getPlayer(data.getOwnerUuid());
                if (owner != null && owner.isOnline()) {
                    // 1. 주인에게 몬스터 경험치 양도
                    int exp = e.getDroppedExp();
                    if (exp > 0) {
                        owner.giveExp(exp);
                        e.setDroppedExp(0); // 바닥 구슬 제거
                    }

                    // 2. 펫도 성장 경험치 획득 (몬스터 경험치의 50%만큼)
                    plugin.getPetController().addExp(owner, data, Math.max(1, exp * 0.5));
                }
            }
        }
    }
}