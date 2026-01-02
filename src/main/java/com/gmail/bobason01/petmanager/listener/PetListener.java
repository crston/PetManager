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

    // [핵심 수정] 텔레포트 시점에는 아직 월드 로딩이 덜 되었을 수 있으므로
    // 이 이벤트에서는 데이터 보호만 하고 실제 이동은 onWorldChange나 Controller의 태스크가 담당하게 합니다.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        // 월드가 다르면 아무것도 하지 않음 (onWorldChange에서 처리)
        // 월드가 같고 거리가 멀 때만 펫을 순간이동 시킴
        if (event.getFrom().getWorld().equals(event.getTo().getWorld())) {
            if (event.getFrom().distanceSquared(event.getTo()) > 400) { // 20칸 이상 이동 시
                plugin.getPetController().teleportPetToOwner(event.getPlayer());
            }
        }
    }

    // [핵심 수정] 월드 변경이 "완료"된 시점에 호출됨 -> 여기서 펫을 데려옵니다.
    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        PetData data = plugin.getPetController().getActivePetData(event.getPlayer());

        // 펫 데이터가 있고 소환 상태여야 함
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