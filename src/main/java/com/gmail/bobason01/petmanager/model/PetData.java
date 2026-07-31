package com.gmail.bobason01.petmanager.model;

import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class PetData {
    public static final int BAG_SIZE = 54;

    private final UUID ownerUuid;
    private final String petId;
    private String petName;
    private boolean isSpawned;
    private long expeditionEndTime;
    private String expeditionId;
    private List<String> expeditionOffers = new ArrayList<>();
    private long expeditionCooldownUntil;
    private long deathTime;
    private int level;
    private double currentExp;
    private int availablePoints;
    private int statHealth;
    private int statDamage;
    private int statSpeed;
    private PetAiMode aiMode = PetAiMode.DEFENSIVE;
    private Map<Integer, ItemStack[]> inventoryPages;
    /** Logical equipment slot id -> item (HEAD, CHEST, RING_1, ...) */
    private Map<String, ItemStack> equipment;
    private Map<String, Long> skillCooldowns;

    private transient boolean statsDirty = true;
    private transient double cachedHealth;
    private transient double cachedDamage;
    private transient double cachedSpeed;
    private transient double cachedPower;

    public PetData(UUID ownerUuid, String petId, String petName) {
        this.ownerUuid = ownerUuid;
        this.petId = petId;
        this.petName = petName;
        this.isSpawned = false;
        this.deathTime = 0;
        this.expeditionEndTime = 0;
        this.expeditionId = null;
        this.expeditionOffers = new ArrayList<>();
        this.expeditionCooldownUntil = 0;
        this.level = 1;
        this.currentExp = 0;
        this.availablePoints = 0;
        this.statHealth = 0;
        this.statDamage = 0;
        this.statSpeed = 0;
        this.inventoryPages = new HashMap<>();
        this.equipment = new HashMap<>();
        this.skillCooldowns = new HashMap<>();
    }

    public PetData(UUID ownerUuid, String petId, String petName, int level, double currentExp,
                   long expeditionEndTime, long deathTime, PetAiMode aiMode,
                   int availablePoints, int statHealth, int statDamage, int statSpeed,
                   Map<String, Long> skillCooldowns) {
        this(ownerUuid, petId, petName, level, currentExp, expeditionEndTime, null,
                null, 0, deathTime, aiMode, availablePoints, statHealth, statDamage, statSpeed, skillCooldowns);
    }

    public PetData(UUID ownerUuid, String petId, String petName, int level, double currentExp,
                   long expeditionEndTime, String expeditionId, List<String> expeditionOffers,
                   long expeditionCooldownUntil, long deathTime, PetAiMode aiMode,
                   int availablePoints, int statHealth, int statDamage, int statSpeed,
                   Map<String, Long> skillCooldowns) {
        this.ownerUuid = ownerUuid;
        this.petId = petId;
        this.petName = petName;
        this.level = level;
        this.currentExp = currentExp;
        this.expeditionEndTime = expeditionEndTime;
        this.expeditionId = expeditionId;
        this.expeditionOffers = expeditionOffers != null ? new ArrayList<>(expeditionOffers) : new ArrayList<>();
        this.expeditionCooldownUntil = expeditionCooldownUntil;
        this.deathTime = deathTime;
        this.aiMode = aiMode;
        this.availablePoints = availablePoints;
        this.statHealth = statHealth;
        this.statDamage = statDamage;
        this.statSpeed = statSpeed;
        this.skillCooldowns = skillCooldowns != null ? skillCooldowns : new HashMap<>();
        this.inventoryPages = new HashMap<>();
        this.equipment = new HashMap<>();
    }

    public boolean isOnExpedition() { return expeditionEndTime > 0; }
    public boolean isDead() { return deathTime > 0; }
    public UUID getOwnerUuid() { return ownerUuid; }
    public String getPetId() { return petId; }
    public String getPetName() { return petName; }
    public void setPetName(String petName) { this.petName = petName; }
    public boolean isSpawned() { return isSpawned; }
    public void setSpawned(boolean spawned) { this.isSpawned = spawned; }
    public long getExpeditionEndTime() { return expeditionEndTime; }
    public void setExpeditionEndTime(long expeditionEndTime) { this.expeditionEndTime = expeditionEndTime; }
    public String getExpeditionId() { return expeditionId; }
    public void setExpeditionId(String expeditionId) { this.expeditionId = expeditionId; }
    public List<String> getExpeditionOffers() { return expeditionOffers; }
    public void setExpeditionOffers(List<String> expeditionOffers) {
        this.expeditionOffers = expeditionOffers != null ? new ArrayList<>(expeditionOffers) : new ArrayList<>();
    }
    public void clearExpeditionOffers() { this.expeditionOffers.clear(); }
    public long getExpeditionCooldownUntil() { return expeditionCooldownUntil; }
    public void setExpeditionCooldownUntil(long expeditionCooldownUntil) {
        this.expeditionCooldownUntil = expeditionCooldownUntil;
    }
    public long getDeathTime() { return deathTime; }
    public void setDeathTime(long deathTime) { this.deathTime = deathTime; }
    public int getLevel() { return level; }
    public void setLevel(int level) { this.level = level; invalidateStats(); }
    public double getCurrentExp() { return currentExp; }
    public void setCurrentExp(double currentExp) { this.currentExp = currentExp; }
    public PetAiMode getAiMode() { return aiMode; }
    public void setAiMode(PetAiMode aiMode) { this.aiMode = aiMode; }
    public int getAvailablePoints() { return availablePoints; }
    public void setAvailablePoints(int availablePoints) { this.availablePoints = availablePoints; }
    public int getStatHealth() { return statHealth; }
    public void setStatHealth(int statHealth) { this.statHealth = statHealth; invalidateStats(); }
    public int getStatDamage() { return statDamage; }
    public void setStatDamage(int statDamage) { this.statDamage = statDamage; invalidateStats(); }
    public int getStatSpeed() { return statSpeed; }
    public void setStatSpeed(int statSpeed) { this.statSpeed = statSpeed; invalidateStats(); }
    public Map<Integer, ItemStack[]> getInventoryPages() { return inventoryPages; }
    public void setInventoryPages(Map<Integer, ItemStack[]> inventoryPages) { this.inventoryPages = inventoryPages; }
    public Map<String, ItemStack> getEquipment() { return equipment; }
    public void setEquipment(Map<String, ItemStack> equipment) {
        this.equipment = equipment != null ? equipment : new HashMap<>();
        invalidateStats();
    }
    public Map<String, Long> getSkillCooldowns() { return skillCooldowns; }
    public void setSkillCooldowns(Map<String, Long> skillCooldowns) { this.skillCooldowns = skillCooldowns; }

    public ItemStack[] getPageContent(int page) {
        return inventoryPages.computeIfAbsent(page, k -> new ItemStack[BAG_SIZE]);
    }

    public void setPageContent(int page, ItemStack[] contents) {
        if (contents == null) {
            inventoryPages.put(page, new ItemStack[BAG_SIZE]);
            return;
        }
        ItemStack[] sized = new ItemStack[BAG_SIZE];
        System.arraycopy(contents, 0, sized, 0, Math.min(contents.length, BAG_SIZE));
        inventoryPages.put(page, sized);
    }

    public ItemStack getEquipment(String slotId) { return equipment.get(slotId); }

    public void setEquipment(String slotId, ItemStack item) {
        if (item == null || item.getType().isAir()) equipment.remove(slotId);
        else equipment.put(slotId, item);
        invalidateStats();
    }

    public void invalidateStats() { statsDirty = true; }
    public boolean isStatsDirty() { return statsDirty; }

    public void setCachedStats(double health, double damage, double speed, double power) {
        this.cachedHealth = health;
        this.cachedDamage = damage;
        this.cachedSpeed = speed;
        this.cachedPower = power;
        this.statsDirty = false;
    }

    public double getCachedHealth() { return cachedHealth; }
    public double getCachedDamage() { return cachedDamage; }
    public double getCachedSpeed() { return cachedSpeed; }
    public double getCachedPower() { return cachedPower; }
}
