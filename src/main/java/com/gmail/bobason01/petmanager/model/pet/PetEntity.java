package com.gmail.bobason01.petmanager.model.pet;

import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import java.util.UUID;

public interface PetEntity {

    void spawn(Location loc);

    void remove();

    Location getLocation();

    UUID getUniqueId();

    void teleport(Location loc);

    void setTarget(LivingEntity target);

    void applyStats(double maxHealth, double damage, double speed);

    boolean isSpawned();

    void signal(String signal);
}