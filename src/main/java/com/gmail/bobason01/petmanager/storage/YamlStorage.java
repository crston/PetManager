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
    private final PetManager plugin;
    private final File file;
    private FileConfiguration config;

    public YamlStorage(PetManager plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "user_data.yml");
    }

    @Override
    public void initialize() {
        if (!file.exists()) {
            try {
                file.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().severe("Failed to create user_data.yml");
            }
        }
        config = YamlConfiguration.loadConfiguration(file);
    }

    @Override
    public void shutdown() {
        // No action needed for YAML
    }

    @Override
    public List<PetData> loadPets(UUID ownerId) {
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
                long death = petSec.getLong("death-time", 0);
                PetAiMode mode = PetAiMode.valueOf(petSec.getString("ai-mode", "PASSIVE").toUpperCase());

                ConfigurationSection pointsSec = petSec.getConfigurationSection("points");
                int availablePoints = pointsSec != null ? pointsSec.getInt("available", 0) : 0;
                int statHealth = pointsSec != null ? pointsSec.getInt("health", 0) : 0;
                int statDamage = pointsSec != null ? pointsSec.getInt("damage", 0) : 0;
                int statSpeed = pointsSec != null ? pointsSec.getInt("speed", 0) : 0;

                Map<String, Long> skillCooldowns = loadSkillCooldowns(petSec, "skill-cooldowns");

                PetData data = new PetData(ownerId, petId, name, level, exp,
                        expeditionEnd, death, mode,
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

    @Override
    public void saveAll(Map<UUID, List<PetData>> cache) {
        config = new YamlConfiguration();

        cache.forEach((ownerUuid, petList) -> {
            for (int i = 0; i < petList.size(); i++) {
                PetData pet = petList.get(i);
                saveSinglePetToConfig(ownerUuid.toString(), i, pet);
            }
        });

        try {
            config.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Failed to save user_data.yml");
        }
    }

    @Override public void savePet(PetData petData) {}
    @Override public void deletePet(PetData petData) {}

    // --- Helpers ---
    private void saveSinglePetToConfig(String ownerUuid, int index, PetData pet) {
        String path = ownerUuid + "." + index + ".";
        config.set(path + "pet-id", pet.getPetId());
        config.set(path + "name", pet.getPetName());
        config.set(path + "level", pet.getLevel());
        config.set(path + "exp", pet.getCurrentExp());
        config.set(path + "expedition-end", pet.getExpeditionEndTime());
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
        if (cdSec != null) for (String key : cdSec.getKeys(false)) map.put(key, cdSec.getLong(key));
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
            if (pageKey.startsWith("page")) {
                try {
                    int page = Integer.parseInt(pageKey.replace("page", ""));
                    List<?> list = invSec.getList(pageKey);
                    if (list != null) {
                        ItemStack[] contents = new ItemStack[45];
                        for (int i = 0; i < Math.min(list.size(), 45); i++) if (list.get(i) instanceof ItemStack) contents[i] = (ItemStack) list.get(i);
                        pages.put(page, contents);
                    }
                } catch (Exception ignored) {}
            }
        }
        return pages;
    }

    private void saveEquipment(FileConfiguration c, String path, Map<Integer, ItemStack> equipment) {
        equipment.forEach((slot, item) -> c.set(path + "." + slot, item));
    }

    private Map<Integer, ItemStack> loadEquipment(ConfigurationSection sec, String path) {
        Map<Integer, ItemStack> equipment = new HashMap<>();
        ConfigurationSection equipSec = sec.getConfigurationSection(path);
        if (equipSec == null) return equipment;
        for (String slotKey : equipSec.getKeys(false)) {
            try {
                int slot = Integer.parseInt(slotKey);
                ItemStack item = equipSec.getItemStack(slotKey);
                if (item != null) equipment.put(slot, item);
            } catch (Exception ignored) {}
        }
        return equipment;
    }
}