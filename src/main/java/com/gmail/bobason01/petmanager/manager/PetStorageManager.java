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

    public PetStorageManager(PetManager plugin) {
        this.plugin = plugin;
        loadStorageMethod();

        // Auto-save task
        long interval = plugin.getConfig().getLong("system.auto-save-interval", 300) * 20L;
        new BukkitRunnable() {
            @Override
            public void run() {
                saveAllData();
            }
        }.runTaskTimerAsynchronously(plugin, interval, interval);
    }

    private void loadStorageMethod() {
        String type = plugin.getConfig().getString("storage.type", "YAML").toUpperCase();

        switch (type) {
            case "MYSQL":
                plugin.getLogger().info("Storage Type: MySQL");
                storage = new SqlStorage(plugin, true);
                break;
            case "SQLITE":
                plugin.getLogger().info("Storage Type: SQLite");
                storage = new SqlStorage(plugin, false);
                break;
            case "YAML":
            default:
                plugin.getLogger().info("Storage Type: YAML (Flat File)");
                storage = new YamlStorage(plugin);
                break;
        }

        try {
            storage.initialize();
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to initialize storage. Disabling plugin...", e);
            Bukkit.getPluginManager().disablePlugin(plugin);
        }
    }

    public void shutdown() {
        saveAllData();
        if (storage != null) {
            storage.shutdown();
        }
    }

    // --- Public API ---

    public List<PetData> getPets(UUID ownerUuid) {
        if (!petCache.containsKey(ownerUuid)) {
            // Synchronous load if not in cache (Warning: Main thread blocking)
            List<PetData> loaded = storage.loadPets(ownerUuid);
            petCache.put(ownerUuid, loaded);
        }
        return petCache.get(ownerUuid);
    }

    // Recommended to call on PlayerJoinEvent
    public void loadPetsAsync(UUID ownerUuid) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            List<PetData> loaded = storage.loadPets(ownerUuid);
            petCache.put(ownerUuid, loaded);
        });
    }

    // Recommended to call on PlayerQuitEvent
    public void unloadPets(UUID ownerUuid) {
        saveUserData(ownerUuid);
        petCache.remove(ownerUuid);
    }

    public void addPet(UUID ownerUuid, String petId, String petName) {
        if (plugin.getPetDefinitionManager().getDefinition(petId) == null) return;
        List<PetData> pets = getPets(ownerUuid);
        pets.add(new PetData(ownerUuid, petId, petName));
        petCache.put(ownerUuid, pets);

        // Save immediately (Async)
        new BukkitRunnable() {
            @Override public void run() { saveUserData(ownerUuid); }
        }.runTaskAsynchronously(plugin);
    }

    public void saveAllData() {
        if (storage != null) {
            storage.saveAll(petCache);
        }
    }

    public void saveUserData(UUID ownerUuid) {
        if (!petCache.containsKey(ownerUuid)) return;
        // Current implementation saves all due to SQL structure,
        // strictly speaking this should be optimized in SqlStorage later.
        storage.saveAll(petCache);
    }
}