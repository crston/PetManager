package com.gmail.bobason01.petmanager.manager;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.gui.PetMenuGui;
import com.gmail.bobason01.petmanager.manager.PetDefinitionManager.PetDefinition;
import com.gmail.bobason01.petmanager.model.CommandDefinition;
import com.gmail.bobason01.petmanager.model.PetAiMode;
import com.gmail.bobason01.petmanager.model.PetData;
import com.gmail.bobason01.petmanager.model.pet.PetEntity;
import com.gmail.bobason01.petmanager.manager.PetFactory;
import com.gmail.bobason01.petmanager.utils.PetStatHelper;
import com.gmail.bobason01.petmanager.utils.StatCalculator;
import com.ticxo.modelengine.api.ModelEngineAPI;
import com.ticxo.modelengine.api.model.ModeledEntity;
import com.ticxo.modelengine.api.model.bone.manager.MountManager;
import com.ticxo.modelengine.api.mount.controller.MountControllerTypes;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.skills.placeholders.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.spigotmc.event.entity.EntityDismountEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PetController implements Listener {

    private final PetManager plugin;

    // 데이터 관리
    private final Map<UUID, PetEntity> activePets = new ConcurrentHashMap<>();
    private final Map<UUID, PetData> entityToData = new ConcurrentHashMap<>();
    private final Map<UUID, PetData> editingPets = new ConcurrentHashMap<>();

    // [Proxy] 투명 말 관리 (ModelEngine Native 탑승 불가 시 사용)
    private final Map<UUID, Horse> activeProxyMounts = new ConcurrentHashMap<>();

    // [Native] ModelEngine 자체 탑승 관리
    private final Map<UUID, UUID> activeModelEngineMounts = new ConcurrentHashMap<>(); // PlayerUUID -> PetUUID

    private final Map<UUID, Long> interactCooldown = new ConcurrentHashMap<>();
    private long tickCounter = 0;

    public PetController(PetManager plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        startSyncTask();
        registerMythicPlaceholders();
    }

    // =================================================================
    // [1] 상호작용: 클릭 및 탑승 (MCPets 로직 적용)
    // =================================================================

    // [수정] ignoreCancelled = true 제거 (쉬프트 우클릭 메뉴 작동을 위해 필수)
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPetInteract(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;

        Entity clickedEntity = event.getRightClicked();
        Player player = event.getPlayer();
        UUID playerUuid = player.getUniqueId();

        // 1. 투명 말 클릭 방지
        if (clickedEntity instanceof Horse && activeProxyMounts.containsValue(clickedEntity)) return;

        // 2. 펫 데이터 찾기
        PetData data = findPetData(clickedEntity);
        if (data == null) return;

        // 3. 주인 확인
        if (!data.getOwnerUuid().equals(playerUuid)) {
            plugin.getLocaleManager().sendMessage(player, "pet-not-owner");
            return;
        }

        // 4. 쿨타임
        long now = System.currentTimeMillis();
        if (interactCooldown.containsKey(playerUuid) && (now - interactCooldown.get(playerUuid) < 500)) return;
        interactCooldown.put(playerUuid, now);

        event.setCancelled(true);

        // 5. 로직 실행
        if (player.isSneaking()) {
            new PetMenuGui(plugin).open(player, data);
        } else {
            PetEntity petEntityWrapper = activePets.get(playerUuid);
            if (petEntityWrapper != null && petEntityWrapper.getUniqueId() != null) {
                Entity baseEntity = Bukkit.getEntity(petEntityWrapper.getUniqueId());
                if (baseEntity != null) {
                    Bukkit.getScheduler().runTask(plugin, () -> handleMount(baseEntity, player, data));
                }
            }
        }
    }

    private void handleMount(Entity petEntity, Player player, PetData data) {
        // 이미 탑승 중이면 내리기
        if (isMounted(player)) {
            dismount(player);
            return;
        }

        // 1단계: ModelEngine Native 탑승 시도 (MCPets 로직 이식)
        if (Bukkit.getPluginManager().isPluginEnabled("ModelEngine")) {
            if (tryMountModelEngine(petEntity, player, data)) {
                return; // 성공했으면 종료
            }
        }

        // 2단계: 실패 시 투명 말(Proxy) 탑승 시도 (Fallback)
        mountProxy(petEntity, player, data);
    }

    /**
     * MCPets의 setMount 로직을 기반으로 재작성된 메서드
     */
    private boolean tryMountModelEngine(Entity petEntity, Player player, PetData data) {
        try {
            // MCPets: ModeledEntity 가져오기
            ModeledEntity model = ModelEngineAPI.getModeledEntity(petEntity.getUniqueId());
            if (model == null) return false;

            // MCPets: getMountData().getMainMountManager() 사용
            if (model.getMountData() == null) return false;
            MountManager mountManager = model.getMountData().getMainMountManager();

            if (mountManager == null) return false;

            // 기존 탑승 정보 정리 (MCPets 로직)
            if (player.getVehicle() != null) {
                player.getVehicle().eject();
            }
            if (mountManager.getDriver() != null) {
                mountManager.dismountDriver();
            }

            // 탑승 시도 (Walking Controller 사용 -> WASD 지원)
            try {
                mountManager.mountDriver(player, MountControllerTypes.WALKING, mountController -> {
                    // MCPets: 설정 콜백
                    mountController.setCanDamageMount(false);
                    mountController.setCanInteractMount(false);
                });

                // 성공 처리
                activeModelEngineMounts.put(player.getUniqueId(), petEntity.getUniqueId());
                plugin.getLocaleManager().sendMessage(player, "pet-mounted", data.getPetName());
                return true;

            } catch (IllegalStateException ex) {
                // 이미 탑승 중이거나 할 때 발생
                return false;
            }

        } catch (NoClassDefFoundError | Exception e) {
            // ModelEngine이 없거나 버전이 안 맞을 때
            return false;
        }
    }

    private void mountProxy(Entity petEntity, Player player, PetData data) {
        disablePetPhysics(petEntity);

        Location spawnLoc = petEntity.getLocation().add(0, 0.5, 0);
        spawnLoc.setYaw(player.getLocation().getYaw());

        Horse dummyMount = player.getWorld().spawn(spawnLoc, Horse.class, horse -> {
            horse.setAI(true);
            horse.setTamed(true);
            horse.setOwner(player);
            horse.getInventory().setSaddle(new ItemStack(Material.SADDLE));
            horse.setAdult();
            horse.setInvisible(true);
            horse.setSilent(true);
            horse.setInvulnerable(true);
            horse.setCollidable(false);

            double statsSpeed = getFinalStat(data, "SPEED");
            double finalSpeed = 0.2 + (statsSpeed * 0.003);
            if (horse.getAttribute(Attribute.GENERIC_MOVEMENT_SPEED) != null) {
                horse.getAttribute(Attribute.GENERIC_MOVEMENT_SPEED).setBaseValue(finalSpeed);
            }
            if (horse.getAttribute(Attribute.HORSE_JUMP_STRENGTH) != null) {
                horse.getAttribute(Attribute.HORSE_JUMP_STRENGTH).setBaseValue(0.7);
            }
        });

        if (dummyMount.addPassenger(player)) {
            activeProxyMounts.put(player.getUniqueId(), dummyMount);
            plugin.getLocaleManager().sendMessage(player, "pet-mounted", data.getPetName());
        } else {
            dummyMount.remove();
            enablePetPhysics(petEntity);
        }
    }

    // =================================================================
    // [2] 하차 로직 (MCPets dismount 로직 반영)
    // =================================================================

    private boolean isMounted(Player player) {
        return activeProxyMounts.containsKey(player.getUniqueId()) || activeModelEngineMounts.containsKey(player.getUniqueId());
    }

    private void dismount(Player player) {
        // Proxy 하차
        if (activeProxyMounts.containsKey(player.getUniqueId())) {
            Horse mount = activeProxyMounts.remove(player.getUniqueId());
            if (mount != null) {
                mount.removePassenger(player);
                mount.remove();
            }
            restorePetState(player);
        }

        // ModelEngine Native 하차 (MCPets 로직 반영)
        if (activeModelEngineMounts.containsKey(player.getUniqueId())) {
            UUID petUuid = activeModelEngineMounts.remove(player.getUniqueId());

            if (Bukkit.getPluginManager().isPluginEnabled("ModelEngine")) {
                try {
                    ModeledEntity model = ModelEngineAPI.getModeledEntity(petUuid);
                    if (model != null && model.getMountData() != null) {
                        MountManager mountManager = model.getMountData().getMainMountManager();
                        if (mountManager != null) {
                            mountManager.dismountDriver(); // 드라이버 하차
                            mountManager.dismountRider(player); // 혹시 모를 승객 하차
                        }
                    }
                } catch (Exception ignored) {}
            }
        }

        PetData data = getPetData(player);
        if (data != null) {
            plugin.getLocaleManager().sendMessage(player, "pet-unmounted", data.getPetName());
        }
    }

    private void restorePetState(Player player) {
        PetEntity petEntity = activePets.get(player.getUniqueId());
        if (petEntity != null && petEntity.getUniqueId() != null) {
            Entity entity = Bukkit.getEntity(petEntity.getUniqueId());
            if (entity != null) {
                entity.teleport(player.getLocation());
                enablePetPhysics(entity);
            }
        }
    }

    @EventHandler
    public void onDismount(EntityDismountEvent event) {
        if (event.getEntity() instanceof Player player) {
            if (activeProxyMounts.containsKey(player.getUniqueId())) {
                Horse mount = activeProxyMounts.get(player.getUniqueId());
                if (event.getDismounted().equals(mount)) {
                    Bukkit.getScheduler().runTask(plugin, () -> dismount(player));
                }
            }
            else if (activeModelEngineMounts.containsKey(player.getUniqueId())) {
                Bukkit.getScheduler().runTask(plugin, () -> dismount(player));
            }
        }
    }

    // =================================================================
    // [3] 동기화 태스크 (Proxy 사용 시에만 작동)
    // =================================================================

    private void startSyncTask() {
        new BukkitRunnable() {
            @Override
            public void run() {
                tickCounter++;
                for (Map.Entry<UUID, PetEntity> entry : activePets.entrySet()) {
                    Player p = Bukkit.getPlayer(entry.getKey());
                    PetEntity petEntity = entry.getValue();

                    if (p == null || !p.isOnline() || petEntity == null || petEntity.getUniqueId() == null) continue;

                    Entity realPet = Bukkit.getEntity(petEntity.getUniqueId());
                    if (realPet == null || !realPet.isValid()) continue;

                    // ModelEngine Native 탑승 중이면 동기화 로직 패스 (ModelEngine이 알아서 함)
                    if (activeModelEngineMounts.containsKey(p.getUniqueId())) {
                        continue;
                    }

                    // Proxy(투명 말) 탑승 중
                    Horse dummyMount = activeProxyMounts.get(p.getUniqueId());
                    if (dummyMount != null && dummyMount.isValid()) {
                        Location targetLoc = dummyMount.getLocation();
                        float yaw = targetLoc.getYaw();

                        if (realPet instanceof LivingEntity living) {
                            living.setRotation(yaw, 0);
                        }
                        realPet.teleport(targetLoc);
                        disablePetPhysics(realPet);
                    } else {
                        // 탑승 아님: 잔여 정리 및 일반 AI
                        if (activeProxyMounts.containsKey(p.getUniqueId())) {
                            activeProxyMounts.remove(p.getUniqueId());
                            enablePetPhysics(realPet);
                        }
                        handleNormalAI(p, petEntity, realPet);
                    }
                }
                if (tickCounter % 20 == 0) checkAutoRespawn();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    // =================================================================
    // Utility Methods
    // =================================================================

    private PetData findPetData(Entity entity) {
        if (entityToData.containsKey(entity.getUniqueId())) {
            return entityToData.get(entity.getUniqueId());
        }
        if (Bukkit.getPluginManager().isPluginEnabled("ModelEngine")) {
            try {
                ModeledEntity model = ModelEngineAPI.getModeledEntity(entity.getUniqueId());
                if (model != null) {
                    Object base = model.getBase().getOriginal();
                    if (base instanceof Entity) {
                        return entityToData.get(((Entity) base).getUniqueId());
                    }
                }
            } catch (Exception ignored) {}
        }
        return null;
    }

    private void disablePetPhysics(Entity entity) {
        if (entity instanceof Mob mob) { mob.setAware(false); mob.setTarget(null); }
        if (entity instanceof LivingEntity living) living.setCollidable(false);
    }

    private void enablePetPhysics(Entity entity) {
        if (entity instanceof Mob mob) mob.setAware(true);
        if (entity instanceof LivingEntity living) living.setCollidable(true);
    }

    private void handleNormalAI(Player p, PetEntity petEntity, Entity realPet) {
        Location petLoc = realPet.getLocation();
        Location ownerLoc = p.getLocation();
        if (realPet instanceof LivingEntity living && !living.isCollidable()) enablePetPhysics(realPet);
        if (petLoc == null || ownerLoc == null || !petLoc.getWorld().equals(ownerLoc.getWorld())) {
            realPet.teleport(ownerLoc);
            return;
        }
        double dist = petLoc.distance(ownerLoc);
        if (dist > 20) realPet.teleport(ownerLoc);
        else if (dist > 3) moveWithPaperAPI(petEntity, ownerLoc);

        if (tickCounter % 5 == 0 && realPet instanceof LivingEntity) {
            if (petEntity.getUniqueId() == null) return;
            PetData data = entityToData.get(petEntity.getUniqueId());
            if (data != null && data.getAiMode() == PetAiMode.AGGRESSIVE) scanTargets(petEntity);
            else clearTarget(petEntity);
        }
    }

    public void teleportPetToOwner(Player player) {
        PetEntity pet = activePets.get(player.getUniqueId());
        if (pet != null && pet.getUniqueId() != null && pet.isSpawned()) {
            pet.teleport(player.getLocation());
        }
    }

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

    public void executePetCommand(Player player, String commandAlias) {
        PetData data = getActivePetData(player);
        if (data == null || !data.isSpawned()) {
            plugin.getLocaleManager().sendMessage(player, "command-pet-not-spawned");
            return;
        }
        PetDefinition def = plugin.getPetDefinitionManager().getDefinition(data.getPetId());
        CommandDefinition cmdDef = def.customCommands.get(commandAlias);
        if (cmdDef == null || data.getAiMode() != cmdDef.modeRequired) return;

        PetEntity entity = getPetEntity(player);
        if (entity == null) return;
        String action = cmdDef.action.replace("%player%", player.getName()).replace("%petname%", data.getPetName()).replace("%petid%", data.getPetId());
        if (action.startsWith("signal:")) entity.signal(action.replace("signal:", "").trim());
        else if (action.startsWith("console:")) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), action.replace("console:", "").trim());
        else if (action.startsWith("player:")) player.performCommand(action.replace("player:", "").trim());
    }

    public void updateStats(Player player, PetData data) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (data == null) return;
            PetEntity entity = activePets.get(player.getUniqueId());
            if (entity != null) entity.applyStats(getFinalStat(data, "HEALTH"), getFinalStat(data, "DAMAGE"), getFinalStat(data, "SPEED"));
        });
    }

    private void moveWithPaperAPI(PetEntity petEntity, Location target) {
        if (petEntity.getUniqueId() == null) return;
        Entity entity = Bukkit.getEntity(petEntity.getUniqueId());
        if (entity instanceof Mob mob && mob.getTarget() == null) mob.getPathfinder().moveTo(target, 1.2);
    }
    private void clearTarget(PetEntity petEntity) {
        if (petEntity.getUniqueId() == null) return;
        Entity entity = Bukkit.getEntity(petEntity.getUniqueId());
        if (entity instanceof Mob mob) mob.setTarget(null);
    }
    private void scanTargets(PetEntity pet) {
        if (pet.getUniqueId() == null) return;
        Location loc = pet.getLocation();
        if (loc == null || loc.getWorld() == null) return;
        PetData petData = entityToData.get(pet.getUniqueId());
        if (petData == null) return;
        Player owner = Bukkit.getPlayer(petData.getOwnerUuid());
        for (Entity e : loc.getWorld().getNearbyEntities(loc, 10, 4, 10)) {
            if (e instanceof Monster && !e.isDead() && (owner == null || !e.getUniqueId().equals(owner.getUniqueId()))) {
                pet.setTarget((LivingEntity) e);
                return;
            }
        }
    }
    private void checkAutoRespawn() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            for (PetData d : plugin.getPetStorageManager().getPets(p.getUniqueId())) {
                if (d.isDead() && System.currentTimeMillis() >= d.getDeathTime()) {
                    d.setDeathTime(0);
                    PetDefinition def = plugin.getPetDefinitionManager().getDefinition(d.getPetId());
                    if (def != null && def.autoRespawn && !activePets.containsKey(p.getUniqueId())) spawnPet(p, d);
                }
            }
        }
    }

    public void setEditingPet(Player p, PetData d) { editingPets.put(p.getUniqueId(), d); }
    public PetData getEditingPet(Player p) { return editingPets.get(p.getUniqueId()); }
    private PetData getPetData(Player p) { return plugin.getPetStorageManager().getPets(p.getUniqueId()).stream().filter(PetData::isSpawned).findFirst().orElse(null); }
    public PetData getActivePetData(Player p) {
        PetEntity e = activePets.get(p.getUniqueId());
        return (e != null && e.getUniqueId() != null) ? entityToData.get(e.getUniqueId()) : getPetData(p);
    }
    public PetData getPetDataByEntity(UUID u) { return (u == null) ? null : entityToData.get(u); }
    public PetEntity getPetEntity(Player p) { return activePets.get(p.getUniqueId()); }

    public void spawnPet(Player player, PetData data) { spawnPetInternal(player, data, true); }
    private void spawnPetInternal(Player player, PetData data, boolean show) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            try {
                if (data == null || data.isDead()) return;
                if (activePets.containsKey(player.getUniqueId())) {
                    despawnPetInternal(player, false);
                }

                PetDefinition def = plugin.getPetDefinitionManager().getDefinition(data.getPetId());
                if (def == null) return;

                Location loc = player.getLocation();
                PetEntity entity = PetFactory.createPet(player, def);

                if (entity != null) {
                    entity.spawn(loc);
                    activePets.put(player.getUniqueId(), entity);

                    if (entity.getUniqueId() != null) {
                        entityToData.put(entity.getUniqueId(), data);
                    } else {
                        Bukkit.getScheduler().runTaskLater(plugin, () -> {
                            if (entity.getUniqueId() != null) entityToData.put(entity.getUniqueId(), data);
                        }, 2L);
                    }

                    data.setSpawned(true);
                    updateStats(player, data);
                    if (show) plugin.getLocaleManager().sendMessage(player, "pet-spawned", data.getPetName());
                }
            } catch (Exception e) { e.printStackTrace(); }
        });
    }

    public void despawnPet(Player player) { despawnPetInternal(player, true); }
    private void despawnPetInternal(Player player, boolean show) {
        dismount(player); // 하차 먼저
        Bukkit.getScheduler().runTask(plugin, () -> {
            PetEntity entity = activePets.remove(player.getUniqueId());
            if (entity != null) {
                if (entity.getUniqueId() != null) entityToData.remove(entity.getUniqueId());
                entity.remove();
                PetData data = getPetData(player);
                if (data != null) data.setSpawned(false);
                if (show) plugin.getLocaleManager().sendMessage(player, "pet-despawned", (data != null ? data.getPetName() : "Pet"));
            }
        });
    }

    public void despawnAllPets() {
        for (Horse h : activeProxyMounts.values()) if(h != null) h.remove();
        activeProxyMounts.clear();
        for (PetEntity p : activePets.values()) try { p.remove(); } catch (Exception ignored) {}
        activePets.clear();
        entityToData.clear();
        activeModelEngineMounts.clear();
    }

    public void switchWorld(Player player, PetData data) {
        despawnPetInternal(player, false);
        data.setSpawned(true);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline() && data.isSpawned()) spawnPetInternal(player, data, false);
        }, 15L);
    }

    private void registerMythicPlaceholders() {
        if (!Bukkit.getPluginManager().isPluginEnabled("MythicMobs")) return;
        if (MythicBukkit.inst() == null || MythicBukkit.inst().getPlaceholderManager() == null) return;
        registerPlaceholder("pet.damagemodifier", "DAMAGE");
        registerPlaceholder("pet.maxhealthmodifier", "HEALTH");
        registerPlaceholder("pet.speedmodifier", "SPEED");
        registerPlaceholder("pet.powermodifier", "POWER");
    }

    private void registerPlaceholder(String key, String type) {
        MythicBukkit.inst().getPlaceholderManager().register(key, Placeholder.meta((meta, arg) -> {
            if (meta.getCaster().getEntity() == null) return "0";
            UUID uuid = meta.getCaster().getEntity().getBukkitEntity().getUniqueId();
            PetData data = entityToData.get(uuid);
            if (data == null) return "1";
            return String.valueOf(getFinalStat(data, type));
        }));
    }

    // [수정] public으로 변경하여 GUI에서 호출 가능하도록 함
    public double getFinalStat(PetData data, String type) {
        PetDefinition def = plugin.getPetDefinitionManager().getDefinition(data.getPetId());
        if (def == null) return 0.0;
        double value = 0.0;
        if (type.equals("HEALTH")) value = StatCalculator.getMaxHealth(def, data);
        else if (type.equals("DAMAGE")) value = StatCalculator.getDamage(def, data);
        else if (type.equals("SPEED")) value = StatCalculator.getSpeed(def, data);
        else if (type.equals("POWER")) value = (StatCalculator.getDamage(def, data) * 0.3) + (data.getLevel() * 1.5);

        if (data.getEquipment() != null) {
            for (ItemStack i : data.getEquipment().values()) {
                if (i != null) {
                    if (type.equals("HEALTH")) value += PetStatHelper.getMaxHealth(i);
                    else if (type.equals("DAMAGE")) value += PetStatHelper.getAttackDamage(i);
                    else if (type.equals("SPEED")) value += PetStatHelper.getMovementSpeed(i);
                }
            }
        }
        return value;
    }
}