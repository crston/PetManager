package com.gmail.bobason01.petmanager.manager;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.model.CommandDefinition;
import com.gmail.bobason01.petmanager.model.PetAiMode;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.*;
import java.util.logging.Level;

public class PetDefinitionManager {

    private final PetManager plugin;
    private final Map<String, PetDefinition> definitions = new HashMap<>();

    // 슬롯 인덱스(Integer) -> 슬롯 ID(String) 매핑
    private final Map<Integer, String> slotIdMap = new HashMap<>();

    // 슬롯 ID(String) -> 허용된 MMOItems Type 집합(Set<String>)
    private final Map<String, Set<String>> slotAllowedTypes = new HashMap<>();

    public PetDefinitionManager(PetManager plugin) {
        this.plugin = plugin;
        loadConfig();
    }

    public void loadConfig() {
        definitions.clear();
        slotIdMap.clear();
        slotAllowedTypes.clear();

        // GUI 및 MMOItems 타입 제한 로드
        ConfigurationSection guiSection = plugin.getConfig().getConfigurationSection("gui.equipment.layout");
        if (guiSection != null) {
            for (String key : guiSection.getKeys(false)) {
                int slot = guiSection.getInt(key + ".slot");
                String id = guiSection.getString(key + ".id");
                if (id == null) continue;

                // slot < 0 = type alias only (e.g. RING shared lookup), not a GUI cell
                if (slot >= 0) slotIdMap.put(slot, id);

                List<String> types = guiSection.getStringList(key + ".allowed-types");
                if (!types.isEmpty()) {
                    Set<String> typeSet = slotAllowedTypes.computeIfAbsent(id, k -> new HashSet<>());
                    for (String t : types) typeSet.add(t.toUpperCase());
                }
            }
        }

        // 펫 정의 파일 로드 (pets 폴더)
        File petsFolder = new File(plugin.getDataFolder(), "pets");
        if (!petsFolder.exists()) petsFolder.mkdirs();

        File[] files = petsFolder.listFiles();
        if (files == null) return;

        for (File file : files) {
            if (file.getName().endsWith(".yml")) loadPetFile(file);
        }
        plugin.getLogger().info("Loaded " + definitions.size() + " pet definitions.");
    }

    private void loadPetFile(File file) {
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        for (String petId : config.getKeys(false)) {
            try {
                ConfigurationSection sec = config.getConfigurationSection(petId);
                PetDefinition def = new PetDefinition();

                def.id = petId;
                def.displayName = sec.getString("display-name", petId);
                def.mythicMobId = sec.getString("mob-id");
                def.megModelId = sec.getString("model-id");

                def.iconMaterial = Material.getMaterial(sec.getString("icon.material", "PAPER").toUpperCase());
                def.iconCustomModelData = sec.getInt("icon.custom-model-data", 0);
                def.iconLore = sec.getStringList("icon.lore");

                def.allowedSlots = new HashSet<>(sec.getStringList("allowed-equipment"));

                if (sec.contains("commands")) {
                    ConfigurationSection cmdList = sec.getConfigurationSection("commands");
                    if (cmdList != null) {
                        for (String alias : cmdList.getKeys(false)) {
                            ConfigurationSection cmdSec = cmdList.getConfigurationSection(alias);
                            if (cmdSec != null) {
                                CommandDefinition cmdDef = new CommandDefinition();

                                cmdDef.action = cmdSec.getString("action", "");
                                cmdDef.cooldownSeconds = cmdSec.getLong("cooldown-seconds", 0);
                                cmdDef.chance = cmdSec.getDouble("chance", 1.0);
                                cmdDef.modeRequired = PetAiMode.fromString(cmdSec.getString("mode-required", "DEFENSIVE"));

                                def.customCommands.put(alias, cmdDef);
                            }
                        }
                    }
                }

                def.reviveCooldown = sec.getLong("revival.cooldown", 300);
                def.autoRespawn = sec.getBoolean("revival.auto-respawn", false);
                def.deathPenaltyExp = sec.getDouble("revival.death-penalty-exp", 0.0);

                def.baseExp = sec.getDouble("leveling.base-exp", 100.0);
                def.expMultiplier = sec.getDouble("leveling.multiplier", 50.0);
                def.maxLevel = sec.getInt("leveling.max-level", 100);
                def.pointsPerLevel = sec.getInt("leveling.points-per-level", 3);

                def.baseHealth = sec.getDouble("stats.health.base", 20.0);
                def.perPointHealth = sec.getDouble("stats.health.per-point", 2.0);
                def.maxPointsHealth = sec.getInt("stats.health.max-points", -1);

                def.baseDamage = sec.getDouble("stats.damage.base", 5.0);
                def.perPointDamage = sec.getDouble("stats.damage.per-point", 1.0);
                def.maxPointsDamage = sec.getInt("stats.damage.max-points", -1);

                def.baseSpeed = sec.getDouble("stats.speed.base", 0.3);
                def.perPointSpeed = sec.getDouble("stats.speed.per-point", 0.005);
                def.maxPointsSpeed = sec.getInt("stats.speed.max-points", -1);

                definitions.put(petId, def);
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Error loading pet " + petId, e);
            }
        }
    }

    /**
     * 해당 장비 슬롯(ID)에 특정 MMOItems Type이 허용되는지 확인합니다.
     * @param slotId 장비 슬롯 ID (예: HEAD, RING)
     * @param mmoItemType MMOItems의 Type 이름 (예: HELMET, SWORD)
     * @return 허용 여부 (설정이 없으면 기본 허용)
     */
    public boolean isTypeAllowed(String slotId, String mmoItemType) {
        Set<String> types = slotAllowedTypes.get(slotId);
        if (types == null && slotId != null && slotId.startsWith("RING")) {
            types = slotAllowedTypes.get("RING");
        }
        if (types == null) return true;
        if (mmoItemType == null) return false;
        return types.contains(mmoItemType.toUpperCase());
    }

    /** True if this pet may use the equipment slot (RING allows RING_1/RING_2). */
    public boolean isSlotAllowed(PetDefinition def, String slotId) {
        if (def == null || def.allowedSlots == null || slotId == null) return false;
        if (def.allowedSlots.contains(slotId)) return true;
        return slotId.startsWith("RING") && def.allowedSlots.contains("RING");
    }

    public PetDefinition getDefinition(String petId) { return definitions.get(petId); }
    public Map<Integer, String> getSlotIdMap() { return slotIdMap; }
    public Collection<PetDefinition> getAllDefinitions() { return definitions.values(); }

    public static class PetDefinition {
        public String id;
        public String displayName;
        public String mythicMobId;
        public String megModelId;

        public Material iconMaterial;
        public int iconCustomModelData;
        public List<String> iconLore;

        public Set<String> allowedSlots;
        public Map<String, CommandDefinition> customCommands = new HashMap<>();

        public long reviveCooldown;
        public boolean autoRespawn;
        public double deathPenaltyExp;

        public double baseExp, expMultiplier;
        public int maxLevel;
        public int pointsPerLevel;

        public double baseHealth, perPointHealth;
        public int maxPointsHealth;

        public double baseDamage, perPointDamage;
        public int maxPointsDamage;

        public double baseSpeed, perPointSpeed;
        public int maxPointsSpeed;
    }
}