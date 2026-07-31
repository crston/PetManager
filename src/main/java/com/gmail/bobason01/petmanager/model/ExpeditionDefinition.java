package com.gmail.bobason01.petmanager.model;

import org.bukkit.Material;

import java.util.List;

public final class ExpeditionDefinition {
    private final String id;
    private final String displayName;
    private final List<String> lore;
    private final Material icon;
    private final int customModelData;
    private final long durationSeconds;
    private final int weight;
    private final int minLevel;
    private final double rewardExp;
    private final double rewardExpPerLevel;
    private final List<RewardEntry> rewards;

    public ExpeditionDefinition(String id, String displayName, List<String> lore, Material icon,
                                int customModelData, long durationSeconds, int weight, int minLevel,
                                double rewardExp, double rewardExpPerLevel, List<RewardEntry> rewards) {
        this.id = id;
        this.displayName = displayName;
        this.lore = lore != null ? List.copyOf(lore) : List.of();
        this.icon = icon != null ? icon : Material.MAP;
        this.customModelData = customModelData;
        this.durationSeconds = Math.max(1L, durationSeconds);
        this.weight = Math.max(1, weight);
        this.minLevel = Math.max(1, minLevel);
        this.rewardExp = Math.max(0, rewardExp);
        this.rewardExpPerLevel = Math.max(0, rewardExpPerLevel);
        this.rewards = rewards != null ? List.copyOf(rewards) : List.of();
    }

    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public List<String> getLore() { return lore; }
    public Material getIcon() { return icon; }
    public int getCustomModelData() { return customModelData; }
    public long getDurationSeconds() { return durationSeconds; }
    public int getWeight() { return weight; }
    public int getMinLevel() { return minLevel; }
    public double getRewardExp() { return rewardExp; }
    public double getRewardExpPerLevel() { return rewardExpPerLevel; }
    public List<RewardEntry> getRewards() { return rewards; }

    public static final class RewardEntry {
        private final Material material;
        private final int amountMin;
        private final int amountMax;
        private final double chance;
        private final boolean guaranteed;
        private final String displayName;
        private final List<String> lore;
        private final int customModelData;

        public RewardEntry(Material material, int amountMin, int amountMax, double chance,
                           boolean guaranteed, String displayName, List<String> lore, int customModelData) {
            this.material = material != null ? material : Material.BONE;
            this.amountMin = Math.max(1, amountMin);
            this.amountMax = Math.max(this.amountMin, amountMax);
            this.chance = Math.max(0, Math.min(100, chance));
            this.guaranteed = guaranteed;
            this.displayName = displayName;
            this.lore = lore != null ? List.copyOf(lore) : List.of();
            this.customModelData = customModelData;
        }

        public Material getMaterial() { return material; }
        public int getAmountMin() { return amountMin; }
        public int getAmountMax() { return amountMax; }
        public double getChance() { return chance; }
        public boolean isGuaranteed() { return guaranteed; }
        public String getDisplayName() { return displayName; }
        public List<String> getLore() { return lore; }
        public int getCustomModelData() { return customModelData; }
    }
}
