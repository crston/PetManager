package com.gmail.bobason01.petmanager.manager;

import com.gmail.bobason01.petmanager.PetManager;
import com.gmail.bobason01.petmanager.model.PetData;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Random;

public class ExpeditionManager {
    private final PetManager plugin;
    private final Random random = new Random();

    public ExpeditionManager(PetManager plugin) {
        this.plugin = plugin;
    }

    /**
     * 펫을 탐험 임무에 보냅니다.
     */
    public void sendExpedition(Player player, PetData data) {
        if (data.isSpawned()) {
            plugin.getLocaleManager().sendMessage(player, "expedition-fail-spawned");
            return;
        }
        if (data.isOnExpedition()) {
            player.sendMessage("§c펫이 이미 탐험 중입니다.");
            return;
        }

        // Config에서 시간 가져오기 (초 단위)
        long timeSeconds = plugin.getConfig().getLong("gameplay.expedition.default-time", 300);
        data.setExpeditionEndTime(System.currentTimeMillis() + (timeSeconds * 1000));
        plugin.getPetStorageManager().saveAllData();

        plugin.getLocaleManager().sendMessage(player, "expedition-start", data.getPetName(), timeSeconds / 60);
        player.playSound(player.getLocation(), Sound.ENTITY_HORSE_GALLOP, 1f, 1f);
    }

    /**
     * [신규] 진행 중인 탐험을 취소하고 펫을 복귀시킵니다. (보상 없음)
     */
    public void cancelExpedition(Player player, PetData data) {
        if (!data.isOnExpedition()) return;

        data.setExpeditionEndTime(0);
        plugin.getPetStorageManager().saveAllData();

        player.sendMessage("§c[탐험] §f" + data.getPetName() + "의 탐험을 취소하고 복귀시켰습니다. (보상 없음)");
        player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_LAND, 1f, 1f);
    }

    /**
     * 탐험을 완료하고 보상을 수령합니다.
     */
    public void claimReward(Player player, PetData data) {
        if (!data.isOnExpedition()) return;

        long timeLeft = data.getExpeditionEndTime() - System.currentTimeMillis();

        // 시간이 남아있다면, claimReward가 호출되어서는 안 됨 (GUI에서 분기)
        if (timeLeft > 0) {
            player.sendMessage("§c[탐험] §f아직 복귀 시간이 남았습니다.");
            return;
        }

        double baseExp = plugin.getConfig().getDouble("gameplay.expedition.base-reward-exp", 50);
        plugin.getPetController().addExp(player, data, baseExp + (data.getLevel() * 5));

        // 보상 아이템 지급
        ItemStack reward = generateRandomReward();
        addItemToPet(data, reward);

        data.setExpeditionEndTime(0);
        plugin.getPetStorageManager().saveAllData();
        plugin.getLocaleManager().sendMessage(player, "expedition-finish", data.getPetName());
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
    }

    private void addItemToPet(PetData data, ItemStack item) {
        ItemStack[] page1 = data.getPageContent(1);
        for (int i = 0; i < page1.length; i++) {
            if (page1[i] == null || page1[i].getType() == Material.AIR) {
                page1[i] = item;
                data.setPageContent(1, page1);
                return;
            }
        }
        // 가방에 자리가 없으면 버림 (실제로는 바닥에 드롭하거나 메시지 출력 필요)
    }

    private ItemStack generateRandomReward() {
        int r = random.nextInt(100);
        if (r < 10) return new ItemStack(Material.DIAMOND, 1);
        if (r < 30) return new ItemStack(Material.GOLD_INGOT, 3);
        return new ItemStack(Material.BONE, 5);
    }
}