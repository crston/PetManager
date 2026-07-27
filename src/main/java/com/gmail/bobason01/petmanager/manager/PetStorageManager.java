package com.gmail.bobason01.petmanager.manager;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.model.PetData;
import com.gmail.bobason01.petmanager.storage.PetStorage;
import com.gmail.bobason01.petmanager.storage.SqlStorage;
import com.gmail.bobason01.petmanager.storage.YamlStorage;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public class PetStorageManager {

    private final PetManager plugin;
    private PetStorage storage;
    private final Map<UUID, List<PetData>> petCache = new ConcurrentHashMap<>();
    private final Set<UUID> dirtyOwners = ConcurrentHashMap.newKeySet();

    public PetStorageManager(PetManager plugin) {
        this.plugin = plugin;
        loadStorageMethod();

        long interval = plugin.getConfig().getLong("system.auto-save-interval", 300) * 20L;
        new BukkitRunnable() {
            @Override
            public void run() {
                flushDirtyAsync();
            }
        }.runTaskTimerAsynchronously(plugin, interval, interval);
    }

    private void loadStorageMethod() {
        String type = plugin.getConfig().getString("storage.type", "YAML").toUpperCase();
        switch (type) {
            case "MYSQL" -> {
                plugin.getLogger().info("Storage Type: MySQL");
                storage = new SqlStorage(plugin, true);
            }
            case "SQLITE" -> {
                plugin.getLogger().info("Storage Type: SQLite");
                storage = new SqlStorage(plugin, false);
            }
            default -> {
                plugin.getLogger().info("Storage Type: YAML (Flat File)");
                storage = new YamlStorage(plugin);
            }
        }
        try {
            storage.initialize();
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to initialize storage. Disabling plugin...", e);
            Bukkit.getPluginManager().disablePlugin(plugin);
        }
    }

    public void shutdown() {
        flushDirtySync();
        if (storage != null) storage.shutdown();
    }

    public List<PetData> getPets(UUID ownerUuid) {
        return petCache.computeIfAbsent(ownerUuid, storage::loadPets);
    }

    public void loadPetsAsync(UUID ownerUuid) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            List<PetData> loaded = storage.loadPets(ownerUuid);
            Bukkit.getScheduler().runTask(plugin, () -> petCache.put(ownerUuid, loaded));
        });
    }

    public void markDirty(UUID ownerUuid) {
        dirtyOwners.add(ownerUuid);
    }

    public void unloadPets(UUID ownerUuid) {
        saveUserDataSync(ownerUuid);
        petCache.remove(ownerUuid);
        dirtyOwners.remove(ownerUuid);
    }

    public void addPet(UUID ownerUuid, String petId, String petName) {
        if (plugin.getPetDefinitionManager().getDefinition(petId) == null) return;
        List<PetData> pets = getPets(ownerUuid);
        pets.add(new PetData(ownerUuid, petId, petName));
        markDirty(ownerUuid);
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> saveUserDataSync(ownerUuid));
    }

    /** @deprecated Prefer markDirty + flush; kept for call-site compatibility. */
    public void saveAllData() {
        for (UUID uuid : petCache.keySet()) markDirty(uuid);
        flushDirtySync();
    }

    public void saveUserData(UUID ownerUuid) {
        markDirty(ownerUuid);
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> saveUserDataSync(ownerUuid));
    }

    public void saveUserDataSync(UUID ownerUuid) {
        List<PetData> pets = petCache.get(ownerUuid);
        if (pets == null || storage == null) return;
        storage.savePlayer(ownerUuid, pets);
        dirtyOwners.remove(ownerUuid);
    }

    private void flushDirtyAsync() {
        Set<UUID> snapshot = new HashSet<>(dirtyOwners);
        for (UUID uuid : snapshot) {
            List<PetData> pets = petCache.get(uuid);
            if (pets != null) storage.savePlayer(uuid, pets);
            dirtyOwners.remove(uuid);
        }
    }

    private void flushDirtySync() {
        Set<UUID> snapshot = new HashSet<>(dirtyOwners);
        snapshot.addAll(petCache.keySet());
        for (UUID uuid : snapshot) {
            List<PetData> pets = petCache.get(uuid);
            if (pets != null) storage.savePlayer(uuid, pets);
            dirtyOwners.remove(uuid);
        }
    }
}
