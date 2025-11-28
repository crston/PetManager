package com.gmail.bobason01.petmanager.model;

import org.bukkit.inventory.ItemStack;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class PetData {
    // 식별자 (변경 불가)
    private final UUID ownerUuid;
    private final String petId;

    // 변경 가능 필드
    private String petName;

    // 상태
    private boolean isSpawned;
    private long expeditionEndTime;
    private long deathTime;

    // 성장
    private int level;
    private double currentExp;

    // 스탯 포인트 시스템
    private int availablePoints;
    private int statHealth;
    private int statDamage;
    private int statSpeed;

    private PetAiMode aiMode = PetAiMode.PASSIVE;

    // 저장소
    private Map<Integer, ItemStack[]> inventoryPages;
    private Map<Integer, ItemStack> equipment;
    private Map<String, Long> skillCooldowns; // 스킬 쿨타임

    // --- 생성자 ---
    public PetData(UUID ownerUuid, String petId, String petName) {
        this.ownerUuid = ownerUuid;
        this.petId = petId;
        this.petName = petName;
        this.isSpawned = false;
        this.deathTime = 0;
        this.expeditionEndTime = 0;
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

    // 데이터 로드용 (전체 필드)
    public PetData(UUID ownerUuid, String petId, String petName, int level, double currentExp,
                   long expeditionEndTime, long deathTime, PetAiMode aiMode,
                   int availablePoints, int statHealth, int statDamage, int statSpeed,
                   Map<String, Long> skillCooldowns) {
        this.ownerUuid = ownerUuid;
        this.petId = petId;
        this.petName = petName;
        this.level = level;
        this.currentExp = currentExp;
        this.expeditionEndTime = expeditionEndTime;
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

    // --- Getter & Setter (모두 포함) ---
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
    public long getDeathTime() { return deathTime; }
    public void setDeathTime(long deathTime) { this.deathTime = deathTime; }
    public int getLevel() { return level; }
    public void setLevel(int level) { this.level = level; }
    public double getCurrentExp() { return currentExp; }
    public void setCurrentExp(double currentExp) { this.currentExp = currentExp; }
    public PetAiMode getAiMode() { return aiMode; }
    public void setAiMode(PetAiMode aiMode) { this.aiMode = aiMode; }
    public int getAvailablePoints() { return availablePoints; }
    public void setAvailablePoints(int availablePoints) { this.availablePoints = availablePoints; }
    public int getStatHealth() { return statHealth; }
    public void setStatHealth(int statHealth) { this.statHealth = statHealth; }
    public int getStatDamage() { return statDamage; }
    public void setStatDamage(int statDamage) { this.statDamage = statDamage; }
    public int getStatSpeed() { return statSpeed; }
    public void setStatSpeed(int statSpeed) { this.statSpeed = statSpeed; }
    public Map<Integer, ItemStack[]> getInventoryPages() { return inventoryPages; }
    public void setInventoryPages(Map<Integer, ItemStack[]> inventoryPages) { this.inventoryPages = inventoryPages; }
    public Map<Integer, ItemStack> getEquipment() { return equipment; }
    public void setEquipment(Map<Integer, ItemStack> equipment) { this.equipment = equipment; }
    public Map<String, Long> getSkillCooldowns() { return skillCooldowns; }
    public void setSkillCooldowns(Map<String, Long> skillCooldowns) { this.skillCooldowns = skillCooldowns; }
    public ItemStack[] getPageContent(int page) { return inventoryPages.computeIfAbsent(page, k -> new ItemStack[45]); }
    public void setPageContent(int page, ItemStack[] contents) { inventoryPages.put(page, contents); }
    public ItemStack getEquipment(int slot) { return equipment.get(slot); }
    public void setEquipment(int slot, ItemStack item) { if(item==null) equipment.remove(slot); else equipment.put(slot, item); }
}