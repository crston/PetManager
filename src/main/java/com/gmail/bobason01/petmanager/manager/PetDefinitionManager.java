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
    private final Map<Integer, String> slotIdMap = new HashMap<>();

    public PetDefinitionManager(PetManager plugin) {
        this.plugin = plugin;
        loadConfig();
    }

    public void loadConfig() {
        definitions.clear();
        slotIdMap.clear();

        // 1. GUI 슬롯 ID 매핑 로드 (config.yml)
        ConfigurationSection guiSection = plugin.getConfig().getConfigurationSection("gui.equipment.layout");
        if (guiSection != null) {
            for (String key : guiSection.getKeys(false)) {
                slotIdMap.put(guiSection.getInt(key + ".slot"), guiSection.getString(key + ".id"));
            }
        }

        // 2. pets 폴더 내의 파일들 로드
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

                // [로드] 아이콘 설정
                def.iconMaterial = Material.getMaterial(sec.getString("icon.material", "PAPER").toUpperCase());
                def.iconCustomModelData = sec.getInt("icon.custom-model-data", 0);
                def.iconLore = sec.getStringList("icon.lore");

                def.allowedSlots = new HashSet<>(sec.getStringList("allowed-equipment"));

                // [로드] 커스텀 명령어 맵핑 (DTO 사용)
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
                                cmdDef.modeRequired = PetAiMode.valueOf(cmdSec.getString("mode-required", "PASSIVE").toUpperCase());

                                def.customCommands.put(alias, cmdDef);
                            }
                        }
                    }
                }

                // 부활 설정
                def.reviveCooldown = sec.getLong("revival.cooldown", 300);
                def.autoRespawn = sec.getBoolean("revival.auto-respawn", false);
                def.deathPenaltyExp = sec.getDouble("revival.death-penalty-exp", 0.0);

                // 레벨링 & 스탯 포인트
                def.baseExp = sec.getDouble("leveling.base-exp", 100.0);
                def.expMultiplier = sec.getDouble("leveling.multiplier", 50.0);
                def.maxLevel = sec.getInt("leveling.max-level", 100);
                def.pointsPerLevel = sec.getInt("leveling.points-per-level", 3);

                // 스탯 (Base, Per-Point, Max-Point)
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

    public PetDefinition getDefinition(String petId) { return definitions.get(petId); }
    public Map<Integer, String> getSlotIdMap() { return slotIdMap; }

    // PetTabCompleter에서 사용됨
    public Collection<PetDefinition> getAllDefinitions() { return definitions.values(); }

    public static class PetDefinition {
        public String id;
        public String displayName;
        public String mythicMobId;
        public String megModelId;

        // 아이콘 설정
        public Material iconMaterial;
        public int iconCustomModelData;
        public List<String> iconLore;

        public Set<String> allowedSlots;
        public Map<String, CommandDefinition> customCommands = new HashMap<>(); // CommandDefinition DTO

        public long reviveCooldown;
        public boolean autoRespawn;
        public double deathPenaltyExp;

        public double baseExp, expMultiplier;
        public int maxLevel;
        public int pointsPerLevel;

        // 스탯
        public double baseHealth, perPointHealth;
        public int maxPointsHealth; // 최대 투자 가능 포인트

        public double baseDamage, perPointDamage;
        public int maxPointsDamage;

        public double baseSpeed, perPointSpeed;
        public int maxPointsSpeed;
    }
}