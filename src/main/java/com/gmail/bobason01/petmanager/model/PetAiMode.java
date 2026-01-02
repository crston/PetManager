package com.gmail.bobason01.petmanager.model;

public enum PetAiMode {
    PASSIVE("ai-mode-passive", "ai-desc-passive"),
    DEFENSIVE("ai-mode-defensive", "ai-desc-defensive"),
    AGGRESSIVE("ai-mode-aggressive", "ai-desc-aggressive");

    private final String nameKey;
    private final String descKey;

    PetAiMode(String nameKey, String descKey) {
        this.nameKey = nameKey;
        this.descKey = descKey;
    }

    public String getNameKey() { return nameKey; }
    public String getDescKey() { return descKey; }

    public PetAiMode next() {
        return values()[(ordinal() + 1) % values().length];
    }
}