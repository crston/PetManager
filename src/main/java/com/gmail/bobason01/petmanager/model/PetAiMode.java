package com.gmail.bobason01.petmanager.model;

public enum PetAiMode {
    PASSIVE("§a수동 모드", "§7전투에 참여하지 않고 명령어만 받습니다."),
    DEFENSIVE("§b방어 모드", "§7주인이나 자신이 공격받을 때만 반격합니다."),
    AGGRESSIVE("§c공격 모드", "§7주변의 적을 선제 공격합니다.");

    private final String displayName;
    private final String description;

    PetAiMode(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }

    public String getDisplayName() { return displayName; }
    public String getDescription() { return description; }

    public PetAiMode next() {
        return values()[(ordinal() + 1) % values().length];
    }
}