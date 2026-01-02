package com.gmail.bobason01.petmanager.model;

public class CommandDefinition {
    public String action;
    public PetAiMode modeRequired;
    public long cooldownSeconds;
    public double chance;

    public CommandDefinition() {
        this.cooldownSeconds = 0;
        this.chance = 1.0;
    }
}