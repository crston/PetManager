package com.gmail.bobason01.petmanager.listener;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.gui.PetMenuGui;
import com.gmail.bobason01.petmanager.model.PetData;
import com.ticxo.modelengine.api.ModelEngineAPI;
import com.ticxo.modelengine.api.model.ModeledEntity;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.UUID;

public class PetListener implements Listener {

    private final PetManager plugin;

    public PetListener(PetManager plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.getPetController().despawnPet(event.getPlayer());
    }

    // 월드 이동 감지 (TeleportEvent) - 이동 직전에 펫을 삭제
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (!event.getFrom().getWorld().equals(event.getTo().getWorld())) {
            PetData data = plugin.getPetController().getActivePetData(event.getPlayer());

            if (data != null && data.isSpawned()) {
                plugin.getPetController().switchWorld(event.getPlayer(), data);
            }
        }
    }

    // 월드 변경 완료 시 감지 (Teleport가 놓쳤을 경우)
    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        PetData data = plugin.getPetController().getActivePetData(event.getPlayer());

        // 펫 데이터가 있고 소환 상태인데 월드가 바뀌었다면, switchWorld를 호출 (재소환 예약)
        if (data != null && data.isSpawned()) {
            plugin.getPetController().switchWorld(event.getPlayer(), data);
        }
    }

    @EventHandler
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        Entity entity = event.getRightClicked();
        UUID targetUuid = entity.getUniqueId();

        PetData data = plugin.getPetController().getPetDataByEntity(targetUuid);

        if (data == null) {
            try {
                if (Bukkit.getPluginManager().isPluginEnabled("ModelEngine")) {
                    ModeledEntity modeled = ModelEngineAPI.getModeledEntity(targetUuid);
                    if (modeled != null) {
                        Object original = modeled.getBase().getOriginal();
                        if (original instanceof Entity) {
                            Entity baseEntity = (Entity) original;
                            data = plugin.getPetController().getPetDataByEntity(baseEntity.getUniqueId());
                            if (data != null) entity = baseEntity;
                        }
                    }
                }
            } catch (Exception ignored) {}
        }

        if (data != null && data.getOwnerUuid().equals(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            if (event.getPlayer().isSneaking()) {
                new PetMenuGui(plugin).open(event.getPlayer(), data);
            } else {
                entity.addPassenger(event.getPlayer());
            }
        }
    }
}