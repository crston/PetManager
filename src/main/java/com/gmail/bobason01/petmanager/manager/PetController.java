package com.gmail.bobason01.petmanager.manager;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.gui.PetMenuGui;
import com.gmail.bobason01.petmanager.manager.PetDefinitionManager.PetDefinition;
import com.gmail.bobason01.petmanager.model.CommandDefinition;
import com.gmail.bobason01.petmanager.model.PetAiMode;
import com.gmail.bobason01.petmanager.model.PetData;
import com.gmail.bobason01.petmanager.model.pet.MythicMobPet;
import com.gmail.bobason01.petmanager.model.pet.PetEntity;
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
import org.bukkit.attribute.AttributeInstance;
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

    private static final long AI_INTERVAL = 10L;
    private static final long SCAN_INTERVAL = 20L;
    private static final long RESPAWN_INTERVAL = 40L;
    private static final double FOLLOW_SQ = 9.0;      // 3 blocks
    private static final double TELEPORT_SQ = 400.0;  // 20 blocks
    private static final double MELEE_RANGE_SQ = 49.0; // 7 blocks (ModelEngine offset)

    /** Set while Mythic is spawning so Health/Damage placeholders resolve to real pet stats. */
    private static final ThreadLocal<PetData> SPAWNING_PET = new ThreadLocal<>();

    private final PetManager plugin;
    private final Map<UUID, PetEntity> activePets = new ConcurrentHashMap<>();
    private final Map<UUID, PetData> entityToData = new ConcurrentHashMap<>();
    private final Map<UUID, PetData> editingPets = new ConcurrentHashMap<>();
    private final Map<UUID, Horse> activeProxyMounts = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> activeModelEngineMounts = new ConcurrentHashMap<>();
    private final Map<UUID, Long> interactCooldown = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastMeleeMs = new ConcurrentHashMap<>();
    /** pet entity UUID -> combat target UUID (Bukkit Mob#getTarget is unreliable on CAT/PIG) */
    private final Map<UUID, UUID> combatTargets = new ConcurrentHashMap<>();

    private final boolean modelEngineEnabled;
    private long tickCounter = 0;

    public PetController(PetManager plugin) {
        this.plugin = plugin;
        this.modelEngineEnabled = Bukkit.getPluginManager().isPluginEnabled("ModelEngine");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        startSyncTask();
        registerMythicPlaceholders();
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPetInteract(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;

        Entity clickedEntity = event.getRightClicked();
        Player player = event.getPlayer();
        UUID playerUuid = player.getUniqueId();

        if (clickedEntity instanceof Horse horse && activeProxyMounts.get(playerUuid) == horse) return;

        PetData data = findPetData(clickedEntity);
        if (data == null) return;
        if (!data.getOwnerUuid().equals(playerUuid)) {
            plugin.getLocaleManager().sendMessage(player, "pet-not-owner");
            return;
        }

        long now = System.currentTimeMillis();
        Long last = interactCooldown.get(playerUuid);
        if (last != null && now - last < 500) return;
        interactCooldown.put(playerUuid, now);

        event.setCancelled(true);

        if (player.isSneaking()) {
            new PetMenuGui(plugin).open(player, data);
            return;
        }

        PetEntity petEntityWrapper = activePets.get(playerUuid);
        if (petEntityWrapper == null) return;
        Entity baseEntity = petEntityWrapper.getBukkitEntity();
        if (baseEntity != null) {
            Bukkit.getScheduler().runTask(plugin, () -> handleMount(baseEntity, player, data));
        }
    }

    private void handleMount(Entity petEntity, Player player, PetData data) {
        if (isMounted(player)) {
            dismount(player, true);
            return;
        }
        if (modelEngineEnabled && tryMountModelEngine(petEntity, player, data)) return;
        mountProxy(petEntity, player, data);
    }

    private boolean tryMountModelEngine(Entity petEntity, Player player, PetData data) {
        try {
            ModeledEntity model = ModelEngineAPI.getModeledEntity(petEntity.getUniqueId());
            if (model == null || model.getMountData() == null) return false;
            MountManager mountManager = model.getMountData().getMainMountManager();
            if (mountManager == null) return false;

            if (player.getVehicle() != null) player.getVehicle().eject();
            if (mountManager.getDriver() != null) mountManager.dismountDriver();

            try {
                mountManager.mountDriver(player, MountControllerTypes.WALKING, mountController -> {
                    mountController.setCanDamageMount(false);
                    mountController.setCanInteractMount(false);
                });
                activeModelEngineMounts.put(player.getUniqueId(), petEntity.getUniqueId());
                plugin.getLocaleManager().sendMessage(player, "pet-mounted", data.getPetName());
                return true;
            } catch (IllegalStateException ex) {
                return false;
            }
        } catch (NoClassDefFoundError | Exception e) {
            return false;
        }
    }

    private void mountProxy(Entity petEntity, Player player, PetData data) {
        disablePetPhysics(petEntity);
        Location spawnLoc = petEntity.getLocation().add(0, 0.5, 0);
        spawnLoc.setYaw(player.getLocation().getYaw());

        double statsSpeed = getFinalStat(data, "SPEED");
        double finalSpeed = 0.2 + (statsSpeed * 0.003);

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
            AttributeInstance spd = horse.getAttribute(Attribute.GENERIC_MOVEMENT_SPEED);
            if (spd != null) spd.setBaseValue(finalSpeed);
            AttributeInstance jump = horse.getAttribute(Attribute.HORSE_JUMP_STRENGTH);
            if (jump != null) jump.setBaseValue(0.7);
        });

        if (dummyMount.addPassenger(player)) {
            activeProxyMounts.put(player.getUniqueId(), dummyMount);
            plugin.getLocaleManager().sendMessage(player, "pet-mounted", data.getPetName());
        } else {
            dummyMount.remove();
            enablePetPhysics(petEntity);
        }
    }

    private boolean isMounted(Player player) {
        UUID id = player.getUniqueId();
        return activeProxyMounts.containsKey(id) || activeModelEngineMounts.containsKey(id);
    }

    private void dismount(Player player, boolean showMessage) {
        UUID id = player.getUniqueId();
        boolean wasMounted = activeProxyMounts.containsKey(id) || activeModelEngineMounts.containsKey(id);

        Horse mount = activeProxyMounts.remove(id);
        if (mount != null) {
            mount.removePassenger(player);
            mount.remove();
            restorePetState(player);
        }

        UUID petUuid = activeModelEngineMounts.remove(id);
        if (petUuid != null && modelEngineEnabled) {
            try {
                ModeledEntity model = ModelEngineAPI.getModeledEntity(petUuid);
                if (model != null && model.getMountData() != null) {
                    MountManager mountManager = model.getMountData().getMainMountManager();
                    if (mountManager != null) {
                        mountManager.dismountDriver();
                        mountManager.dismountRider(player);
                    }
                }
            } catch (Exception ignored) {
            }
        }

        if (showMessage && wasMounted) {
            PetData data = getActivePetData(player);
            if (data != null) plugin.getLocaleManager().sendMessage(player, "pet-unmounted", data.getPetName());
        }
    }

    private void restorePetState(Player player) {
        PetEntity petEntity = activePets.get(player.getUniqueId());
        if (petEntity == null) return;
        Entity entity = petEntity.getBukkitEntity();
        if (entity != null) {
            entity.teleport(player.getLocation());
            enablePetPhysics(entity);
        }
    }

    @EventHandler
    public void onDismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        UUID id = player.getUniqueId();
        Horse mount = activeProxyMounts.get(id);
        if (mount != null && event.getDismounted().equals(mount)) {
            Bukkit.getScheduler().runTask(plugin, () -> dismount(player, true));
        } else if (activeModelEngineMounts.containsKey(id)) {
            Bukkit.getScheduler().runTask(plugin, () -> dismount(player, true));
        }
    }

    private void startSyncTask() {
        new BukkitRunnable() {
            @Override
            public void run() {
                tickCounter++;
                boolean doAi = tickCounter % AI_INTERVAL == 0;
                boolean doScan = tickCounter % SCAN_INTERVAL == 0;
                boolean doRespawn = tickCounter % RESPAWN_INTERVAL == 0;

                for (Map.Entry<UUID, PetEntity> entry : activePets.entrySet()) {
                    Player p = Bukkit.getPlayer(entry.getKey());
                    PetEntity petEntity = entry.getValue();
                    if (p == null || !p.isOnline() || petEntity == null) continue;

                    Entity realPet = petEntity.getBukkitEntity();
                    if (realPet == null || !realPet.isValid()) continue;

                    if (activeModelEngineMounts.containsKey(p.getUniqueId())) continue;

                    Horse dummyMount = activeProxyMounts.get(p.getUniqueId());
                    if (dummyMount != null && dummyMount.isValid()) {
                        // Proxy mount: sync every tick only while mounted
                        Location targetLoc = dummyMount.getLocation();
                        if (realPet instanceof LivingEntity living) living.setRotation(targetLoc.getYaw(), 0);
                        realPet.teleport(targetLoc);
                        disablePetPhysics(realPet);
                    } else if (doAi) {
                        if (activeProxyMounts.containsKey(p.getUniqueId())) {
                            activeProxyMounts.remove(p.getUniqueId());
                            enablePetPhysics(realPet);
                        }
                        handleNormalAI(p, petEntity, realPet, doScan);
                    }
                }
                if (doRespawn) checkAutoRespawn();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private PetData findPetData(Entity entity) {
        PetData direct = entityToData.get(entity.getUniqueId());
        if (direct != null) return direct;
        if (!modelEngineEnabled) return null;
        try {
            ModeledEntity model = ModelEngineAPI.getModeledEntity(entity.getUniqueId());
            if (model != null) {
                Object base = model.getBase().getOriginal();
                if (base instanceof Entity e) return entityToData.get(e.getUniqueId());
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private void disablePetPhysics(Entity entity) {
        if (entity instanceof Mob mob) {
            mob.setAware(false);
            mob.setTarget(null);
        }
        if (entity instanceof LivingEntity living) living.setCollidable(false);
    }

    private void enablePetPhysics(Entity entity) {
        if (entity instanceof Mob mob) mob.setAware(true);
        if (entity instanceof LivingEntity living) living.setCollidable(true);
    }

    private void handleNormalAI(Player p, PetEntity petEntity, Entity realPet, boolean doScan) {
        Location petLoc = realPet.getLocation();
        Location ownerLoc = p.getLocation();
        if (realPet instanceof LivingEntity living && !living.isCollidable()) enablePetPhysics(realPet);
        if (petLoc.getWorld() == null || ownerLoc.getWorld() == null || !petLoc.getWorld().equals(ownerLoc.getWorld())) {
            realPet.teleport(ownerLoc);
            return;
        }
        double distSq = petLoc.distanceSquared(ownerLoc);
        if (distSq > TELEPORT_SQ) realPet.teleport(ownerLoc);
        else if (hasValidCombatTarget(realPet)) {
            LivingEntity combatTarget = resolveCombatTarget(realPet);
            if (combatTarget != null && realPet instanceof Mob mob) {
                mob.getPathfinder().moveTo(combatTarget, 1.4);
                PetData combatData = entityToData.get(petEntity.getUniqueId());
                if (combatData != null) {
                    tryPetMelee(realPet, combatTarget, combatData);
                }
            }
        } else if (distSq > FOLLOW_SQ) {
            moveWithPaperAPI(petEntity, ownerLoc);
        }

        if (!doScan) return;
        PetData data = entityToData.get(petEntity.getUniqueId());
        if (data == null) return;

        if (data.getAiMode() == PetAiMode.AGGRESSIVE) {
            if (!hasValidCombatTarget(realPet)) scanTargets(petEntity, data);
        } else {
            // DEFENSIVE: only clear dead/invalid targets — never wipe an active retaliate target
            if (!hasValidCombatTarget(realPet)) clearTarget(petEntity);
        }
    }

    public void teleportPetToOwner(Player player) {
        PetEntity pet = activePets.get(player.getUniqueId());
        if (pet != null && pet.isSpawned()) pet.teleport(player.getLocation());
    }

    public void addExp(Player player, PetData data, double amount) {
        if (data == null) return;
        PetDefinition def = plugin.getPetDefinitionManager().getDefinition(data.getPetId());
        if (def == null) return;
        data.setCurrentExp(data.getCurrentExp() + amount);
        plugin.getLocaleManager().sendMessage(player, "exp-gain", (int) amount);
        double req = StatCalculator.getRequiredExp(def, data.getLevel());
        boolean leveled = false;
        while (data.getCurrentExp() >= req && data.getLevel() < def.maxLevel) {
            data.setCurrentExp(data.getCurrentExp() - req);
            data.setLevel(data.getLevel() + 1);
            data.setAvailablePoints(data.getAvailablePoints() + def.pointsPerLevel);
            req = StatCalculator.getRequiredExp(def, data.getLevel());
            plugin.getLocaleManager().sendMessage(player, "level-up", data.getPetName(), data.getLevel());
            leveled = true;
        }
        if (leveled) updateStats(player, data);
        plugin.getPetStorageManager().markDirty(player.getUniqueId());
    }

    public void executePetCommand(Player player, String commandAlias) {
        PetData data = getActivePetData(player);
        if (data == null || !data.isSpawned()) {
            plugin.getLocaleManager().sendMessage(player, "command-pet-not-spawned");
            return;
        }
        PetDefinition def = plugin.getPetDefinitionManager().getDefinition(data.getPetId());
        if (def == null) return;
        CommandDefinition cmdDef = def.customCommands.get(commandAlias);
        if (cmdDef == null || data.getAiMode() != cmdDef.modeRequired) return;

        PetEntity entity = getPetEntity(player);
        if (entity == null) return;
        String action = cmdDef.action
                .replace("%player%", player.getName())
                .replace("%petname%", data.getPetName())
                .replace("%petid%", data.getPetId());
        if (action.startsWith("signal:")) entity.signal(action.substring(7).trim());
        else if (action.startsWith("console:")) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), action.substring(8).trim());
        else if (action.startsWith("player:")) player.performCommand(action.substring(7).trim());
    }

    public void updateStats(Player player, PetData data) {
        updateStats(player, data, false);
    }

    public void updateStats(Player player, PetData data, boolean fillHealth) {
        if (data == null) return;
        Runnable r = () -> {
            double h = getFinalStat(data, "HEALTH");
            double d = getFinalStat(data, "DAMAGE");
            double s = getFinalStat(data, "SPEED");
            PetEntity entity = activePets.get(player.getUniqueId());
            if (entity != null) entity.applyStats(h, d, s, fillHealth);
        };
        if (Bukkit.isPrimaryThread()) r.run();
        else Bukkit.getScheduler().runTask(plugin, r);
    }

    private void moveWithPaperAPI(PetEntity petEntity, Location target) {
        Entity entity = petEntity.getBukkitEntity();
        if (entity instanceof Mob mob && mob.getTarget() == null) {
            mob.getPathfinder().moveTo(target, 1.2);
        }
    }

    private void clearTarget(PetEntity petEntity) {
        if (petEntity.getUniqueId() != null) combatTargets.remove(petEntity.getUniqueId());
        petEntity.setTarget(null);
    }

    /** Remember combat target — CAT/PIG drop Bukkit Mob#getTarget every tick. */
    public void rememberCombatTarget(UUID petEntityId, LivingEntity target) {
        if (petEntityId == null) return;
        if (target == null || !target.isValid() || target.isDead()) {
            combatTargets.remove(petEntityId);
            return;
        }
        combatTargets.put(petEntityId, target.getUniqueId());
    }

    private LivingEntity resolveCombatTarget(Entity realPet) {
        if (realPet == null) return null;
        UUID stored = combatTargets.get(realPet.getUniqueId());
        if (stored != null) {
            Entity e = Bukkit.getEntity(stored);
            if (e instanceof LivingEntity living && living.isValid() && !living.isDead()) {
                return living;
            }
            combatTargets.remove(realPet.getUniqueId());
        }
        if (realPet instanceof Mob mob) {
            LivingEntity t = mob.getTarget();
            if (t != null && t.isValid() && !t.isDead()) return t;
        }
        return null;
    }

    private boolean hasValidCombatTarget(Entity realPet) {
        return resolveCombatTarget(realPet) != null;
    }

    /** Reliable melee — Mythic damage often fails on CAT/PIG + ModelEngine pets. */
    private void tryPetMelee(Entity petEntity, LivingEntity target, PetData data) {
        if (!(petEntity instanceof LivingEntity livingPet)) return;
        if (!livingPet.isValid() || livingPet.isDead()) return;
        if (!target.isValid() || target.isDead()) return;
        if (target.getUniqueId().equals(data.getOwnerUuid())) return;
        PetData otherPet = entityToData.get(target.getUniqueId());
        if (otherPet != null && otherPet.getOwnerUuid().equals(data.getOwnerUuid())) return;

        Location from = livingPet.getLocation();
        Location to = target.getLocation();
        if (from.getWorld() == null || to.getWorld() == null || !from.getWorld().equals(to.getWorld())) return;
        if (from.distanceSquared(to) > MELEE_RANGE_SQ) return;

        UUID petId = livingPet.getUniqueId();
        long now = System.currentTimeMillis();
        Long last = lastMeleeMs.get(petId);
        if (last != null && now - last < 500L) return;
        lastMeleeMs.put(petId, now);

        double dmg = Math.max(1.0, getFinalStat(data, "DAMAGE"));
        target.damage(dmg, livingPet);
    }

    private void scanTargets(PetEntity pet, PetData petData) {
        Location loc = pet.getLocation();
        if (loc == null || loc.getWorld() == null) return;
        Player owner = Bukkit.getPlayer(petData.getOwnerUuid());
        UUID ownerId = owner != null ? owner.getUniqueId() : null;
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (Entity e : loc.getWorld().getNearbyEntities(loc, 12, 5, 12)) {
            if (!(e instanceof LivingEntity living) || living.isDead() || !living.isValid()) continue;
            if (ownerId != null && e.getUniqueId().equals(ownerId)) continue;
            if (entityToData.containsKey(e.getUniqueId())) continue; // other pets
            if (e instanceof Player) continue; // don't auto-agro players
            if (!(e instanceof Monster) && !(e instanceof Slime)) continue;
            double d = living.getLocation().distanceSquared(loc);
            if (d < bestDist) {
                bestDist = d;
                best = living;
            }
        }
        if (best != null) pet.setTarget(best);
    }

    private void checkAutoRespawn() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            for (PetData d : plugin.getPetStorageManager().getPets(p.getUniqueId())) {
                if (!d.isDead()) continue;
                if (System.currentTimeMillis() < d.getDeathTime()) continue;
                // Always clear death flag when cooldown expires
                d.setDeathTime(0);
                plugin.getPetStorageManager().markDirty(p.getUniqueId());
                PetDefinition def = plugin.getPetDefinitionManager().getDefinition(d.getPetId());
                if (def != null && def.autoRespawn && !activePets.containsKey(p.getUniqueId())) {
                    spawnPet(p, d);
                }
            }
        }
    }

    public void setEditingPet(Player p, PetData d) { editingPets.put(p.getUniqueId(), d); }
    public PetData getEditingPet(Player p) { return editingPets.get(p.getUniqueId()); }
    public void clearEditingPet(Player p) { editingPets.remove(p.getUniqueId()); }

    public void cleanupPlayer(Player player) {
        UUID id = player.getUniqueId();
        despawnPet(player);
        clearEditingPet(player);
        interactCooldown.remove(id);
        lastMeleeMs.remove(id);
        // combatTargets cleaned when entity despawns via clearTarget / setTarget(null)
        activeProxyMounts.remove(id);
        activeModelEngineMounts.remove(id);
    }

    private PetData getPetData(Player p) {
        for (PetData d : plugin.getPetStorageManager().getPets(p.getUniqueId())) {
            if (d.isSpawned()) return d;
        }
        return null;
    }

    public PetData getActivePetData(Player p) {
        PetEntity e = activePets.get(p.getUniqueId());
        if (e != null && e.getUniqueId() != null) {
            PetData d = entityToData.get(e.getUniqueId());
            if (d != null) return d;
        }
        return getPetData(p);
    }

    public PetData getPetDataByEntity(UUID u) {
        return u == null ? null : entityToData.get(u);
    }

    public PetEntity getPetEntity(Player p) {
        return p == null ? null : activePets.get(p.getUniqueId());
    }

    public void spawnPet(Player player, PetData data) { spawnPetInternal(player, data, true); }

    private void spawnPetInternal(Player player, PetData data, boolean show) {
        Runnable task = () -> {
            try {
                if (data == null || data.isDead()) return;
                if (activePets.containsKey(player.getUniqueId())) despawnPetInternal(player, false);

                PetDefinition def = plugin.getPetDefinitionManager().getDefinition(data.getPetId());
                if (def == null) return;

                PetEntity entity = PetFactory.createPet(player, def);
                if (entity == null) return;

                if (entity instanceof MythicMobPet mythic) {
                    SPAWNING_PET.set(data);
                    try {
                        mythic.spawnSync(player.getLocation(), spawned -> {
                            activePets.put(player.getUniqueId(), mythic);
                            entityToData.put(spawned.getUniqueId(), data);
                            data.setSpawned(true);
                            // Mythic Pet_Apply_MaxHealth ~onSpawn sets max+full HP once.
                            // Do not fillHealth here or current HP gets forced to max again.
                            updateStats(player, data, false);
                            if (show) plugin.getLocaleManager().sendMessage(player, "pet-spawned", data.getPetName());
                        });
                    } finally {
                        SPAWNING_PET.remove();
                    }
                } else {
                    entity.spawn(player.getLocation());
                    activePets.put(player.getUniqueId(), entity);
                    if (entity.getUniqueId() != null) entityToData.put(entity.getUniqueId(), data);
                    data.setSpawned(true);
                    updateStats(player, data, true);
                    if (show) plugin.getLocaleManager().sendMessage(player, "pet-spawned", data.getPetName());
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        };
        if (Bukkit.isPrimaryThread()) task.run();
        else Bukkit.getScheduler().runTask(plugin, task);
    }

    public void despawnPet(Player player) { despawnPetInternal(player, true); }

    /** Despawn without chat message (used on pet death). */
    public void despawnPetSilent(Player player) { despawnPetInternal(player, false); }

    /**
     * Hard-remove a lingering pet entity from maps (and try ActiveMob remove).
     * Used when death was processed but the body stayed at 1 HP.
     */
    public void forceRemovePetByEntity(UUID entityUuid) {
        if (entityUuid == null) return;
        entityToData.remove(entityUuid);
        combatTargets.remove(entityUuid);
        lastMeleeMs.remove(entityUuid);
        activePets.entrySet().removeIf(e -> {
            PetEntity pet = e.getValue();
            if (pet == null || pet.getUniqueId() == null) return false;
            if (!pet.getUniqueId().equals(entityUuid)) return false;
            try {
                pet.remove();
            } catch (Exception ignored) {
            }
            return true;
        });
        Entity leftover = Bukkit.getEntity(entityUuid);
        if (leftover != null && leftover.isValid()) leftover.remove();
    }

    private void despawnPetInternal(Player player, boolean show) {
        // Cleanup mount silently — death/despawn have their own messages
        dismount(player, false);
        Runnable task = () -> {
            PetEntity entity = activePets.remove(player.getUniqueId());
            if (entity == null) return;
            UUID eu = entity.getUniqueId();
            if (eu != null) {
                entityToData.remove(eu);
                combatTargets.remove(eu);
                lastMeleeMs.remove(eu);
            }
            try {
                entity.remove();
            } catch (Exception ignored) {
            }
            // Ensure Bukkit entity is gone even if Mythic remove failed
            if (eu != null) {
                Entity leftover = Bukkit.getEntity(eu);
                if (leftover != null && leftover.isValid()) leftover.remove();
            }
            PetData data = getPetData(player);
            if (data != null) data.setSpawned(false);
            if (show) {
                plugin.getLocaleManager().sendMessage(player, "pet-despawned",
                        data != null ? data.getPetName() : "Pet");
            }
        };
        if (Bukkit.isPrimaryThread()) task.run();
        else Bukkit.getScheduler().runTask(plugin, task);
    }

    public void despawnAllPets() {
        for (Horse h : activeProxyMounts.values()) {
            if (h != null) h.remove();
        }
        activeProxyMounts.clear();
        for (PetEntity p : activePets.values()) {
            try { p.remove(); } catch (Exception ignored) {}
        }
        activePets.clear();
        entityToData.clear();
        activeModelEngineMounts.clear();
        editingPets.clear();
        interactCooldown.clear();
        lastMeleeMs.clear();
        combatTargets.clear();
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

        // Max / combat stats (for skills). Do NOT put pet.health into Mythic "Health:" field.
        registerStatPlaceholder("pet.damagemodifier", "DAMAGE");
        registerStatPlaceholder("pet.maxhealthmodifier", "HEALTH");
        registerStatPlaceholder("pet.maxhealth", "HEALTH");
        registerStatPlaceholder("pet.speedmodifier", "SPEED");
        registerStatPlaceholder("pet.powermodifier", "POWER");

        // Current HP of the living pet entity (skills / conditions / bossbar text)
        MythicBukkit.inst().getPlaceholderManager().register("pet.health", Placeholder.meta((meta, arg) -> {
            try {
                if (meta.getCaster() == null || meta.getCaster().getEntity() == null) return "0";
                Entity bukkit = meta.getCaster().getEntity().getBukkitEntity();
                if (bukkit instanceof LivingEntity living && living.isValid() && !living.isDead()) {
                    return String.format(java.util.Locale.US, "%.1f", living.getHealth());
                }
            } catch (Exception ignored) {
            }
            return "0";
        }));

        MythicBukkit.inst().getPlaceholderManager().register("pet.healthpercent", Placeholder.meta((meta, arg) -> {
            try {
                if (meta.getCaster() == null || meta.getCaster().getEntity() == null) return "100";
                Entity bukkit = meta.getCaster().getEntity().getBukkitEntity();
                if (bukkit instanceof LivingEntity living && living.isValid() && !living.isDead()) {
                    AttributeInstance max = living.getAttribute(Attribute.GENERIC_MAX_HEALTH);
                    double m = max != null ? max.getValue() : 0;
                    if (m <= 0) return "100";
                    return String.format(java.util.Locale.US, "%.1f", (living.getHealth() / m) * 100.0);
                }
            } catch (Exception ignored) {
            }
            return "100";
        }));
    }

    private void registerStatPlaceholder(String key, String type) {
        MythicBukkit.inst().getPlaceholderManager().register(key, Placeholder.meta((meta, arg) -> {
            PetData data = resolvePetData(meta);
            if (data == null) return defaultStat(type);
            return String.valueOf(getFinalStat(data, type));
        }));
    }

    private PetData resolvePetData(io.lumine.mythic.core.skills.placeholders.PlaceholderMeta meta) {
        PetData spawning = SPAWNING_PET.get();
        if (spawning != null) return spawning;
        try {
            if (meta == null || meta.getCaster() == null || meta.getCaster().getEntity() == null) return null;
            UUID uuid = meta.getCaster().getEntity().getBukkitEntity().getUniqueId();
            return entityToData.get(uuid);
        } catch (Exception e) {
            return null;
        }
    }

    private static String defaultStat(String type) {
        return switch (type) {
            case "HEALTH" -> "40";
            case "DAMAGE" -> "5";
            case "SPEED" -> "0.3";
            default -> "0";
        };
    }

    public double getFinalStat(PetData data, String type) {
        if (!data.isStatsDirty()) {
            return switch (type) {
                case "HEALTH" -> data.getCachedHealth();
                case "DAMAGE" -> data.getCachedDamage();
                case "SPEED" -> data.getCachedSpeed();
                case "POWER" -> data.getCachedPower();
                default -> 0.0;
            };
        }

        PetDefinition def = plugin.getPetDefinitionManager().getDefinition(data.getPetId());
        if (def == null) return 0.0;

        double health = StatCalculator.getMaxHealth(def, data);
        double damage = StatCalculator.getDamage(def, data);
        double speed = StatCalculator.getSpeed(def, data);

        if (data.getEquipment() != null) {
            for (ItemStack i : data.getEquipment().values()) {
                if (i == null) continue;
                health += PetStatHelper.getMaxHealth(i);
                damage += PetStatHelper.getAttackDamage(i);
                speed += PetStatHelper.getMovementSpeed(i);
            }
        }

        double power = (damage * 0.3) + (data.getLevel() * 1.5);
        data.setCachedStats(health, damage, speed, power);

        return switch (type) {
            case "HEALTH" -> health;
            case "DAMAGE" -> damage;
            case "SPEED" -> speed;
            case "POWER" -> power;
            default -> 0.0;
        };
    }
}
