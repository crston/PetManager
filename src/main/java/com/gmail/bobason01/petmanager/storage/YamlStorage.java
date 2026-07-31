package com.gmail.bobason01.petmanager.storage;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.model.PetAiMode;
import com.gmail.bobason01.petmanager.model.PetData;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.logging.Level;

public class YamlStorage implements PetStorage {
    /** Legacy inventory-index -> logical slot id (pre-slot-id save format). */
    private static final Map<Integer, String> LEGACY_SLOT_MAP = Map.of(
            10, "HEAD",
            11, "LEGS",
            19, "CHEST",
            20, "FEET",
            15, "NECKLACE",
            16, "RING_1",
            24, "ARTIFACT",
            25, "RING_2"
    );

    private final PetManager plugin;
    private final File file;
    private FileConfiguration config;
    private final Object lock = new Object();

    public YamlStorage(PetManager plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "user_data.yml");
    }

    @Override
    public void initialize() {
        if (!file.exists()) {
            try {
                //noinspection ResultOfMethodCallIgnored
                file.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().severe("Failed to create user_data.yml");
            }
        }
        synchronized (lock) {
            config = YamlConfiguration.loadConfiguration(file);
        }
    }

    @Override
    public void shutdown() {
        // no-op
    }

    @Override
    public List<PetData> loadPets(UUID ownerId) {
        synchronized (lock) {
            List<PetData> list = new ArrayList<>();
            String ownerKey = ownerId.toString();
            if (!config.contains(ownerKey)) return list;
            ConfigurationSection petsSection = config.getConfigurationSection(ownerKey);
            if (petsSection == null) return list;

            for (String indexKey : petsSection.getKeys(false)) {
                try {
                    ConfigurationSection petSec = petsSection.getConfigurationSection(indexKey);
                    if (petSec == null) continue;

                    String petId = petSec.getString("pet-id");
                    String name = petSec.getString("name");
                    int level = petSec.getInt("level", 1);
                    double exp = petSec.getDouble("exp", 0);
                    long expeditionEnd = petSec.getLong("expedition-end", 0);
                    String expeditionId = petSec.getString("expedition-id", null);
                    List<String> expeditionOffers = petSec.getStringList("expedition-offers");
                    long expeditionCooldown = petSec.getLong("expedition-cooldown-until", 0);
                    long death = petSec.getLong("death-time", 0);
                    PetAiMode mode = PetAiMode.fromString(petSec.getString("ai-mode", "DEFENSIVE"));

                    ConfigurationSection pointsSec = petSec.getConfigurationSection("points");
                    int availablePoints = pointsSec != null ? pointsSec.getInt("available", 0) : 0;
                    int statHealth = pointsSec != null ? pointsSec.getInt("health", 0) : 0;
                    int statDamage = pointsSec != null ? pointsSec.getInt("damage", 0) : 0;
                    int statSpeed = pointsSec != null ? pointsSec.getInt("speed", 0) : 0;

                    Map<String, Long> skillCooldowns = loadSkillCooldowns(petSec, "skill-cooldowns");

                    PetData data = new PetData(ownerId, petId, name, level, exp,
                            expeditionEnd, expeditionId, expeditionOffers, expeditionCooldown,
                            death, mode,
                            availablePoints, statHealth, statDamage, statSpeed,
                            skillCooldowns);

                    data.setInventoryPages(loadInventory(petSec, "inventory"));
                    data.setEquipment(loadEquipment(petSec, "equipment"));
                    list.add(data);
                } catch (Exception e) {
                    plugin.getLogger().log(Level.SEVERE, "Failed to load pet data for key: " + indexKey, e);
                }
            }
            return list;
        }
    }

    @Override
    public void savePlayer(UUID ownerId, List<PetData> pets) {
        synchronized (lock) {
            reloadFromDiskUnlocked();
            writeOwnerUnlocked(ownerId, pets);
            flushUnlocked();
        }
    }

    @Override
    public void saveAll(Map<UUID, List<PetData>> cache) {
        synchronized (lock) {
            reloadFromDiskUnlocked();
            for (Map.Entry<UUID, List<PetData>> entry : cache.entrySet()) {
                writeOwnerUnlocked(entry.getKey(), entry.getValue());
            }
            flushUnlocked();
        }
    }

    @Override
    public void savePet(PetData petData) {
        // Full owner rewrite is safest with flat-list indexing
        UUID owner = petData.getOwnerUuid();
        List<PetData> pets = plugin.getPetStorageManager().getPets(owner);
        savePlayer(owner, pets);
    }

    @Override
    public void deletePet(PetData petData) {
        UUID owner = petData.getOwnerUuid();
        List<PetData> pets = plugin.getPetStorageManager().getPets(owner);
        pets.remove(petData);
        savePlayer(owner, pets);
    }

    private void reloadFromDiskUnlocked() {
        config = YamlConfiguration.loadConfiguration(file);
    }

    private void writeOwnerUnlocked(UUID ownerId, List<PetData> pets) {
        String ownerKey = ownerId.toString();
        config.set(ownerKey, null);
        if (pets == null) return;
        for (int i = 0; i < pets.size(); i++) {
            saveSinglePetToConfig(ownerKey, i, pets.get(i));
        }
    }

    private void flushUnlocked() {
        try {
            config.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Failed to save user_data.yml");
        }
    }

    private void saveSinglePetToConfig(String ownerUuid, int index, PetData pet) {
        String path = ownerUuid + "." + index + ".";
        config.set(path + "pet-id", pet.getPetId());
        config.set(path + "name", pet.getPetName());
        config.set(path + "level", pet.getLevel());
        config.set(path + "exp", pet.getCurrentExp());
        config.set(path + "expedition-end", pet.getExpeditionEndTime());
        config.set(path + "expedition-id", pet.getExpeditionId());
        config.set(path + "expedition-offers", pet.getExpeditionOffers());
        config.set(path + "expedition-cooldown-until", pet.getExpeditionCooldownUntil());
        config.set(path + "death-time", pet.getDeathTime());
        config.set(path + "ai-mode", pet.getAiMode().name());
        config.set(path + "points.available", pet.getAvailablePoints());
        config.set(path + "points.health", pet.getStatHealth());
        config.set(path + "points.damage", pet.getStatDamage());
        config.set(path + "points.speed", pet.getStatSpeed());
        config.set(path + "skill-cooldowns", pet.getSkillCooldowns());
        saveInventory(config, path + "inventory", pet.getInventoryPages());
        saveEquipment(config, path + "equipment", pet.getEquipment());
    }

    private Map<String, Long> loadSkillCooldowns(ConfigurationSection sec, String path) {
        ConfigurationSection cdSec = sec.getConfigurationSection(path);
        Map<String, Long> map = new HashMap<>();
        if (cdSec != null) {
            for (String key : cdSec.getKeys(false)) map.put(key, cdSec.getLong(key));
        }
        return map;
    }

    private void saveInventory(FileConfiguration c, String path, Map<Integer, ItemStack[]> pages) {
        pages.forEach((page, contents) -> c.set(path + ".page" + page, Arrays.asList(contents)));
    }

    private Map<Integer, ItemStack[]> loadInventory(ConfigurationSection sec, String path) {
        Map<Integer, ItemStack[]> pages = new HashMap<>();
        ConfigurationSection invSec = sec.getConfigurationSection(path);
        if (invSec == null) return pages;
        for (String pageKey : invSec.getKeys(false)) {
            if (!pageKey.startsWith("page")) continue;
            try {
                int page = Integer.parseInt(pageKey.replace("page", ""));
                List<?> list = invSec.getList(pageKey);
                if (list == null) continue;
                ItemStack[] contents = new ItemStack[PetData.BAG_SIZE];
                for (int i = 0; i < Math.min(list.size(), PetData.BAG_SIZE); i++) {
                    if (list.get(i) instanceof ItemStack stack) contents[i] = stack;
                }
                pages.put(page, contents);
            } catch (Exception ignored) {
            }
        }
        return pages;
    }

    private void saveEquipment(FileConfiguration c, String path, Map<String, ItemStack> equipment) {
        equipment.forEach((slotId, item) -> c.set(path + "." + slotId, item));
    }

    private Map<String, ItemStack> loadEquipment(ConfigurationSection sec, String path) {
        Map<String, ItemStack> equipment = new HashMap<>();
        ConfigurationSection equipSec = sec.getConfigurationSection(path);
        if (equipSec == null) return equipment;
        for (String slotKey : equipSec.getKeys(false)) {
            ItemStack item = equipSec.getItemStack(slotKey);
            if (item == null) continue;
            try {
                int legacy = Integer.parseInt(slotKey);
                String mapped = LEGACY_SLOT_MAP.get(legacy);
                if (mapped != null) equipment.put(mapped, item);
            } catch (NumberFormatException e) {
                equipment.put(slotKey.toUpperCase(Locale.ROOT), item);
            }
        }
        return equipment;
    }
}
