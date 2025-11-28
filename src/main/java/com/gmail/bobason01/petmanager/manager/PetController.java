package com.gmail.bobason01.petmanager.manager;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.manager.PetDefinitionManager.PetDefinition;
import com.gmail.bobason01.petmanager.model.CommandDefinition;
import com.gmail.bobason01.petmanager.model.PetAiMode;
import com.gmail.bobason01.petmanager.model.PetData;
import com.gmail.bobason01.petmanager.model.pet.PetEntity;

import com.gmail.bobason01.petmanager.utils.PetStatHelper;
import com.gmail.bobason01.petmanager.utils.StatCalculator;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.skills.placeholders.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PetController {

    private final PetManager plugin;

    // 활성화된 펫 목록 Player UUID -> PetEntity
    private final Map<UUID, PetEntity> activePets = new ConcurrentHashMap<>();

    // 엔티티 역참조 Entity UUID -> PetData
    private final Map<UUID, PetData> entityToData = new ConcurrentHashMap<>();

    // GUI 편집 중인 데이터 추적
    private final Map<UUID, PetData> editingPets = new ConcurrentHashMap<>();

    private long tickCounter = 0;

    public PetController(PetManager plugin) {
        this.plugin = plugin;
        startTask();
        registerMythicPlaceholders();
    }

    // =================================================================
    // MythicMobs Placeholders Integration
    // =================================================================

    private void registerMythicPlaceholders() {
        if (!Bukkit.getPluginManager().isPluginEnabled("MythicMobs")) return;
        registerPlaceholder("pet.damagemodifier", "DAMAGE");
        registerPlaceholder("pet.maxhealthmodifier", "HEALTH");
        registerPlaceholder("pet.speedmodifier", "SPEED");
    }

    private void registerPlaceholder(String key, String type) {
        // MythicMobs 플러그인 활성화 여부와 MythicBukkit 인스턴스 존재 여부를 확인합니다.
        if (MythicBukkit.inst() == null || MythicBukkit.inst().getPlaceholderManager() == null) return;

        MythicBukkit.inst().getPlaceholderManager().register(key, Placeholder.meta((meta, arg) -> {
            AbstractEntity abstractEntity = meta.getCaster().getEntity();
            if (abstractEntity == null) return "0";

            UUID uuid = abstractEntity.getBukkitEntity().getUniqueId();
            PetData data = entityToData.get(uuid);

            if (data == null) return "1";
            return String.valueOf(getFinalStat(data, type));
        }));
    }

    private double getFinalStat(PetData data, String type) {
        PetDefinition def = plugin.getPetDefinitionManager().getDefinition(data.getPetId());
        if (def == null) return 0.0;

        double value = 0.0;

        if (type.equals("HEALTH")) {
            value = StatCalculator.getMaxHealth(def, data);
            if (data.getEquipment() != null) for (ItemStack i : data.getEquipment().values()) if(i!=null) value += PetStatHelper.getMaxHealth(i);
        } else if (type.equals("DAMAGE")) {
            value = StatCalculator.getDamage(def, data);
            if (data.getEquipment() != null) for (ItemStack i : data.getEquipment().values()) if(i!=null) value += PetStatHelper.getAttackDamage(i);
        } else if (type.equals("SPEED")) {
            value = StatCalculator.getSpeed(def, data);
            if (data.getEquipment() != null) for (ItemStack i : data.getEquipment().values()) if(i!=null) value += PetStatHelper.getMovementSpeed(i);
        }
        return value;
    }

    // =================================================================
    // Command Logic
    // =================================================================

    /**
     * 관리자 설정 명령어커스텀 스킬를 실행합니다.
     */
    public void executePetCommand(Player player, String commandAlias) {
        PetData data = getActivePetData(player);
        if (data == null || !data.isSpawned()) {
            player.sendMessage("§c펫이 소환되어 있지 않습니다.");
            return;
        }

        PetDefinition def = plugin.getPetDefinitionManager().getDefinition(data.getPetId());

        CommandDefinition cmdDef = def.customCommands.get(commandAlias);

        if (cmdDef == null) {
            player.sendMessage("§c알 수 없는 명령어입니다: " + commandAlias);
            return;
        }

        // AI 모드 체크
        if (data.getAiMode() != cmdDef.modeRequired) {
            player.sendMessage("§c해당 명령어는 " + cmdDef.modeRequired.getDisplayName() + "에서만 사용 가능합니다.");
            return;
        }

        // 쿨타임 체크 생략 - 실제 로직은 여기에

        PetEntity entity = getPetEntity(player);
        if (entity == null) return;

        // 실행
        String replacedCmd = cmdDef.action
                .replace("%player%", player.getName())
                .replace("%petname%", data.getPetName())
                .replace("%petid%", data.getPetId());

        if (replacedCmd.startsWith("signal:")) {
            String signal = replacedCmd.replace("signal:", "").trim();
            entity.signal(signal);
            player.sendMessage("§a[Pet] §f스킬 시전: " + signal);
        } else if (replacedCmd.startsWith("console:")) {
            String cmd = replacedCmd.replace("console:", "").trim();
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
            player.sendMessage("§a[Pet] §f서버 명령 실행 완료.");
        } else if (replacedCmd.startsWith("player:")) {
            String cmd = replacedCmd.replace("player:", "").trim();
            player.performCommand(cmd);
            player.sendMessage("§a[Pet] §f플레이어 명령 실행 완료.");
        }
    }

    // =================================================================
    // World Switching FIXED
    // =================================================================

    /**
     * 월드 이동 시 호출됩니다. 모델 증발 방지
     * 기존 펫을 '즉시' 삭제하고, 3초 뒤 새 월드에 '자동 소환'합니다.
     */
    public void switchWorld(Player player, PetData data) {
        // 1. 기존 펫 즉시 제거 메시지 X
        despawnPetInternal(player, false);

        // 2. 데이터 상태 유지 재소환을 위해
        data.setSpawned(true);

        // 3. 60틱3초 후 새 월드에서 소환 예약
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) return;

            // 이동 중 소환 취소 안 했는지 재확인
            if (data.isSpawned()) {
                Location spawnLoc = player.getLocation();
                if (!spawnLoc.getChunk().isLoaded()) spawnLoc.getChunk().load(true);

                // 메시지 없이 소환
                spawnPetInternal(player, data, false);
            }
        }, 60L);
    }

    // =================================================================
    // Life Cycle
    // =================================================================

    public void spawnPet(Player player, PetData data) {
        spawnPetInternal(player, data, true);
    }

    private void spawnPetInternal(Player player, PetData data, boolean showMessage) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            try { // 두 번째 코드에서 가져온 try-catch 블록 추가 (안정성 강화)
                if (data == null) return;

                // 부활 쿨타임 체크
                if (data.isDead()) {
                    long left = (data.getDeathTime() - System.currentTimeMillis()) / 1000;
                    if (left > 0) {
                        if (showMessage) plugin.getLocaleManager().sendMessage(player, "pet-cannot-spawn-dead", data.getPetName(), left + "s");
                        return;
                    }
                    data.setDeathTime(0);
                }

                // 기존 펫이 있다면 제거
                if (activePets.containsKey(player.getUniqueId())) {
                    despawnPetInternal(player, false);
                }

                PetDefinition def = plugin.getPetDefinitionManager().getDefinition(data.getPetId());
                if (def == null) return;

                // 청크 로드 확인
                Location loc = player.getLocation();
                if (!loc.getChunk().isLoaded()) {
                    loc.getChunk().load(true);
                }

                PetEntity entity = PetFactory.createPet(player, def);

                if (entity != null) {
                    entity.spawn(loc);

                    activePets.put(player.getUniqueId(), entity);
                    if (entity.getUniqueId() != null) {
                        entityToData.put(entity.getUniqueId(), data);
                    }

                    data.setSpawned(true);
                    updateStats(player, data);

                    if (showMessage) {
                        plugin.getLocaleManager().sendMessage(player, "pet-spawned", data.getPetName());
                    }
                } else {
                    // PetFactory.createPet 실패 시 spawned 상태를 false로 재설정
                    data.setSpawned(false);
                }
            } catch (Exception e) {
                // 예외 발생 시 안전하게 spawned 상태를 false로 처리
                if (data != null) data.setSpawned(false);
            }
        });
    }

    public void despawnPet(Player player) {
        despawnPetInternal(player, true);
    }

    private void despawnPetInternal(Player player, boolean showMessage) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            PetEntity entity = activePets.remove(player.getUniqueId());
            if (entity != null) {
                if (entity.getUniqueId() != null) entityToData.remove(entity.getUniqueId());
                entity.remove();

                // data를 activePets에서 가져오지 않고, entityToData 또는 storage에서 가져와야 안전함
                // 여기서는 despawn 대상 플레이어의 활성화된 펫 데이터를 가져오는 로직을 사용합니다.
                PetData data = getPetData(player);
                String name = (data != null) ? data.getPetName() : "Pet";

                if (data != null) data.setSpawned(false);

                if (showMessage) {
                    plugin.getLocaleManager().sendMessage(player, "pet-despawned", name);
                }
            }
        });
    }

    /**
     * 최적화 플러그인 비활성화 시 전체 펫 정리 새로운 태스크 등록 없음
     */
    public void despawnAllPets() {
        Bukkit.getScheduler().runTask(plugin, () -> {
            activePets.values().forEach(PetEntity::remove);
            activePets.clear();
            entityToData.clear();
        });
    }

    // =================================================================
    // Stats & Growth
    // =================================================================

    public void addExp(Player player, PetData data, double amount) {
        if (data == null) return;
        PetDefinition def = plugin.getPetDefinitionManager().getDefinition(data.getPetId());
        if (def == null) return;

        data.setCurrentExp(data.getCurrentExp() + amount);
        plugin.getLocaleManager().sendMessage(player, "exp-gain", (int)amount);

        double req = StatCalculator.getRequiredExp(def, data.getLevel());
        while (data.getCurrentExp() >= req && data.getLevel() < def.maxLevel) {
            data.setCurrentExp(data.getCurrentExp() - req);
            data.setLevel(data.getLevel() + 1);

            data.setAvailablePoints(data.getAvailablePoints() + def.pointsPerLevel);

            req = StatCalculator.getRequiredExp(def, data.getLevel());
            plugin.getLocaleManager().sendMessage(player, "level-up", data.getPetName(), data.getLevel());
            updateStats(player, data);
        }
    }

    public void updateStats(Player player, PetData data) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (data == null) return;
            PetEntity entity = activePets.get(player.getUniqueId());
            if (entity == null) return;

            double h = getFinalStat(data, "HEALTH");
            double d = getFinalStat(data, "DAMAGE");
            double s = getFinalStat(data, "SPEED");

            entity.applyStats(h, d, s);
        });
    }

    // =================================================================
    // Core Task AI & Monitoring
    // =================================================================

    private void startTask() {
        new BukkitRunnable() {
            @Override
            public void run() {
                tickCounter++;

                for (Map.Entry<UUID, PetEntity> entry : activePets.entrySet()) {
                    Player p = Bukkit.getPlayer(entry.getKey());
                    PetEntity entity = entry.getValue();

                    if (p == null || !p.isOnline()) { despawnPet(p); continue; }

                    Location petLoc = entity.getLocation();
                    Location ownerLoc = p.getLocation();

                    if (petLoc != null && ownerLoc != null) {
                        // 1. 월드 불일치 -> switchWorld
                        if (!petLoc.getWorld().equals(ownerLoc.getWorld())) {
                            PetData d = entityToData.get(entity.getUniqueId());
                            if (d != null) switchWorld(p, d);
                            continue;
                        }

                        double dist = petLoc.distance(ownerLoc);

                        // 2. 비상 텔레포트 20칸 이상
                        if (dist > 20) {
                            entity.teleport(ownerLoc);
                        }
                        // 3. Paper API 이동 3칸 이상
                        else if (dist > 3) {
                            moveWithPaperAPI(entity, ownerLoc);
                        }
                    }

                    // 4. AI 모드 제어
                    if (entity.getUniqueId() != null) {
                        PetData data = entityToData.get(entity.getUniqueId());
                        if (data != null) {
                            if (data.getAiMode() == PetAiMode.AGGRESSIVE) {
                                if (tickCounter % 20 == 0) scanTargets(entity);
                            } else {
                                // PASSIVE/DEFENSIVE 모드: 타겟 해제하여 주인에게 복귀 유도
                                if (tickCounter % 10 == 0) clearTarget(entity);
                            }
                        }
                    }
                }

                // 5. 자동 부활
                if (tickCounter % 20 == 0) {
                    checkAutoRespawn();
                }
            }
        }.runTaskTimer(plugin, 1L, 5L); // 0.25초마다 실행
    }

    private void moveWithPaperAPI(PetEntity petEntity, Location target) {
        UUID uuid = petEntity.getUniqueId();
        if (uuid == null) return;
        Entity entity = Bukkit.getEntity(uuid);
        if (entity instanceof Mob) {
            Mob mob = (Mob) entity;
            // 이미 타겟이 설정되어 있다면 따라오기 이동은 하지 않습니다.
            if (mob.getTarget() == null) {
                // 속도 1.2
                mob.getPathfinder().moveTo(target, 1.2);
            }
        }
    }

    private void clearTarget(PetEntity petEntity) {
        UUID uuid = petEntity.getUniqueId();
        if (uuid != null) {
            Entity entity = Bukkit.getEntity(uuid);
            if (entity instanceof Mob) {
                ((Mob) entity).setTarget(null);
            }
        }
    }

    private void scanTargets(PetEntity pet) {
        // 공격 모드일 때 10x4x10 범위 내의 몬스터를 스캔하여 타겟으로 설정합니다.
        Location loc = pet.getLocation();
        if (loc == null || loc.getWorld() == null) return;

        // Pet의 소유자 확인
        PetData petData = entityToData.get(pet.getUniqueId());
        if (petData == null) return;
        Player owner = Bukkit.getPlayer(petData.getOwnerUuid());

        for (Entity e : loc.getWorld().getNearbyEntities(loc, 10, 4, 10)) {
            // 타겟이 몬스터이고, 죽지 않았으며, 소유자가 아닐 경우
            if (e instanceof Monster && !e.isDead() && (owner == null || !e.getUniqueId().equals(owner.getUniqueId()))) {
                pet.setTarget((LivingEntity) e);
                return;
            }
        }
    }

    private void checkAutoRespawn() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            // PetStorageManager에서 모든 펫 데이터를 가져와 확인합니다.
            for (PetData d : plugin.getPetStorageManager().getPets(p.getUniqueId())) {
                if (d.isDead() && System.currentTimeMillis() >= d.getDeathTime()) {
                    d.setDeathTime(0);
                    plugin.getLocaleManager().sendMessage(p, "pet-revived", d.getPetName());
                    PetDefinition def = plugin.getPetDefinitionManager().getDefinition(d.getPetId());
                    // 자동 부활 설정이 되어 있고 현재 소환된 펫이 없다면 소환합니다.
                    if (def != null && def.autoRespawn && !activePets.containsKey(p.getUniqueId())) {
                        spawnPet(p, d);
                        plugin.getLocaleManager().sendMessage(p, "pet-auto-respawned", d.getPetName());
                    }
                }
            }
        }
    }

    // --- Getters ---
    private PetData getPetData(Player p) {
        // 소환된 펫이 있다면 해당 데이터를 반환
        return plugin.getPetStorageManager().getPets(p.getUniqueId()).stream().filter(PetData::isSpawned).findFirst().orElse(null);
    }
    public PetData getActivePetData(Player p) {
        PetEntity e = activePets.get(p.getUniqueId());
        // activePets와 entityToData를 모두 사용하여 현재 활성화된 펫의 데이터를 가져옵니다.
        return (e != null && e.getUniqueId() != null) ? entityToData.get(e.getUniqueId()) : null;
    }
    public PetData getPetDataByEntity(UUID u) {
        return (u == null) ? null : entityToData.get(u);
    }
    public PetEntity getPetEntity(Player p) {
        return activePets.get(p.getUniqueId());
    }
    public void setEditingPet(Player p, PetData d) {
        editingPets.put(p.getUniqueId(), d);
    }
    public PetData getEditingPet(Player p) {
        return editingPets.get(p.getUniqueId());
    }
}