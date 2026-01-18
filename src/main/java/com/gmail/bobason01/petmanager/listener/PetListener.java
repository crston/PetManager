package com.gmail.bobason01.petmanager.listener;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.model.PetData;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

public class PetListener implements Listener {

    private final PetManager plugin;

    public PetListener(PetManager plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.getPetController().despawnPet(event.getPlayer());
    }

    // 텔레포트 시에는 거리 체크만 수행 (같은 월드 내 이동)
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (event.getFrom().getWorld().equals(event.getTo().getWorld())) {
            if (event.getFrom().distanceSquared(event.getTo()) > 400) { // 20칸 이상 이동 시
                plugin.getPetController().teleportPetToOwner(event.getPlayer());
            }
        }
    }

    // 월드 변경이 "완료"된 시점에 펫을 데려옴
    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        PetData data = plugin.getPetController().getActivePetData(event.getPlayer());

        if (data != null && data.isSpawned()) {
            plugin.getPetController().switchWorld(event.getPlayer(), data);
        }
    }
}