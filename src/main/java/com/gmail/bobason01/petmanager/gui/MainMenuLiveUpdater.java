package com.gmail.bobason01.petmanager.gui;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.model.PetData;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Live-updates main-menu timer lore with minimal work:
 * - one shared 1s task, started only while viewers exist
 * - skip slots whose displayed second/state did not change
 * - mutate existing ItemStacks (no inventory reopen)
 */
public final class MainMenuLiveUpdater implements Listener {

    private final PetManager plugin;
    private final MainMenuGui mainMenuGui;
    /** uuid -> per-slot last published timer key (0 = no timer) */
    private final Map<UUID, long[]> viewers = new ConcurrentHashMap<>();
    private BukkitTask task;

    public MainMenuLiveUpdater(PetManager plugin, MainMenuGui mainMenuGui) {
        this.plugin = plugin;
        this.mainMenuGui = mainMenuGui;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        if (!GuiHolder.isType(event.getInventory().getHolder(), GuiHolder.Type.MAIN)) return;

        int size = event.getInventory().getSize();
        long[] keys = new long[size];
        // Force first tick to paint current values
        for (int i = 0; i < size; i++) keys[i] = Long.MIN_VALUE;
        viewers.put(player.getUniqueId(), keys);
        startTaskIfNeeded();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        if (!GuiHolder.isType(event.getInventory().getHolder(), GuiHolder.Type.MAIN)) return;
        viewers.remove(player.getUniqueId());
        if (viewers.isEmpty()) stopTask();
    }

    private void startTaskIfNeeded() {
        if (task != null) return;
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    private void stopTask() {
        if (task == null) return;
        task.cancel();
        task = null;
    }

    private void tick() {
        if (viewers.isEmpty()) {
            stopTask();
            return;
        }

        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, long[]> entry : viewers.entrySet()) {
            UUID uuid = entry.getKey();
            Player player = Bukkit.getPlayer(uuid);
            if (player == null || !player.isOnline()) {
                viewers.remove(uuid);
                continue;
            }

            Inventory top = player.getOpenInventory().getTopInventory();
            if (!GuiHolder.isType(top.getHolder(), GuiHolder.Type.MAIN)) {
                viewers.remove(uuid);
                continue;
            }

            List<PetData> pets = plugin.getPetStorageManager().getPets(uuid);
            long[] last = entry.getValue();
            int limit = Math.min(pets.size(), Math.min(top.getSize(), last.length));

            for (int i = 0; i < limit; i++) {
                PetData pet = pets.get(i);
                long key = timerKey(pet, now);
                if (last[i] == key) continue;
                last[i] = key;
                mainMenuGui.refreshSlot(player, top, i, pet);
            }
        }

        if (viewers.isEmpty()) stopTask();
    }

    /**
     * Stable key for "what the player should see". Same key => skip packet.
     * Ranges avoid collisions between timer types.
     */
    static long timerKey(PetData pet, long now) {
        if (pet.isOnExpedition()) {
            long leftMs = pet.getExpeditionEndTime() - now;
            if (leftMs <= 0) return 1L; // ready to claim
            return 1_000_000_000L + (leftMs / 1000L);
        }
        if (pet.isDead()) {
            long leftSec = Math.max(0L, (pet.getDeathTime() - now + 999L) / 1000L);
            return 2_000_000_000L + leftSec;
        }
        long cdUntil = pet.getExpeditionCooldownUntil();
        if (cdUntil > now) {
            long leftSec = (cdUntil - now + 999L) / 1000L;
            return 3_000_000_000L + leftSec;
        }
        return 0L;
    }
}
