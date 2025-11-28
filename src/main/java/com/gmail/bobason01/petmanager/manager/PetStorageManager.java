package com.gmail.bobason01.petmanager.manager;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.model.PetAiMode;
import com.gmail.bobason01.petmanager.model.PetData;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public class PetStorageManager {

    private final PetManager plugin;
    private final File petsFile;
    private FileConfiguration petsConfig;
    // Owner UUID -> List of PetData (Thread-safe cache)
    private final Map<UUID, List<PetData>> petCache = new ConcurrentHashMap<>();

    public PetStorageManager(PetManager plugin) {
        this.plugin = plugin;
        this.petsFile = new File(plugin.getDataFolder(), "user_data.yml");
        loadData();
        // 5분(6000L ticks) 마다 비동기 자동 저장
        new BukkitRunnable() { @Override public void run() { saveAllData(); } }.runTaskTimerAsynchronously(plugin, 6000L, 6000L);
    }

    // --- Public API ---

    public List<PetData> getPets(UUID ownerUuid) {
        return petCache.getOrDefault(ownerUuid, new ArrayList<>());
    }

    public void addPet(UUID ownerUuid, String petId, String petName) {
        if (plugin.getPetDefinitionManager().getDefinition(petId) == null) return;
        List<PetData> pets = getPets(ownerUuid);
        pets.add(new PetData(ownerUuid, petId, petName));
        petCache.put(ownerUuid, pets);
        saveAllData();
    }

    // --- Loading Logic ---

    public void loadData() {
        if (!petsFile.exists()) return;
        petsConfig = YamlConfiguration.loadConfiguration(petsFile);
        petCache.clear();

        ConfigurationSection ownerSection = petsConfig.getConfigurationSection("");
        if (ownerSection == null) return;

        for (String ownerKey : ownerSection.getKeys(false)) { // Owner UUID keys
            try {
                UUID ownerUuid = UUID.fromString(ownerKey);
                List<PetData> list = new ArrayList<>();

                ConfigurationSection petsSection = ownerSection.getConfigurationSection(ownerKey);
                if (petsSection == null) continue;

                for (String indexKey : petsSection.getKeys(false)) { // Pet Index (0, 1, 2...)
                    ConfigurationSection petSec = petsSection.getConfigurationSection(indexKey);
                    if (petSec == null) continue;

                    String petId = petSec.getString("pet-id"); // 키 이름 수정
                    String name = petSec.getString("name");
                    int level = petSec.getInt("level", 1);
                    double exp = petSec.getDouble("exp", 0);
                    long expeditionEnd = petSec.getLong("expedition-end", 0);
                    long death = petSec.getLong("death-time", 0);
                    PetAiMode mode = PetAiMode.valueOf(petSec.getString("ai-mode", "PASSIVE").toUpperCase());

                    // 스탯 포인트
                    ConfigurationSection pointsSec = petSec.getConfigurationSection("points");
                    int availablePoints = pointsSec != null ? pointsSec.getInt("available", 0) : 0;
                    int statHealth = pointsSec != null ? pointsSec.getInt("health", 0) : 0;
                    int statDamage = pointsSec != null ? pointsSec.getInt("damage", 0) : 0;
                    int statSpeed = pointsSec != null ? pointsSec.getInt("speed", 0) : 0;

                    // 스킬 쿨타임
                    Map<String, Long> skillCooldowns = loadSkillCooldowns(petSec, "skill-cooldowns");

                    PetData data = new PetData(ownerUuid, petId, name, level, exp,
                            expeditionEnd, death, mode,
                            availablePoints, statHealth, statDamage, statSpeed,
                            skillCooldowns);

                    // 인벤토리 & 장비 로드
                    data.setInventoryPages(loadInventory(petSec, "inventory"));
                    data.setEquipment(loadEquipment(petSec, "equipment"));

                    list.add(data);
                }
                petCache.put(ownerUuid, list);

            } catch (Exception e) {
                plugin.getLogger().log(Level.SEVERE, "Failed to load pet data for owner: " + ownerKey, e);
            }
        }
    }

    // --- Saving Logic ---

    public void saveAllData() {
        petsConfig = new YamlConfiguration();
        petCache.forEach((ownerUuid, petList) -> {
            for (int i = 0; i < petList.size(); i++) {
                PetData pet = petList.get(i);
                String path = ownerUuid.toString() + "." + i + ".";

                petsConfig.set(path + "pet-id", pet.getPetId());
                petsConfig.set(path + "name", pet.getPetName());
                petsConfig.set(path + "level", pet.getLevel());
                petsConfig.set(path + "exp", pet.getCurrentExp());
                petsConfig.set(path + "expedition-end", pet.getExpeditionEndTime());
                petsConfig.set(path + "death-time", pet.getDeathTime());
                petsConfig.set(path + "ai-mode", pet.getAiMode().name());

                // 스탯 포인트
                petsConfig.set(path + "points.available", pet.getAvailablePoints());
                petsConfig.set(path + "points.health", pet.getStatHealth());
                petsConfig.set(path + "points.damage", pet.getStatDamage());
                petsConfig.set(path + "points.speed", pet.getStatSpeed());

                // 스킬 쿨타임
                petsConfig.set(path + "skill-cooldowns", pet.getSkillCooldowns());

                // 인벤토리 & 장비 저장
                saveInventory(petsConfig, path + "inventory", pet.getInventoryPages());
                saveEquipment(petsConfig, path + "equipment", pet.getEquipment());
            }
        });

        try {
            petsConfig.save(petsFile);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not save user_data.yml", e);
        }
    }

    // =================================================================
    //                       Helper Serialization Methods
    // =================================================================

    private Map<String, Long> loadSkillCooldowns(ConfigurationSection sec, String path) {
        ConfigurationSection cdSec = sec.getConfigurationSection(path);
        Map<String, Long> map = new HashMap<>();
        if (cdSec != null) {
            for (String key : cdSec.getKeys(false)) {
                map.put(key, cdSec.getLong(key));
            }
        }
        return map;
    }

    private void saveInventory(FileConfiguration config, String path, Map<Integer, ItemStack[]> pages) {
        pages.forEach((page, contents) -> {
            config.set(path + ".page" + page, Arrays.asList(contents));
        });
    }

    private Map<Integer, ItemStack[]> loadInventory(ConfigurationSection sec, String path) {
        Map<Integer, ItemStack[]> pages = new HashMap<>();
        ConfigurationSection invSec = sec.getConfigurationSection(path);
        if (invSec == null) return pages;

        for (String pageKey : invSec.getKeys(false)) {
            if (pageKey.startsWith("page")) {
                try {
                    int page = Integer.parseInt(pageKey.replace("page", ""));
                    List<?> itemsList = invSec.getList(pageKey);
                    if (itemsList != null) {
                        // List를 ItemStack[]로 변환 (45칸 보장)
                        ItemStack[] contents = new ItemStack[45];
                        for (int i = 0; i < Math.min(itemsList.size(), 45); i++) {
                            if (itemsList.get(i) instanceof ItemStack) {
                                contents[i] = (ItemStack) itemsList.get(i);
                            }
                        }
                        pages.put(page, contents);
                    }
                } catch (NumberFormatException e) {
                    plugin.getLogger().warning("Invalid page key found: " + pageKey);
                }
            }
        }
        return pages;
    }

    private void saveEquipment(FileConfiguration config, String path, Map<Integer, ItemStack> equipment) {
        equipment.forEach((slot, item) -> {
            config.set(path + "." + slot, item);
        });
    }

    private Map<Integer, ItemStack> loadEquipment(ConfigurationSection sec, String path) {
        Map<Integer, ItemStack> equipment = new HashMap<>();
        ConfigurationSection equipSec = sec.getConfigurationSection(path);
        if (equipSec == null) return equipment;

        for (String slotKey : equipSec.getKeys(false)) {
            try {
                int slot = Integer.parseInt(slotKey);
                ItemStack item = equipSec.getItemStack(slotKey);
                if (item != null) {
                    equipment.put(slot, item);
                }
            } catch (NumberFormatException e) {
                plugin.getLogger().warning("Invalid equipment slot key found: " + slotKey);
            }
        }
        return equipment;
    }
}