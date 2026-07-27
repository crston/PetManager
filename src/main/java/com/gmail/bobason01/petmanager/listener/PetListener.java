package com.gmail.bobason01.petmanager.listener;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.model.PetData;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

public class PetListener implements Listener {

    private final PetManager plugin;

    public PetListener(PetManager plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        plugin.getPetStorageManager().loadPetsAsync(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.getPetController().cleanupPlayer(event.getPlayer());
        plugin.getPetStorageManager().unloadPets(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (event.getTo() == null || event.getFrom().getWorld() == null || event.getTo().getWorld() == null) return;
        if (event.getFrom().getWorld().equals(event.getTo().getWorld())) {
            if (event.getFrom().distanceSquared(event.getTo()) > 400) {
                plugin.getPetController().teleportPetToOwner(event.getPlayer());
            }
        }
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        PetData data = plugin.getPetController().getActivePetData(event.getPlayer());
        if (data != null && data.isSpawned()) {
            plugin.getPetController().switchWorld(event.getPlayer(), data);
        }
    }
}
