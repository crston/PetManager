package com.gmail.bobason01.petmanager.manager;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.manager.PetDefinitionManager.PetDefinition;
import com.gmail.bobason01.petmanager.model.CommandDefinition;
import com.gmail.bobason01.petmanager.model.PetAiMode;
import com.gmail.bobason01.petmanager.model.PetData;
import com.gmail.bobason01.petmanager.model.pet.PetEntity;
import com.gmail.bobason01.petmanager.utils.PetStatHelper;
import com.gmail.bobason01.petmanager.utils.StatCalculator;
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

    // 활성화된 펫 엔티티 관리 (Player UUID -> PetEntity)
    private final Map<UUID, PetEntity> activePets = new ConcurrentHashMap<>();

    // 엔티티 UUID로 PetData 역참조 (Entity UUID -> PetData)
    private final Map<UUID, PetData> entityToData = new ConcurrentHashMap<>();

    // GUI 수정 중인 펫 데이터 추적
    private final Map<UUID, PetData> editingPets = new ConcurrentHashMap<>();

    private long tickCounter = 0;

    public PetController(PetManager plugin) {
        this.plugin = plugin;
        startTask();
        registerMythicPlaceholders();
    }

    // =================================================================
    // MythicMobs Placeholders
    // =================================================================

    private void registerMythicPlaceholders() {
        if (!Bukkit.getPluginManager().isPluginEnabled("MythicMobs")) return;
        if (MythicBukkit.inst() == null || MythicBukkit.inst().getPlaceholderManager() == null) return;

        registerPlaceholder("pet.damagemodifier", "DAMAGE");
        registerPlaceholder("pet.maxhealthmodifier", "HEALTH");
        registerPlaceholder("pet.speedmodifier", "SPEED");
    }

    private void registerPlaceholder(String key, String type) {
        MythicBukkit.inst().getPlaceholderManager().register(key, Placeholder.meta((meta, arg) -> {
            if (meta.getCaster().getEntity() == null) return "0";
            UUID uuid = meta.getCaster().getEntity().getBukkitEntity().getUniqueId();
            PetData data = entityToData.get(uuid);

            if (data == null) return "1"; // 데이터가 없으면 배율 1 (기본값)
            return String.valueOf(getFinalStat(data, type));
        }));
    }

    private double getFinalStat(PetData data, String type) {
        PetDefinition def = plugin.getPetDefinitionManager().getDefinition(data.getPetId());
        if (def == null) return 0.0;

        double value = 0.0;

        if (type.equals("HEALTH")) {
            value = StatCalculator.getMaxHealth(def, data);
            if (data.getEquipment() != null) {
                for (ItemStack i : data.getEquipment().values()) {
                    if (i != null) value += PetStatHelper.getMaxHealth(i);
                }
            }
        } else if (type.equals("DAMAGE")) {
            value = StatCalculator.getDamage(def, data);
            if (data.getEquipment() != null) {
                for (ItemStack i : data.getEquipment().values()) {
                    if (i != null) value += PetStatHelper.getAttackDamage(i);
                }
            }
        } else if (type.equals("SPEED")) {
            value = StatCalculator.getSpeed(def, data);
            if (data.getEquipment() != null) {
                for (ItemStack i : data.getEquipment().values()) {
                    if (i != null) value += PetStatHelper.getMovementSpeed(i);
                }
            }
        }
        return value;
    }

    // =================================================================
    // Command Logic
    // =================================================================

    public void executePetCommand(Player player, String commandAlias) {
        PetData data = getActivePetData(player);
        if (data == null || !data.isSpawned()) {
            plugin.getLocaleManager().sendMessage(player, "command-pet-not-spawned");
            return;
        }

        PetDefinition def = plugin.getPetDefinitionManager().getDefinition(data.getPetId());
        CommandDefinition cmdDef = def.customCommands.get(commandAlias);

        if (cmdDef == null) {
            plugin.getLocaleManager().sendMessage(player, "command-unknown");
            return;
        }

        // AI 모드 요구사항 체크
        if (data.getAiMode() != cmdDef.modeRequired) {
            String modeName = plugin.getLocaleManager().getMessage(player.getLocale(), cmdDef.modeRequired.getNameKey());
            plugin.getLocaleManager().sendMessage(player, "command-skill-mode-error", modeName);
            return;
        }

        PetEntity entity = getPetEntity(player);
        if (entity == null) return;

        // 명령어 치환 (%player%, %petname%)
        String replacedCmd = cmdDef.action
                .replace("%player%", player.getName())
                .replace("%petname%", data.getPetName())
                .replace("%petid%", data.getPetId());

        if (replacedCmd.startsWith("signal:")) {
            String signal = replacedCmd.replace("signal:", "").trim();
            entity.signal(signal);
            plugin.getLocaleManager().sendMessage(player, "command-skill-cast", signal);
        } else if (replacedCmd.startsWith("console:")) {
            String cmd = replacedCmd.replace("console:", "").trim();
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
            plugin.getLocaleManager().sendMessage(player, "command-skill-console");
        } else if (replacedCmd.startsWith("player:")) {
            String cmd = replacedCmd.replace("player:", "").trim();
            player.performCommand(cmd);
            plugin.getLocaleManager().sendMessage(player, "command-skill-player");
        }
    }

    // =================================================================
    // Teleport & World Switching Logic
    // =================================================================

    /**
     * 같은 월드 내에서 펫이 멀어졌을 때 강제로 소환합니다.
     */
    public void teleportPetToOwner(Player player) {
        PetEntity pet = activePets.get(player.getUniqueId());
        if (pet != null && pet.isSpawned()) {
            pet.teleport(player.getLocation());
        }
    }

    /**
     * 월드 이동 시 호출됩니다.
     * 기존 펫을 '완전히 삭제'하고, 새 월드에 '재소환'하여 ModelEngine/MythicMobs 버그를 방지합니다.
     */
    public void switchWorld(Player player, PetData data) {
        // 1. 기존 펫 즉시 제거 (소환 해제 메시지 없음)
        PetEntity oldEntity = activePets.remove(player.getUniqueId());
        if (oldEntity != null) {
            if (oldEntity.getUniqueId() != null) entityToData.remove(oldEntity.getUniqueId());
            oldEntity.remove(); // 엔티티 증발
        }

        // 2. 데이터 상태는 '소환됨' 유지 (재소환을 위해)
        data.setSpawned(true);

        // 3. 15틱(약 0.75초) 후 새 월드에서 재소환 시도
        // 딜레이를 주는 이유: 플레이어의 월드 로딩이 완전히 끝난 후 소환해야 안전함
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) return;

            // 플레이어 주변 청크 로드 확인
            Location spawnLoc = player.getLocation();
            if (!spawnLoc.getChunk().isLoaded()) spawnLoc.getChunk().load(true);

            // 펫 소환 (메시지 없이)
            if (data.isSpawned()) {
                spawnPetInternal(player, data, false);
            }
        }, 15L);
    }

    // =================================================================
    // Spawn & Despawn Logic
    // =================================================================

    public void spawnPet(Player player, PetData data) {
        spawnPetInternal(player, data, true);
    }

    private void spawnPetInternal(Player player, PetData data, boolean showMessage) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            try {
                if (data == null) return;

                // 부활 쿨타임 체크
                if (data.isDead()) {
                    long left = (data.getDeathTime() - System.currentTimeMillis()) / 1000;
                    if (left > 0) {
                        if (showMessage) plugin.getLocaleManager().sendMessage(player, "pet-cannot-spawn-dead", data.getPetName(), left);
                        return;
                    }
                    data.setDeathTime(0);
                }

                // 이미 소환된 펫이 있다면 정리
                if (activePets.containsKey(player.getUniqueId())) {
                    despawnPetInternal(player, false);
                }

                PetDefinition def = plugin.getPetDefinitionManager().getDefinition(data.getPetId());
                if (def == null) return;

                Location loc = player.getLocation();
                if (!loc.getChunk().isLoaded()) {
                    loc.getChunk().load(true);
                }

                // 펫 엔티티 생성
                PetEntity entity = PetFactory.createPet(player, def);

                if (entity != null) {
                    entity.spawn(loc);

                    activePets.put(player.getUniqueId(), entity);

                    // UUID 등록 (비동기 생성 등으로 즉시 UUID가 없을 경우 대비)
                    if (entity.getUniqueId() != null) {
                        entityToData.put(entity.getUniqueId(), data);
                    } else {
                        Bukkit.getScheduler().runTaskLater(plugin, () -> {
                            if (entity.getUniqueId() != null) entityToData.put(entity.getUniqueId(), data);
                        }, 5L);
                    }

                    data.setSpawned(true);
                    updateStats(player, data);

                    if (showMessage) {
                        plugin.getLocaleManager().sendMessage(player, "pet-spawned", data.getPetName());
                    }
                } else {
                    data.setSpawned(false);
                }
            } catch (Exception e) {
                if (data != null) data.setSpawned(false);
                e.printStackTrace();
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
     * [중요] 플러그인 비활성화(onDisable) 시 호출됩니다.
     * 이때는 스케줄러(runTask)를 사용할 수 없으므로, 즉시 동기(Synchronous) 방식으로 처리합니다.
     */
    public void despawnAllPets() {
        for (PetEntity pet : activePets.values()) {
            try {
                pet.remove(); // 엔티티 즉시 삭제
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        activePets.clear();
        entityToData.clear();

        // 모든 온라인 플레이어의 데이터 상태를 '소환 해제'로 변경
        for (Player p : Bukkit.getOnlinePlayers()) {
            PetData data = getPetData(p);
            if (data != null) {
                data.setSpawned(false);
            }
        }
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
    // Core Task: AI, Movement, World Check
    // =================================================================

    private void startTask() {
        new BukkitRunnable() {
            @Override
            public void run() {
                tickCounter++;

                for (Map.Entry<UUID, PetEntity> entry : activePets.entrySet()) {
                    Player p = Bukkit.getPlayer(entry.getKey());
                    PetEntity entity = entry.getValue();

                    // 1. 플레이어 오프라인 처리
                    if (p == null || !p.isOnline()) {
                        despawnPetInternal(p, false);
                        continue;
                    }

                    Location petLoc = entity.getLocation();
                    Location ownerLoc = p.getLocation();

                    // 위치 정보가 없으면 스킵
                    if (petLoc == null || ownerLoc == null) continue;

                    // 2. 월드가 다른 경우 -> 재소환 (switchWorld)
                    if (!petLoc.getWorld().equals(ownerLoc.getWorld())) {
                        PetData d = entityToData.get(entity.getUniqueId());
                        // 데이터 연결이 끊긴 경우 activePets 기준으로 다시 찾음
                        if (d == null) d = getActivePetData(p);

                        if (d != null && d.isSpawned()) {
                            switchWorld(p, d);
                        }
                        continue; // 이동 중에는 거리 계산 로직 스킵
                    }

                    // 3. 거리 계산 및 이동 로직
                    double dist = petLoc.distance(ownerLoc);

                    // 20칸 이상: 강제 텔레포트
                    if (dist > 20) {
                        entity.teleport(ownerLoc);
                    }
                    // 3칸 이상: 따라가기 (PaperAPI Pathfinding)
                    else if (dist > 3) {
                        moveWithPaperAPI(entity, ownerLoc);
                    }

                    // 4. AI 모드 제어 (우선순위 확보를 위해 주기적으로 호출)
                    if (entity.getUniqueId() != null) {
                        PetData data = entityToData.get(entity.getUniqueId());
                        if (data != null) {
                            if (data.getAiMode() == PetAiMode.AGGRESSIVE) {
                                // 공격 모드: 5틱마다 타겟 스캔 (MythicMobs AI 오버라이드)
                                if (tickCounter % 5 == 0) scanTargets(entity);
                            } else {
                                // 수동/방어 모드: 5틱마다 타겟 해제 (따라오기 집중)
                                if (tickCounter % 5 == 0) clearTarget(entity);
                            }
                        }
                    }
                }

                // 5. 자동 부활 체크 (1초마다)
                if (tickCounter % 20 == 0) {
                    checkAutoRespawn();
                }
            }
        }.runTaskTimer(plugin, 1L, 5L); // 0.25초(5틱)마다 실행
    }

    private void moveWithPaperAPI(PetEntity petEntity, Location target) {
        UUID uuid = petEntity.getUniqueId();
        if (uuid == null) return;
        Entity entity = Bukkit.getEntity(uuid);
        if (entity instanceof Mob) {
            Mob mob = (Mob) entity;
            // 타겟이 없을 때만 주인 따라가기 수행
            if (mob.getTarget() == null) {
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
        Location loc = pet.getLocation();
        if (loc == null || loc.getWorld() == null) return;

        PetData petData = entityToData.get(pet.getUniqueId());
        if (petData == null) return;
        Player owner = Bukkit.getPlayer(petData.getOwnerUuid());

        // 반경 10칸 내의 몬스터 탐색
        for (Entity e : loc.getWorld().getNearbyEntities(loc, 10, 4, 10)) {
            // 몬스터이고, 죽지 않았으며, 주인이 아닌 경우
            if (e instanceof Monster && !e.isDead() && (owner == null || !e.getUniqueId().equals(owner.getUniqueId()))) {
                pet.setTarget((LivingEntity) e);
                return; // 한 마리 찾으면 즉시 타겟 설정 후 종료
            }
        }
    }

    private void checkAutoRespawn() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            for (PetData d : plugin.getPetStorageManager().getPets(p.getUniqueId())) {
                if (d.isDead() && System.currentTimeMillis() >= d.getDeathTime()) {
                    d.setDeathTime(0);
                    plugin.getLocaleManager().sendMessage(p, "pet-revived", d.getPetName());

                    PetDefinition def = plugin.getPetDefinitionManager().getDefinition(d.getPetId());
                    // 자동 부활 설정이 켜져 있고, 현재 소환된 펫이 없다면 소환
                    if (def != null && def.autoRespawn && !activePets.containsKey(p.getUniqueId())) {
                        spawnPet(p, d);
                        plugin.getLocaleManager().sendMessage(p, "pet-auto-respawned", d.getPetName());
                    }
                }
            }
        }
    }

    // =================================================================
    // Getters & Setters
    // =================================================================

    private PetData getPetData(Player p) {
        return plugin.getPetStorageManager().getPets(p.getUniqueId()).stream()
                .filter(PetData::isSpawned)
                .findFirst()
                .orElse(null);
    }

    public PetData getActivePetData(Player p) {
        PetEntity e = activePets.get(p.getUniqueId());
        if (e != null && e.getUniqueId() != null) return entityToData.get(e.getUniqueId());
        return getPetData(p);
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