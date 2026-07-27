package com.gmail.bobason01.petmanager.model.pet;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;

import java.util.UUID;

public interface PetEntity {

    void spawn(Location loc);

    void remove();

    Location getLocation();

    UUID getUniqueId();

    /** Cached bukkit entity when available (avoids Bukkit.getEntity spam). */
    Entity getBukkitEntity();

    void teleport(Location loc);

    void setTarget(LivingEntity target);

    void applyStats(double maxHealth, double damage, double speed);

    /** @param fillHealth if true, current HP is set to max (use on spawn). */
    default void applyStats(double maxHealth, double damage, double speed, boolean fillHealth) {
        applyStats(maxHealth, damage, speed);
    }

    boolean isSpawned();

    void signal(String signal);
}
